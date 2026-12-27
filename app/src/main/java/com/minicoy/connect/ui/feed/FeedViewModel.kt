package com.minicoy.connect.ui.feed

import com.minicoy.connect.data.OfflineCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.FeedChange
import com.minicoy.connect.data.FeedRepository
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedUiState(
    val posts: List<FeedPost> = emptyList(),
    val village: String? = null,
    val initialLoading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

class FeedViewModel(private val repo: FeedRepository, private val cache: OfflineCache) : ViewModel() {

    private val _state = MutableStateFlow(
        cache.read<List<FeedPost>>(CACHE_KEY).let { saved ->
            FeedUiState(posts = saved.orEmpty(), initialLoading = saved == null)
        }
    )
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        reload(initial = true)
        viewModelScope.launch {
            repo.changes.collect { change ->
                when (change) {
                    is FeedChange.Created -> _state.update { s ->
                        val matches = s.village == null || s.village == change.post.village
                        if (matches) s.copy(posts = listOf(change.post) + s.posts.filterNot { it.id == change.post.id },
                            message = "Shared with the island")
                        else s.copy(message = "Posted. Switch to ${change.post.village ?: "All villages"} to see it.")
                    }
                    is FeedChange.Updated -> replace(change.post)
                    is FeedChange.Deleted -> _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == change.postId }) }
                    is FeedChange.AuthorBlocked -> _state.update { s -> s.copy(posts = s.posts.filterNot { it.authorId == change.userId }) }
                }
            }
        }
        // Live counts: someone liked or commented on a post that's on screen.
        viewModelScope.launch {
            repo.livePostIds.collect { id ->
                if (id == null) refreshCounts()
                else if (_state.value.posts.any { it.id == id }) {
                    try { repo.getPost(id)?.let { replace(it) } } catch (_: Exception) { }
                }
            }
        }
    }

    /** Back after a while away: update the posts already on screen without moving the list. */
    private suspend fun refreshCounts() {
        val s = _state.value
        if (s.posts.isEmpty()) return
        val fresh = try { repo.loadPage(s.village, before = null).associateBy { it.id } } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return
        }
        _state.update { st -> st.copy(posts = st.posts.map { fresh[it.id] ?: it }) }
    }

    fun toggleSave(post: FeedPost) {
        val saved = !post.savedByMe
        repo.publish(post.copy(savedByMe = saved))
        viewModelScope.launch {
            try {
                repo.setSaved(post.id, saved)
                if (saved) _state.update { it.copy(message = "Saved. Find it in Profile → menu → Saved.") }
            } catch (e: Exception) {
                repo.publish(post)
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun setVillage(village: String?) {
        if (village == _state.value.village) return
        _state.update { it.copy(village = village, posts = emptyList(), endReached = false) }
        reload(initial = true)
    }

    fun refresh() = reload(initial = false)

    fun retry() = reload(initial = true)

    private fun reload(initial: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(initialLoading = initial && it.posts.isEmpty(), refreshing = !initial, error = null) }
            try {
                val page = repo.loadPage(_state.value.village, before = null)
                _state.update {
                    it.copy(posts = page, endReached = page.size < FeedRepository.PAGE_SIZE)
                }
                if (_state.value.village == null) cache.write(CACHE_KEY, page)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(initialLoading = false, refreshing = false) }
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loadingMore || s.endReached || s.initialLoading || s.refreshing || s.posts.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            try {
                val page = repo.loadPage(s.village, before = s.posts.last().createdAt)
                _state.update { st ->
                    val known = st.posts.map { it.id }.toSet()
                    st.copy(posts = st.posts + page.filterNot { it.id in known }, endReached = page.size < FeedRepository.PAGE_SIZE)
                }
            } catch (e: Exception) {
                // With no signal the strip above the posts says so already.
                _state.update { if (it.error != null) it else it.copy(message = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun toggleLike(post: FeedPost) {
        val liked = !post.likedByMe
        val optimistic = post.copy(likedByMe = liked, likeCount = (post.likeCount + if (liked) 1 else -1).coerceAtLeast(0))
        repo.publish(optimistic)
        viewModelScope.launch {
            try {
                repo.setLiked(post.id, liked)
            } catch (e: Exception) {
                repo.publish(post)
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun delete(post: FeedPost) {
        viewModelScope.launch {
            try {
                repo.deletePost(post)
                _state.update { it.copy(message = "Post deleted") }
            } catch (e: Exception) {
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun report(post: FeedPost, reason: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(message = try {
                    repo.report("post", post.id, reason); "Thanks. Moderators will take a look."
                } catch (e: Exception) { e.toUserMessage() })
            }
        }
    }

    fun block(post: FeedPost) {
        viewModelScope.launch {
            _state.update {
                it.copy(message = try {
                    repo.blockUser(post.authorId); "Blocked. You won't see ${post.authorName.substringBefore(' ')}'s posts any more."
                } catch (e: Exception) { e.toUserMessage() })
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    private companion object { const val CACHE_KEY = "feed" }

    private fun replace(post: FeedPost) = _state.update { s ->
        s.copy(posts = s.posts.map { if (it.id == post.id) post else it })
    }
}
