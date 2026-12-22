package com.minicoy.connect.ui.market

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import com.minicoy.connect.ui.components.FilledIconButton
import com.minicoy.connect.ui.components.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.minicoy.connect.data.model.Business
import com.minicoy.connect.data.model.BusinessItem
import com.minicoy.connect.data.model.BusinessKind
import com.minicoy.connect.data.model.Offer
import com.minicoy.connect.data.model.OrderStatus
import com.minicoy.connect.data.model.rupees
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.pressScale
import java.time.Duration
import java.time.OffsetDateTime

fun BusinessKind.icon(): ImageVector = if (this == BusinessKind.Restaurant) Icons.Rounded.Restaurant else Icons.Rounded.Storefront

/** Photo, or a tinted placeholder with the business icon when there's none. */
@Composable
fun MarketPhoto(url: String?, kind: BusinessKind, modifier: Modifier, iconSize: Int = 32) {
    Box(modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(kind.icon(), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(iconSize.dp))
    }
}

@Composable
fun OpenChip(open: Boolean?, modifier: Modifier = Modifier) {
    if (open == null) return
    val c = if (open) Color(0xFF2E9E5B) else MaterialTheme.colorScheme.error
    Row(
        modifier.clip(CircleShape).background(c.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(if (open) "Open now" else "Closed", style = MaterialTheme.typography.labelMedium, color = c)
    }
}

@Composable
fun VerifiedTick(modifier: Modifier = Modifier) =
    Icon(Icons.Rounded.Verified, "Verified by island admins", tint = MaterialTheme.colorScheme.primary, modifier = modifier.size(18.dp))

/** Card in the Eat / Shops strips. */
@Composable
fun BusinessCard(b: Business, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.width(220.dp).pressScale(0.96f).islandCard(elevation = 8.dp)
            .background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick),
    ) {
        MarketPhoto(b.cover, b.type, Modifier.fillMaxWidth().height(120.dp))
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (b.verified) { Spacer(Modifier.width(4.dp)); VerifiedTick() }
            }
            Text(
                listOfNotNull(b.type.label, b.village).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
            OpenChip(b.isOpen())
        }
    }
}

/** A horizontal strip with a heading and "See all". */
@Composable
fun <T> MarketStrip(title: String, items: List<T>, key: (T) -> Any, onSeeAll: (() -> Unit)?, card: @Composable (T) -> Unit) {
    if (items.isEmpty()) return
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text("See all") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = key) { card(it) }
        }
    }
}

fun endsLabel(endsAt: String): String {
    val end = runCatching { OffsetDateTime.parse(endsAt) }.getOrNull() ?: return ""
    val left = Duration.between(OffsetDateTime.now(), end)
    return when {
        left.isNegative -> "Ended"
        left.toHours() < 1 -> "Ends within the hour"
        left.toHours() < 24 -> "Ends today"
        left.toDays() < 2 -> "Ends tomorrow"
        else -> "${left.toDays()} days left"
    }
}

@Composable
fun OfferCard(o: Offer, onClick: () -> Unit, modifier: Modifier = Modifier, wide: Boolean = false) {
    val ended = endsLabel(o.endsAt) == "Ended"
    Column(
        modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier.width(240.dp))
            .pressScale(0.96f).islandCard(elevation = 8.dp)
            .background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick)
            .graphicsLayer { alpha = if (ended) 0.55f else 1f },
    ) {
        Box(Modifier.fillMaxWidth().height(if (wide) 140.dp else 110.dp)) {
            MarketPhoto(o.photoUrl ?: o.business?.photos?.firstOrNull(), BusinessKind.of(o.business?.kind ?: "shop"), Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))))
            o.badge?.let {
                Row(
                    Modifier.align(Alignment.TopStart).padding(10.dp).clip(CircleShape).background(Color(0xFFE85D3F)).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.LocalOffer, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
                }
            }
            Text(
                endsLabel(o.endsAt), style = MaterialTheme.typography.labelMedium, color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(o.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            o.business?.let { Text(listOfNotNull(it.name, it.village).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
            if (wide) o.details?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** − 2 + stepper; shows a single "Add" button until the first one is added. */
@Composable
fun QtyStepper(qty: Int, enabled: Boolean, onAdd: () -> Unit, onRemove: () -> Unit) {
    AnimatedContent(qty > 0, transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) }, label = "qty") { some ->
        if (!some) FilledTonalIconButton(onClick = onAdd, enabled = enabled, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Add, "Add") }
        else Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Remove, "One less") }
            AnimatedContent(qty, label = "n") { n -> Text("$n", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            FilledIconButton(onClick = onAdd, enabled = enabled, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "One more") }
        }
    }
}

@Composable
fun ItemRow(
    item: BusinessItem,
    qty: Int,
    canOrder: Boolean,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    onClick: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .graphicsLayer { alpha = if (item.available) 1f else 0.5f },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            Text(
                rupees(item.price) + (item.unit?.let { " / $it" } ?: "") + if (!item.available) " · Sold out" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            item.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (item.photoUrl != null) {
            Spacer(Modifier.width(12.dp))
            AsyncImage(item.photoUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))
        }
        Spacer(Modifier.width(12.dp))
        when {
            trailing != null -> trailing()
            canOrder && item.available -> QtyStepper(qty, true, onAdd, onRemove)
        }
    }
}

@Composable
fun StatusPill(status: OrderStatus, modifier: Modifier = Modifier) {
    val c = when (status) {
        OrderStatus.Placed -> Color(0xFFE0A030)
        OrderStatus.Accepted -> MaterialTheme.colorScheme.primary
        OrderStatus.Ready -> Color(0xFF2E9E5B)
        OrderStatus.Collected -> MaterialTheme.colorScheme.onSurfaceVariant
        OrderStatus.Rejected, OrderStatus.Cancelled -> MaterialTheme.colorScheme.error
    }
    val pulse by animateFloatAsState(if (status == OrderStatus.Ready) 1f else 0.96f, spring(dampingRatio = 0.4f), label = "pill")
    Text(
        status.label, style = MaterialTheme.typography.labelMedium, color = c,
        modifier = modifier.graphicsLayer { scaleX = pulse; scaleY = pulse }
            .clip(CircleShape).background(c.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Square photo tile used in the business editor. */
@Composable
fun PhotoTile(url: String, cover: Boolean, onRemove: () -> Unit, onCover: () -> Unit) {
    Box(Modifier.size(96.dp).clip(RoundedCornerShape(16.dp))) {
        AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clickable(onClickLabel = "Make cover photo", onClick = onCover))
        if (cover) Text(
            "Cover", style = MaterialTheme.typography.labelSmall, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        FilledTonalIconButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp)) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Remove, "Remove photo", modifier = Modifier.size(16.dp))
        }
    }
}

fun Modifier.squarePhoto(): Modifier = this.aspectRatio(1f)
