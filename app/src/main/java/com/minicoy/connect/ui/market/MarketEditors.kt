package com.minicoy.connect.ui.market

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import com.minicoy.connect.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.minicoy.connect.ui.components.Switch
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.model.Business
import com.minicoy.connect.data.model.BusinessGroup
import com.minicoy.connect.data.model.Categories
import com.minicoy.connect.data.model.IslandZone
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.IslandChip
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.social.SubScreen
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The shared editor frame: scrolling form above the keyboard, save button at the bottom. */
@Composable
private fun EditorFrame(title: String, onBack: () -> Unit, error: String?, saveLabel: String, saving: Boolean, canSave: Boolean, onSave: () -> Unit, content: @Composable () -> Unit) {
    SubScreen(title, onBack) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                content()
            }
            // Errors sit right above the button so they're seen even when the form is scrolled.
            Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ErrorBanner(error)
                PrimaryButton(saveLabel, onSave, enabled = canSave, loading = saving)
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun PickerField(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SinglePhoto(url: String?, uploading: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)).clickable(onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            uploading -> CircularProgressIndicator()
            url != null -> AsyncImage(url, "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.AddAPhoto, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text("Add a photo (optional)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (url != null && !uploading) TextButton(onClick = onRemove) { Text("Remove photo") }
}

// ====================================================================== business

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EditBusinessScreen(businessId: String?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val container = appContainer()
    val vm: EditBusinessViewModel = viewModel(key = "edit-biz-$businessId") { EditBusinessViewModel(businessId, container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.addPhoto(context, it) } }
    var timeFor by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<BusinessGroup?>(null) }
    val group = picked ?: s.category?.group
    LaunchedEffect(s.savedId) { s.savedId?.let(onSaved) }

    EditorFrame(
        if (businessId == null) "Add your business" else "Edit business", onBack, s.error,
        if (businessId == null) "Create business" else "Save changes", s.saving, s.canSave, vm::save,
    ) {
        Label("What is it?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BusinessGroup.entries.filter { Categories.inGroup(it).isNotEmpty() }.forEach { g ->
                IslandChip(g.label, selected = group == g, onClick = {
                    picked = g
                    // A group with one kind needs no second question; changing group drops the old answer.
                    vm.onCategory(Categories.inGroup(g).singleOrNull() ?: s.category?.takeIf { it.group == g })
                })
            }
        }
        val kinds = group?.let { g -> Categories.inGroup(g).let { l -> s.category?.takeIf { c -> c.group == g && c !in l }?.let { l + it } ?: l } }.orEmpty()
        if (kinds.size > 1) {
            Label("Which kind?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEach { c -> IslandChip(c.label, selected = s.category?.key == c.key, onClick = { vm.onCategory(c) }) }
            }
        }
        MinicoyTextField(s.name, vm::onName, "Name", maxLength = 80)
        Label("Village")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Villages.all.forEach { v -> IslandChip(v, selected = s.village == v, onClick = { vm.onVillage(v) }) }
        }
        MinicoyTextField(s.about, vm::onAbout, if (s.takesOrders) "About (specials, seating, parcel…)" else "About (what you sell or do)", singleLine = false, minLines = 3, maxLength = 1000)
        MinicoyTextField(s.phone, vm::onPhone, "Phone", keyboardType = KeyboardType.Phone)
        MinicoyTextField(s.whatsapp, vm::onWhatsapp, "WhatsApp (if different)", keyboardType = KeyboardType.Phone)

        Label("Opening hours")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PickerField(Icons.Rounded.Schedule, s.opensAt?.let { "Opens ${Business.clock(it)}" } ?: "Opens…", { timeFor = "open" }, Modifier.weight(1f))
            PickerField(Icons.Rounded.Schedule, s.closesAt?.let { "Closes ${Business.clock(it)}" } ?: "Closes…", { timeFor = "close" }, Modifier.weight(1f))
        }
        Text("Closed on", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Business.DayNames.forEachIndexed { i, d -> IslandChip(d, selected = i in s.closedDays, onClick = { vm.toggleDay(i) }) }
        }

        if (s.takesOrders) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Take pickup orders in the app", style = MaterialTheme.typography.titleSmall)
                Text("Customers order, you mark it ready, they collect and pay cash.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(s.acceptsOrders, vm::onAcceptsOrders)
        }

        Label("Photos (up to 6; tap one to make it the cover)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.photos.forEachIndexed { i, url -> PhotoTile(url, cover = i == 0, onRemove = { vm.removePhoto(url) }, onCover = { vm.makeCover(url) }) }
            if (s.photos.size < 6) Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                    .clickable(enabled = !s.uploading) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center,
            ) {
                if (s.uploading) CircularProgressIndicator(Modifier.size(24.dp)) else Icon(Icons.Rounded.AddAPhoto, "Add photo", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    timeFor?.let { which ->
        val initial = (if (which == "open") s.opensAt else s.closesAt) ?: if (which == "open") LocalTime.of(8, 0) else LocalTime.of(21, 0)
        val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { timeFor = null },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(state.hour, state.minute)
                    if (which == "open") vm.onOpens(t) else vm.onCloses(t)
                    timeFor = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { if (which == "open") vm.onOpens(null) else vm.onCloses(null); timeFor = null }) { Text("Clear") } },
            text = { TimePicker(state = state) },
        )
    }
}

// ====================================================================== item

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditItemScreen(businessId: String, itemId: String?, onBack: () -> Unit) {
    val container = appContainer()
    val vm: EditItemViewModel = viewModel(key = "edit-item-$businessId-$itemId") { EditItemViewModel(businessId, itemId, container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.setPhoto(context, it) } }
    LaunchedEffect(s.saved) { if (s.saved) onBack() }

    EditorFrame(
        if (itemId == null) (if (s.restaurant) "Add a dish" else "Add a product") else "Edit item", onBack, s.error,
        if (itemId == null) "Add item" else "Save", s.saving, s.canSave, vm::save,
    ) {
        SinglePhoto(s.photo, s.uploading, { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, vm::removePhoto)
        MinicoyTextField(s.name, vm::onName, if (s.restaurant) "Dish name" else "Product name", maxLength = 80)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MinicoyTextField(s.price, vm::onPrice, "Price (₹)", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
            MinicoyTextField(s.unit, vm::onUnit, if (s.restaurant) "Per (plate, cup…)" else "Per (kg, piece…)", modifier = Modifier.weight(1f), maxLength = 20)
        }
        MinicoyTextField(s.section, vm::onSection, if (s.restaurant) "Section (Breakfast, Rice, Drinks…)" else "Section (Grocery, Fish, Household…)", maxLength = 40)
        if (s.sections.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.sections.forEach { sec -> IslandChip(sec, selected = s.section == sec, onClick = { vm.onSection(sec) }) }
        }
        MinicoyTextField(s.description, vm::onDescription, "Description (optional)", singleLine = false, minLines = 2, maxLength = 300)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Available now", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(s.available, vm::onAvailable)
        }
    }
}

// ====================================================================== offer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditOfferScreen(businessId: String, offerId: String?, onBack: () -> Unit) {
    val container = appContainer()
    val vm: EditOfferViewModel = viewModel(key = "edit-offer-$businessId-$offerId") { EditOfferViewModel(businessId, offerId, container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.setPhoto(context, it) } }
    var pickDate by remember { mutableStateOf(false) }
    LaunchedEffect(s.saved) { if (s.saved) onBack() }

    EditorFrame(
        if (offerId == null) "New offer" else "Edit offer", onBack, s.error,
        if (offerId == null) "Post offer" else "Save", s.saving, s.canSave, vm::save,
    ) {
        SinglePhoto(s.photo, s.uploading, { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, vm::removePhoto)
        MinicoyTextField(s.title, vm::onTitle, "Offer (e.g. Free tea with every breakfast)", maxLength = 80)
        MinicoyTextField(s.badge, vm::onBadge, "Short tag (e.g. 20% off, Buy 2 get 1)", maxLength = 24)
        MinicoyTextField(s.details, vm::onDetails, "Details (optional)", singleLine = false, minLines = 2, maxLength = 500)
        Label("Ends")
        PickerField(Icons.Rounded.CalendarMonth, "End of " + s.endsOn.format(DateTimeFormatter.ofPattern("EEE d MMM")), { pickDate = true })
        Text("It disappears from the app automatically after this day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = s.endsOn.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { vm.onEnds(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

