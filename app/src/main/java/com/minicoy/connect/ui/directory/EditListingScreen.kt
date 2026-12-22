package com.minicoy.connect.ui.directory

import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.components.IslandChip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.DirectoryRepository
import com.minicoy.connect.data.Phones
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.model.DirectoryInput
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.data.toUserMessage
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditListingViewModel(
    private val id: String?,
    me: Profile,
    private val repo: DirectoryRepository,
) : ViewModel() {
    data class State(
        val loading: Boolean = false,
        val name: String = "",
        val category: DirectoryCategory? = null,
        val village: String? = null,
        val phone: String = "",
        val sameWhatsApp: Boolean = true,
        val whatsapp: String = "",
        val description: String = "",
        val saving: Boolean = false,
        val error: String? = null,
        val done: Boolean = false,
    )

    // A new listing starts with the person's own name and village: most people list themselves.
    private val _state = MutableStateFlow(
        if (id == null) State(name = me.fullName, village = me.village) else State(loading = true),
    )
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        if (id != null) viewModelScope.launch {
            try {
                val e = repo.get(id)
                if (e == null) _state.update { it.copy(done = true) }
                else _state.update {
                    it.copy(
                        name = e.name,
                        category = DirectoryCategory.of(e.category),
                        village = e.village,
                        phone = e.phone.orEmpty(),
                        sameWhatsApp = e.whatsapp == null || e.whatsapp == e.phone,
                        whatsapp = e.whatsapp?.takeIf { w -> w != e.phone }.orEmpty(),
                        description = e.description.orEmpty(),
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun onName(v: String) = _state.update { it.copy(name = v, error = null) }
    fun onCategory(c: DirectoryCategory) = _state.update { it.copy(category = c, error = null) }
    fun onVillage(v: String) = _state.update { it.copy(village = if (it.village == v) null else v, error = null) }
    fun onPhone(v: String) = _state.update { it.copy(phone = v.filter { c -> c.isDigit() || c in "+ -" }.take(20), error = null) }
    fun onSameWhatsApp(v: Boolean) = _state.update { it.copy(sameWhatsApp = v, error = null) }
    fun onWhatsApp(v: String) = _state.update { it.copy(whatsapp = v.filter { c -> c.isDigit() || c in "+ -" }.take(20), error = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v.take(500), error = null) }

    fun save() {
        val s = _state.value
        val phone = s.phone.takeIf { it.isNotBlank() }?.let(Phones::clean)
        val whatsapp = if (s.sameWhatsApp) phone else s.whatsapp.takeIf { it.isNotBlank() }?.let(Phones::clean)
        val problem = when {
            s.name.isBlank() -> "Please add a name."
            s.category == null -> "Please pick a category."
            phone == null && whatsapp == null -> "Add a phone or WhatsApp number so people can reach you."
            phone != null && !Phones.isValid(phone) -> "That phone number doesn't look right."
            whatsapp != null && !Phones.isValid(whatsapp) -> "That WhatsApp number doesn't look right."
            else -> null
        }
        if (problem != null) { _state.update { it.copy(error = problem) }; return }
        val input = DirectoryInput(
            name = s.name.trim().take(80),
            category = s.category!!.key,
            village = s.village,
            phone = phone,
            whatsapp = whatsapp,
            description = s.description.trim().ifEmpty { null },
        )
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            try {
                if (id == null) repo.create(input) else repo.update(id, input)
                _state.update { it.copy(done = true) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage(), saving = false) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditListingScreen(id: String?, me: Profile, onClose: () -> Unit) {
    val container = appContainer()
    val vm: EditListingViewModel = viewModel { EditListingViewModel(id, me, container.directoryRepository) }
    val s by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(s.done) { if (s.done) onClose() }

    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TopBarButton(Icons.Rounded.Close, "Close", onClose, enabled = !s.saving)
            Text(if (id == null) "List my service" else "Edit listing", style = MaterialTheme.typography.titleLarge)
        }
        if (s.loading) {
            Box(Modifier.weight(1f).fillMaxWidth()) { SkeletonCards(2, Modifier.padding(top = 8.dp), withAvatar = false) }
            return@Column
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(8.dp))
            MinicoyTextField(
                s.name, vm::onName, "Name", maxLength = 80,
                supportingText = "Your name, or your shop or boat's name",
            )
            Spacer(Modifier.height(24.dp))

            Text("What do you offer?", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DirectoryCategory.entries.forEach { c ->
                    IslandChip(
                        label = c.label,
                        selected = c == s.category,
                        onClick = { vm.onCategory(c) },
                        icon = c.icon,
                        motion = c.motion,
                        accent = c.tone,
                        minHeight = 48.dp,
                    )
                }
            }
            s.category?.let {
                Spacer(Modifier.height(8.dp))
                Text(it.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))

            Text("Village", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Villages.all.forEach { v ->
                    val selected = v == s.village
                    Box(
                        Modifier.heightIn(min = 40.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { vm.onVillage(v) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            v, style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))

            Text("How people reach you", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            MinicoyTextField(
                s.phone, vm::onPhone, "Phone number", keyboardType = KeyboardType.Phone,
                supportingText = "10-digit mobile, or a landline with 04892",
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("WhatsApp on this number", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Adds a WhatsApp button to your listing.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(checked = s.sameWhatsApp, onCheckedChange = vm::onSameWhatsApp)
            }
            if (!s.sameWhatsApp) {
                Spacer(Modifier.height(12.dp))
                MinicoyTextField(
                    s.whatsapp, vm::onWhatsApp, "WhatsApp number (optional)", keyboardType = KeyboardType.Phone,
                )
            }
            Spacer(Modifier.height(24.dp))

            MinicoyTextField(
                s.description, vm::onDescription, "About (optional)", singleLine = false, minLines = 3, maxLength = 500,
                imeAction = ImeAction.Default,
                supportingText = "What you do, opening hours, prices. ${s.description.length}/500",
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Your listing is visible to everyone signed in to Minicoy Connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            ErrorBanner(s.error)
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            PrimaryButton(if (id == null) "Add to directory" else "Save changes", vm::save, loading = s.saving)
        }
    }
}
