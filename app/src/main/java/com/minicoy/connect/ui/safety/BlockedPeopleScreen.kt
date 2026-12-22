package com.minicoy.connect.ui.safety

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.BlockedPerson
import com.minicoy.connect.data.ModerationRepository
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BlockedPeopleViewModel(private val repo: ModerationRepository) : ViewModel() {
    data class State(val people: List<BlockedPerson> = emptyList(), val loading: Boolean = true, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try { _state.update { it.copy(people = repo.blocked()) } }
            catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
            finally { _state.update { it.copy(loading = false) } }
        }
    }

    fun unblock(id: String) {
        viewModelScope.launch {
            try {
                repo.unblock(id)
                _state.update { s -> s.copy(people = s.people.filterNot { it.blockedId == id }) }
            } catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
        }
    }
}

@Composable
fun BlockedPeopleScreen(onBack: () -> Unit) {
    val container = appContainer()
    val vm: BlockedPeopleViewModel = viewModel { BlockedPeopleViewModel(container.moderationRepository) }
    val s by vm.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().islandPage().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            Text("Blocked people", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "You don't see their posts, comments, news, listings or group messages, and they can't message you. They aren't told.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.padding(horizontal = 24.dp)) { ErrorBanner(s.error) }
        when {
            s.loading && s.people.isEmpty() -> Box(Modifier.fillMaxSize()) { SkeletonCards(3, Modifier.padding(top = 8.dp)) }
            s.people.isEmpty() -> Text(
                "You haven't blocked anyone.",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(24.dp),
            )
            else -> LazyColumn {
                items(s.people, key = { it.blockedId }) { b ->
                    val name = b.blocked?.fullName?.ifBlank { null } ?: "Islander"
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(b.blocked?.avatarUrl, name, 48.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            b.blocked?.village?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        OutlinedButton(onClick = { vm.unblock(b.blockedId) }) { Text("Unblock") }
                    }
                }
            }
        }
    }
}
