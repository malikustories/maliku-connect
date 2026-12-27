package com.minicoy.connect.ui.news

import com.minicoy.connect.data.OfflineCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.AnnouncementRepository
import com.minicoy.connect.data.NewsChange
import com.minicoy.connect.data.model.Announcement
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewsUiState(
    val category: NewsCategory? = null,
    val pinned: List<Announcement> = emptyList(),
    val upcoming: List<Announcement> = emptyList(),
    val latest: List<Announcement> = emptyList(),
    val initialLoading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
) {
    val isEmpty get() = pinned.isEmpty() && upcoming.isEmpty() && latest.isEmpty()
    val showUpcoming get() = category == null || category == NewsCategory.Event
}

@kotlinx.serialization.Serializable
private data class NewsSnapshot(val pinned: List<Announcement>, val upcoming: List<Announcement>, val latest: List<Announcement>)

class NewsViewModel(private val repo: AnnouncementRepository, private val cache: OfflineCache) : ViewModel() {

    private val _state = MutableStateFlow(
        cache.read<NewsSnapshot>(CACHE_KEY).let { saved ->
            if (saved == null) NewsUiState()
            else NewsUiState(pinned = saved.pinned, upcoming = saved.upcoming, latest = saved.latest, initialLoading = false)
        }
    )
    val state: StateFlow<NewsUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        reload(initial = true)
        // Any create/edit/pin/delete elsewhere: simplest correct answer is a quiet reload.
        viewModelScope.launch {
            repo.changes.collect { change ->
                if (change is NewsChange.Deleted) _state.update { s ->
                    s.copy(
                        pinned = s.pinned.filterNot { it.id == change.id },
                        upcoming = s.upcoming.filterNot { it.id == change.id },
                        latest = s.latest.filterNot { it.id == change.id },
                    )
                } else reload(initial = false, showSpinner = false)
            }
        }
    }

    fun setCategory(c: NewsCategory?) {
        if (c == _state.value.category) return
        _state.update { NewsUiState(category = c) }
        reload(initial = true)
    }

    fun refresh() = reload(initial = false)
    fun retry() = reload(initial = true)

    private fun reload(initial: Boolean, showSpinner: Boolean = true) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(initialLoading = initial && it.isEmpty, refreshing = !initial && showSpinner, error = null) }
            try {
                val cat = _state.value.category
                // In a scope of its own, so losing the signal ends in the message below and not in a crash.
                val fresh = coroutineScope {
                    val pinned = async { repo.pinned(cat?.key) }
                    val upcoming = async { if (_state.value.showUpcoming) repo.upcomingEvents() else emptyList() }
                    val latest = async { repo.page(cat?.key, before = null) }
                    NewsSnapshot(pinned.await(), upcoming.await(), latest.await())
                }
                _state.update {
                    it.copy(
                        pinned = fresh.pinned,
                        upcoming = fresh.upcoming,
                        latest = fresh.latest,
                        endReached = fresh.latest.size < AnnouncementRepository.PAGE_SIZE,
                    )
                }
                _state.value.let { s -> if (s.category == null) cache.write(CACHE_KEY, NewsSnapshot(s.pinned, s.upcoming, s.latest)) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(initialLoading = false, refreshing = false) }
            }
        }
    }

    private companion object { const val CACHE_KEY = "news" }

    fun loadMore() {
        val s = _state.value
        if (s.loadingMore || s.endReached || s.initialLoading || s.latest.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            try {
                val page = repo.page(s.category?.key, before = s.latest.last().createdAt)
                _state.update { st ->
                    val known = st.latest.map { it.id }.toSet()
                    st.copy(latest = st.latest + page.filterNot { it.id in known }, endReached = page.size < AnnouncementRepository.PAGE_SIZE)
                }
            } catch (_: Exception) {
                // Footer stays; the user can pull to refresh.
            } finally {
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }
}
