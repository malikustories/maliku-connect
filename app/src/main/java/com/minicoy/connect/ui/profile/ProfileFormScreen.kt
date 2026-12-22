package com.minicoy.connect.ui.profile

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minicoy.connect.ui.components.CropFor
import com.minicoy.connect.ui.components.PhotoCropper
import com.minicoy.connect.ui.sea.islandPage
import com.minicoy.connect.ui.components.TopBarButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.minicoy.connect.data.Villages
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.AvatarSizeLarge
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.GlowBadge
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton

/**
 * Used twice: first-time setup (isSetup = true, ends with a welcome celebration)
 * and "Edit profile" from the Profile tab.
 */
@Composable
fun ProfileFormScreen(
    profile: Profile,
    isSetup: Boolean,
    onSaved: (Profile) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val container = appContainer()
    val vm: ProfileFormViewModel = viewModel(key = "profile-form-${profile.id}-$isSetup") {
        ProfileFormViewModel(profile, container.profileRepository, container.appContext)
    }
    val s by vm.state.collectAsStateWithLifecycle()

    val saved = s.saved
    if (saved != null && isSetup) {
        WelcomeCelebration(saved) { onSaved(saved) }
        return
    }
    LaunchedEffect(saved) { if (saved != null && !isSetup) onSaved(saved) }

    // A picked photo opens in the cropper first. The untouched originals are kept while this screen is
    // open, so the cut can be adjusted without choosing the photo again.
    var cropping by remember { mutableStateOf<Pair<CropFor, android.net.Uri>?>(null) }
    var photoSource by remember { mutableStateOf<android.net.Uri?>(null) }
    var coverSource by remember { mutableStateOf<android.net.Uri?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> cropping = CropFor.Avatar to uri } }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> cropping = CropFor.Cover to uri } }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            if (onBack != null) {
                TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            } else Spacer(Modifier.height(16.dp))
            Spacer(Modifier.height(8.dp))
            Text(if (isSetup) "Set up your profile" else "Edit profile", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                if (isSetup) "Pick a username so neighbours can find you. Your email always stays private."
                else "Update your photo, cover, name, username, village or bio.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))

            // Cover photo
            CoverPicker(
                cover = s.pickedCover ?: s.coverUrl,
                onPick = { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = if (s.pickedCover != null || s.coverUrl != null) ({ coverSource = null; vm.removeCover() }) else null,
                onAdjust = coverSource?.takeIf { s.pickedCover != null }?.let { uri -> { cropping = CropFor.Cover to uri } },
            )
            Spacer(Modifier.height(24.dp))

            // Photo picker
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Choose photo") {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
            ) {
                if (s.pickedPhoto != null) {
                    AsyncImage(
                        model = s.pickedPhoto, contentDescription = "Your photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(AvatarSizeLarge).clip(CircleShape),
                    )
                } else {
                    Avatar(s.avatarUrl, s.fullName, AvatarSizeLarge)
                }
                Box(
                    Modifier.align(Alignment.BottomEnd).size(40.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(3.dp, MaterialTheme.colorScheme.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.CameraAlt, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            val source = photoSource
            if (source != null && s.pickedPhoto != null) com.minicoy.connect.ui.components.TextButton(
                onClick = { cropping = CropFor.Avatar to source }, modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Move and resize") }
            else Text(
                if (s.avatarUrl == null) "Add a photo" else "Tap to change your photo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(32.dp))

            MinicoyTextField(s.fullName, vm::onName, "Full name", maxLength = 80)
            Spacer(Modifier.height(16.dp))
            com.minicoy.connect.ui.components.UsernameField(
                s.username, vm::onUsername, s.usernameProblem, s.usernameChecking, s.usernameOk,
                hint = if (isSetup || profile.username == null) "How people find and mention you."
                else "You can change your username once every 30 days.",
            )
            if (s.usernameChanged && s.usernameProblem == null) {
                Text(
                    "After this change you'll have to wait 30 days to change it again. Others can't take @${profile.username} for 14 days.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                )
            }
            Spacer(Modifier.height(24.dp))

            Text("Your village", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            VillagePicker(selected = s.village, onSelect = vm::onVillage)
            Spacer(Modifier.height(24.dp))

            MinicoyTextField(
                s.bio, vm::onBio, "About you (optional)",
                singleLine = false, minLines = 3, maxLength = 300, imeAction = ImeAction.Default,
                supportingText = "${s.bio.length}/300",
            )
            Spacer(Modifier.height(24.dp))
            Text("Your birthday", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            com.minicoy.connect.ui.components.BirthdateField(s.birthdate, vm::onBirthdate)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    Text("Celebrate my birthday publicly", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (s.showBirthday) "On your birthday everyone sees a birthday banner on your profile and can send a wish. Your age and year stay private."
                        else "Private: nobody sees your birthday.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                com.minicoy.connect.ui.components.Switch(s.showBirthday, vm::onShowBirthday)
            }
            Spacer(Modifier.height(16.dp))
            ErrorBanner(s.error)
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            PrimaryButton(
                if (isSetup) "Save and continue" else "Save changes",
                vm::save,
                enabled = s.canSave,
                loading = s.saving,
            )
        }
    }
        // Pulled up over the form like a sheet; the last photo stays in place while it slides away.
        var shown by remember { mutableStateOf<Pair<CropFor, android.net.Uri>?>(null) }
        LaunchedEffect(cropping) { cropping?.let { shown = it } }
        androidx.compose.animation.AnimatedVisibility(
            cropping != null,
            enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(0.82f, 260f)) { it },
            exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(300)) { it },
        ) {
            (cropping ?: shown)?.let { (purpose, uri) ->
                PhotoCropper(uri, purpose, onDone = { cut ->
                    if (purpose == CropFor.Avatar) { photoSource = uri; vm.onPhoto(cut) } else { coverSource = uri; vm.onCover(cut) }
                    cropping = null
                }, onCancel = { cropping = null })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VillagePicker(selected: String?, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Villages.all.forEach { village ->
            val isSelected = village == selected
            val bg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
            val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, if (isSelected) bg else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onSelect(village) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(village, style = MaterialTheme.typography.labelMedium, color = fg)
            }
        }
    }
}

/** Peak moment: finishing setup. A bouncy check, a warm welcome, one clear next step. */
@Composable
private fun WelcomeCelebration(profile: Profile, onContinue: () -> Unit) {
    val scale = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.scale(scale.value)) {
                GlowBadge(size = 112) {
                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                }
            }
            Spacer(Modifier.height(32.dp))
            Text(
                "Welcome to Maliku, ${profile.firstName}!",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "You're part of the ${profile.village} community now. Say hello in the feed or find a service you need.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        PrimaryButton("Let's go", onContinue)
    }
}

/** Wide cover photo with a "change" chip; empty state invites adding one. */
@Composable
private fun CoverPicker(cover: Any?, onPick: () -> Unit, onRemove: (() -> Unit)?, onAdjust: (() -> Unit)? = null) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(3f).clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape)
            .clickable(onClickLabel = "Choose cover photo", onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            AsyncImage(cover, "Cover photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("Add a cover photo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        androidx.compose.foundation.layout.Row(
            Modifier.align(Alignment.BottomEnd).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onAdjust != null) {
                Box(
                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                        .clickable(onClickLabel = "Move and resize the cover", onClick = onAdjust).padding(horizontal = 12.dp, vertical = 6.dp),
                ) { Text("Adjust", style = MaterialTheme.typography.labelMedium) }
            }
            if (onRemove != null) {
                Box(
                    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                        .clickable(onClickLabel = "Remove cover", onClick = onRemove).padding(horizontal = 12.dp, vertical = 6.dp),
                ) { Text("Remove", style = MaterialTheme.typography.labelMedium) }
            }
            Box(
                Modifier.size(36.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.CameraAlt, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
