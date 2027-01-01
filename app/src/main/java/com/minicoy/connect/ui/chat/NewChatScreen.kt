package com.minicoy.connect.ui.chat

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.ChatRepository
import com.minicoy.connect.data.model.Person
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PickerMode { Direct, Group, AddToGroup }

@OptIn(FlowPreview::class)
class NewChatViewModel(
    mode: PickerMode,
    private val addTo: String?,
    private val repo: ChatRepository,
) : ViewModel() {
    data class State(
        val mode: PickerMode,
        val query: String = "",
        val people: List<Person> = emptyList(),
        val existing: Set<String> = emptySet(),
        val selected: List<Person> = emptyList(),
        val groupName: String = "",
        val searching: Boolean = true,
        val busy: Boolean = false,
        val error: String? = null,
        /** Set when a chat is ready to open. */
        val openChat: String? = null,
        val done: Boolean = false,
    )

    private val _state = MutableStateFlow(State(mode = mode))
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        if (addTo != null) viewModelScope.launch {
            runCatching { repo.members(addTo).map { it.id }.toSet() }.onSuccess { ids -> _state.update { it.copy(existing = ids) } }
        }
        viewModelScope.launch {
            _state.map { it.query.trim() }.distinctUntilChanged().debounce(300).collectLatest { q ->
                _state.update { it.copy(searching = true) }
                try {
                    val people = repo.searchPeople(q)
                    _state.update { it.copy(people = people, error = null) }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    _state.update { it.copy(error = e.toUserMessage()) }
                } finally {
                    _state.update { it.copy(searching = false) }
                }
            }
        }
    }

    fun onQuery(q: String) = _state.update { it.copy(query = q.take(40)) }
    fun onGroupName(v: String) = _state.update { it.copy(groupName = v.take(80), error = null) }
    fun switchToGroup() = _state.update { it.copy(mode = PickerMode.Group) }

    fun onPick(p: Person) {
        val s = _state.value
        if (p.id in s.existing) return
        if (s.mode == PickerMode.Direct) {
            act { _state.update { it.copy(openChat = repo.startDirect(p.id)) } }
        } else _state.update {
            val sel = if (it.selected.any { x -> x.id == p.id }) it.selected.filterNot { x -> x.id == p.id } else it.selected + p
            it.copy(selected = sel, error = null)
        }
    }

    fun confirm() {
        val s = _state.value
        when (s.mode) {
            PickerMode.Group -> {
                if (s.groupName.isBlank()) { _state.update { it.copy(error = "Give your group a name.") }; return }
                if (s.selected.isEmpty()) { _state.update { it.copy(error = "Pick at least one person.") }; return }
                act { _state.update { it.copy(openChat = repo.createGroup(s.groupName.trim(), s.selected.map { p -> p.id })) } }
            }
            PickerMode.AddToGroup -> {
                if (s.selected.isEmpty() || addTo == null) return
                act { repo.addMembers(addTo, s.selected.map { it.id }); _state.update { it.copy(done = true) } }
            }
            PickerMode.Direct -> Unit
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try { block() } catch (e: Exception) { _state.update { it.copy(error = e.toUserMessage()) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
}

@Composable
fun NewChatScreen(
    mode: PickerMode,
    addTo: String?,
    myVillage: String?,
    onOpenChat: (String) -> Unit,
    onClose: () -> Unit,
) {
    val container = appContainer()
    val vm: NewChatViewModel = viewModel { NewChatViewModel(mode, addTo, container.chatRepository) }
    val s by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(s.openChat) { s.openChat?.let(onOpenChat) }
    LaunchedEffect(s.done) { if (s.done) onClose() }

    Column(
        Modifier.fillMaxSize().islandPage()
            .statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TopBarButton(Icons.Rounded.Close, "Close", onClose)
            Text(
                when (s.mode) {
                    PickerMode.Direct -> "New chat"
                    PickerMode.Group -> "New group"
                    PickerMode.AddToGroup -> "Add people"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            if (s.busy) {
                Spacer(Modifier.weight(1f))
                CircularProgressIndicator(Modifier.size(24.dp).padding(end = 16.dp), strokeWidth = 2.dp)
            }
        }

        Column(Modifier.padding(horizontal = 24.dp)) {
            if (s.mode == PickerMode.Group) {
                MinicoyTextField(s.groupName, vm::onGroupName, "Group name", maxLength = 80,
                    supportingText = "e.g. Bada village, Boat crew, Class of 2010")
                Spacer(Modifier.height(12.dp))
            }
            OutlinedTextField(
                value = s.query,
                onValueChange = vm::onQuery,
                placeholder = { Text("Search by name") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AnimatedVisibility(s.selected.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(s.selected, key = { it.id }) { p ->
                    Column(
                        Modifier.width(64.dp).clickable { vm.onPick(p) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            Avatar(p.avatarUrl, p.fullName, 48.dp)
                            Icon(
                                Icons.Rounded.Close, contentDescription = "Remove ${p.fullName}",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.align(Alignment.TopEnd).size(18.dp)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape).padding(2.dp),
                            )
                        }
                        Text(p.fullName.substringBefore(' '), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Box(Modifier.padding(horizontal = 24.dp)) { ErrorBanner(s.error) }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (s.mode == PickerMode.Direct && s.query.isBlank()) item(key = "new-group") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = vm::switchToGroup).padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.GroupAdd, null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(Modifier.width(16.dp))
                    Text("New group", style = MaterialTheme.typography.titleMedium)
                }
            }
            item(key = "list-title") {
                Text(
                    when {
                        s.query.isNotBlank() -> "Results"
                        myVillage != null -> "People in $myVillage"
                        else -> "People you follow or who follow you"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 4.dp),
                )
            }
            when {
                s.searching && s.people.isEmpty() -> item(key = "loading") {
                    SkeletonCards(3, Modifier.padding(top = 8.dp))
                }
                s.people.isEmpty() -> item(key = "none") {
                    Text(
                        if (myVillage == null && s.query.trim().trimStart('@').length < 3) "Type at least 3 letters of someone's name or username to find them."
                        else if (s.query.isBlank()) "Nobody from your village has joined yet. Search for anyone by name."
                        else "No one called \"${s.query.trim()}\" yet. Invite them to join Minicoy Connect!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
                else -> items(s.people, key = { it.id }) { p ->
                    val already = p.id in s.existing
                    val picked = s.selected.any { it.id == p.id }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .clickable(enabled = !already && !s.busy) { vm.onPick(p) }
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(p.avatarUrl, p.fullName, 48.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.fullName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (already) "Already in the group" else listOfNotNull(p.username?.let { "@$it" }, p.village).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (s.mode != PickerMode.Direct && !already) Icon(
                            if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (picked) "Selected" else null,
                            tint = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }

        if (s.mode != PickerMode.Direct) {
            Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                val n = s.selected.size
                PrimaryButton(
                    if (s.mode == PickerMode.Group) (if (n == 0) "Create group" else "Create group with $n")
                    else (if (n == 0) "Add people" else "Add $n"),
                    vm::confirm,
                    loading = s.busy,
                )
            }
        }
    }
}
