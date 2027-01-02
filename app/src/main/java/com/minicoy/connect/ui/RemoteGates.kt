package com.minicoy.connect.ui

import com.minicoy.connect.ui.sea.islandPage
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minicoy.connect.BuildConfig
import com.minicoy.connect.data.AppConfig
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.components.islandCard

/** Opens the APK link in the browser, which downloads it; Android then offers to install. */
fun openDownload(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Sits over the whole app. In order: maintenance mode (admins can still get in), a required
 * update (version too old to use), then a dismissible "update available" card.
 */
@Composable
fun RemoteGates(isAdmin: Boolean) {
    val store = appContainer().appConfig
    val config by store.config.collectAsStateWithLifecycle()
    val dismissed by store.dismissedVersion.collectAsStateWithLifecycle()
    val context = LocalContext.current
    when {
        config.maintenanceMessage != null && !isAdmin -> FullGate(
            icon = { Icon(Icons.Rounded.Construction, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp)) },
            title = "Back soon",
            body = config.maintenanceMessage!!,
            action = null,
        )
        config.mustUpdate -> FullGate(
            icon = { Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp)) },
            title = "Please update Minicoy Connect",
            body = "This version (${BuildConfig.VERSION_NAME}) is too old to keep working. Download version ${config.latestVersionName}, then open the file to install it over this one. Your account and data stay." +
                (config.releaseNotes?.let { "\n\nWhat's new: $it" } ?: ""),
            action = { PrimaryButton("Download update", { openDownload(context, config.apkUrl) }) },
        )
        else -> UpdateCard(config, visible = config.updateAvailable && dismissed < config.latestVersionCode,
            onUpdate = { openDownload(context, config.apkUrl) }, onLater = { store.dismiss(config.latestVersionCode) })
    }
}

@Composable
private fun FullGate(icon: @Composable () -> Unit, title: String, body: String, action: (@Composable () -> Unit)?) {
    Box(
        Modifier.fillMaxSize().islandPage().clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            icon()
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (action != null) { Spacer(Modifier.height(8.dp)); action() }
        }
    }
}

@Composable
private fun UpdateCard(config: AppConfig, visible: Boolean, onUpdate: () -> Unit, onLater: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(
                Modifier.navigationBarsPadding().padding(16.dp).fillMaxWidth().islandCard(elevation = 16.dp)
                    .background(MaterialTheme.colorScheme.surface).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Update available: ${config.latestVersionName}", style = MaterialTheme.typography.titleMedium)
                }
                config.releaseNotes?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text("Download it, then open the file to install. Your account and data stay.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Later", onLater, Modifier.weight(1f))
                    PrimaryButton("Update", onUpdate, Modifier.weight(1f))
                }
            }
        }
    }
}

/** A message for everyone, set on the server (e.g. "Ship schedule changed today"). */
@Composable
fun ServerBanner(modifier: Modifier = Modifier) {
    val config by appContainer().appConfig.config.collectAsStateWithLifecycle()
    val text = config.bannerText ?: return
    val context = LocalContext.current
    Row(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .then(config.bannerLink?.let { link -> Modifier.clickable { openDownload(context, link) } } ?: Modifier)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Campaign, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(com.minicoy.connect.ui.components.tapText(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
        if (config.bannerLink != null) TextButton(onClick = { openDownload(context, config.bannerLink!!) }) { Text("Open") }
    }
}
