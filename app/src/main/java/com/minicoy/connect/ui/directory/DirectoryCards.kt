package com.minicoy.connect.ui.directory

import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.AnimatedIcon
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Verified
import com.minicoy.connect.ui.components.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.minicoy.connect.data.Phones
import com.minicoy.connect.data.model.DirectoryEntry
import com.minicoy.connect.ui.theme.OceanNavy

private val CardShape = RoundedCornerShape(24.dp)

/** Shared island card treatment (soft shadow on cream, moonlit edge at night). */
fun Modifier.softCard() = this.islandCard(CardShape)

/** Rounded square with the category icon on a soft tint. */
@Composable
fun CategoryIcon(category: DirectoryCategory, size: Dp = 48.dp) {
    Box(
        Modifier.size(size).background(category.tone.copy(alpha = 0.13f), RoundedCornerShape(size / 3)),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedIcon(category.icon, category.motion, category.tone, Modifier.size(size / 2), intensity = 0.8f)
    }
}

@Composable
fun VerifiedMark(modifier: Modifier = Modifier) {
    Icon(Icons.Rounded.Verified, contentDescription = "Verified", tint = MaterialTheme.colorScheme.primary, modifier = modifier.size(18.dp))
}

/** Category grid tile: icon, name, how many listings. */
@Composable
fun CategoryTile(category: DirectoryCategory, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.pressScale(0.96f).softCard()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        CategoryIcon(category, 44.dp)
        Spacer(Modifier.height(12.dp))
        Text(category.label, style = MaterialTheme.typography.titleMedium)
        Text(
            if (count == 0) category.hint else if (count == 1) "1 listing" else "$count listings",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One listing: who, what, where, and a call button right there so it's one tap to ring. */
@Composable
fun EntryCard(entry: DirectoryEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cat = DirectoryCategory.of(entry.category)
    val context = LocalContext.current
    Row(
        modifier.fillMaxWidth().softCard()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(cat)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.verified) {
                    Spacer(Modifier.width(4.dp))
                    VerifiedMark()
                }
            }
            Text(
                listOfNotNull(cat.label, entry.village).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = cat.tone,
            )
            entry.description?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val number = entry.phone ?: entry.whatsapp
        if (number != null) {
            Spacer(Modifier.width(12.dp))
            FilledTonalIconButton(
                onClick = { if (entry.phone != null) dial(context, entry.phone) else openWhatsApp(context, number) },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Rounded.Call, contentDescription = "Call ${entry.name}")
            }
        }
    }
}

/** Opens the dialer with the number filled in: no phone permission needed. */
fun dial(context: Context, number: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Phones.dialUri(number).toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No phone app found", Toast.LENGTH_SHORT).show()
    }
}

fun openWhatsApp(context: Context, number: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Phones.whatsappUrl(number).toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "WhatsApp isn't installed", Toast.LENGTH_SHORT).show()
    }
}
