package com.minicoy.connect.ui.news

import com.minicoy.connect.ui.theme.adaptive
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.motion.AnimatedIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minicoy.connect.data.model.Announcement
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.theme.OceanNavy

private val CardShape = RoundedCornerShape(24.dp)

private fun Modifier.softCard() = this.islandCard(CardShape)

/** Small colour-coded label: icon + category name on a 10% tint. */
@Composable
fun SourceBadge(official: Boolean, modifier: Modifier = Modifier) {
    val tone = if (official) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.background(tone.copy(alpha = 0.10f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            if (official) Icons.Rounded.Verified else Icons.Rounded.Groups, null,
            tint = tone, modifier = Modifier.size(14.dp),
        )
        Text(if (official) "Official" else "Community", style = MaterialTheme.typography.labelSmall, color = tone)
    }
}

@Composable
fun CategoryBadge(category: NewsCategory, modifier: Modifier = Modifier) {
    Row(
        modifier.background(category.tone.copy(alpha = 0.12f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AnimatedIcon(category.icon, category.motion, category.tone, Modifier.size(16.dp), intensity = 0.7f)
        Text(category.label, style = MaterialTheme.typography.labelMedium, color = category.tone)
    }
}

/** Calendar-page style date block used for events. */
@Composable
fun DateBlock(timestamp: String?, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val t = parseLocal(timestamp) ?: return
    Column(
        modifier.size(64.dp).background(color.copy(alpha = 0.10f), RoundedCornerShape(16.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(t.monthShort(), style = MaterialTheme.typography.labelSmall, color = color)
        Text(t.dayOfMonth.toString(), style = MaterialTheme.typography.headlineSmall, color = color)
    }
}

@Composable
fun AnnouncementCard(item: Announcement, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cat = NewsCategory.of(item.category)
    Row(
        modifier.fillMaxWidth().softCard()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        if (item.eventAt != null) {
            DateBlock(item.eventAt, cat.tone)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(cat)
                Spacer(Modifier.width(6.dp))
                SourceBadge(item.official)
                Spacer(Modifier.weight(1f))
                if (item.pinned) {
                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(timeAgo(item.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            parseLocal(item.eventAt)?.let { t ->
                Spacer(Modifier.height(4.dp))
                Text("${t.dayLabel()} · ${t.timeLabel()}", style = MaterialTheme.typography.labelMedium, color = cat.tone)
            }
            Spacer(Modifier.height(4.dp))
            com.minicoy.connect.ui.components.DragOutText(
                item.body, MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, lines = 3, tint = cat.tone.adaptive(),
            )
        }
    }
}

/** Compact card for the horizontal "Coming up" row. */
@Composable
fun EventChipCard(item: Announcement, onClick: () -> Unit) {
    val cat = NewsCategory.Event
    val t = parseLocal(item.eventAt)
    Column(
        Modifier.width(200.dp).pressScale(0.96f).softCard()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateBlock(item.eventAt, cat.tone, Modifier)
            Spacer(Modifier.width(12.dp))
            if (t != null) Text(t.timeLabel(), style = MaterialTheme.typography.labelMedium, color = cat.tone)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.height(48.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
