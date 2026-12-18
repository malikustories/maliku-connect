package com.minicoy.connect.ui.directory

import com.minicoy.connect.data.OfflineCache
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.DirectoryChange
import com.minicoy.connect.data.DirectoryRepository
import com.minicoy.connect.data.model.DirectoryEntry
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DirectoryUiState(
    val entries: List<DirectoryEntry> = emptyList(),
    val query: String = "",
    val category: DirectoryCategory? = null,
    val recent: List<String> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
) {
    /** Home = no search and no category: show recent searches, the category grid and new listings. */
    val isHome get() = query.isBlank() && category == null

    val results: List<DirectoryEntry>
        get() {
            val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return entries.filter { e ->
                (category == null || e.category == category.key) &&
                    words.all { w -> e.searchText.contains(w) }
            }
        }

    val counts: Map<String, Int> get() = entries.groupingBy { it.category }.eachCount()

    val newest: List<DirectoryEntry> get() = entries.sortedByDescending { it.createdAt }.take(5)
}

private val DirectoryEntry.searchText: String
    get() = listOfNotNull(name, description, village, DirectoryCategory.of(category).label, phone, owner?.fullName)
        .joinToString(" ").lowercase()

class DirectoryViewModel(
    private val repo: DirectoryRepository,
    private val recentStore: RecentSearches,
    private val cache: OfflineCache,
) : ViewModel() {

    private val _state = MutableStateFlow(
        cache.read<List<DirectoryEntry>>(CACHE_KEY).let { saved ->
            DirectoryUiState(recent = recentStore.load(), entries = saved.orEmpty(), loading = saved == null)
        }
    )
    val state: StateFlow<DirectoryUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        load(spinner = false)
        viewModelScope.launch {
            repo.changes.collect { c ->
                _state.update { s ->
                    when (c) {
                        is DirectoryChange.Saved -> s.copy(entries = (s.entries.filterNot { it.id == c.entry.id } + c.entry).sorted())
                        is DirectoryChange.Deleted -> s.copy(entries = s.entries.filterNot { it.id == c.id })
                    }
                }
            }
        }
    }

    private fun List<DirectoryEntry>.sorted() =
        sortedWith(compareByDescending<DirectoryEntry> { it.verified }.thenBy { it.name.lowercase() })

    fun refresh() = load(spinner = true)
    fun retry() {
        _state.update { it.copy(loading = true) }
        load(spinner = false)
    }

    private fun load(spinner: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(refreshing = spinner, error = null) }
            try {
                val all = repo.all()
                _state.update { it.copy(entries = all) }
                cache.write(CACHE_KEY, all)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false, refreshing = false) }
            }
        }
    }

    fun onQuery(q: String) = _state.update { it.copy(query = q) }
    fun clearQuery() = _state.update { it.copy(query = "") }
    fun setCategory(c: DirectoryCategory?) = _state.update { it.copy(category = c) }

    /** Remember what people searched for when they act on it (submit, or open a result). */
    fun rememberSearch() {
        val q = _state.value.query.trim()
        if (q.length < 2) return
        val recent = (listOf(q) + _state.value.recent.filterNot { it.equals(q, ignoreCase = true) }).take(6)
        recentStore.save(recent)
        _state.update { it.copy(recent = recent) }
    }

    private companion object { const val CACHE_KEY = "directory" }

    fun clearRecent() {
        recentStore.save(emptyList())
        _state.update { it.copy(recent = emptyList()) }
    }
}

/** Last few directory searches, kept on the phone only. */
class RecentSearches(context: Context) {
    private val prefs = context.getSharedPreferences("directory", Context.MODE_PRIVATE)
    fun load(): List<String> = prefs.getString(KEY, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    fun save(list: List<String>) = prefs.edit().putString(KEY, list.joinToString("\n")).apply()
    private companion object { const val KEY = "recent" }
}
