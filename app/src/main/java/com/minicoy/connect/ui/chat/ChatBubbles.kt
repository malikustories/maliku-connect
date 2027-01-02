package com.minicoy.connect.ui.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minicoy.connect.data.model.ChatMessage
import com.minicoy.connect.data.model.MessageKind
import com.minicoy.connect.data.model.Person
import com.minicoy.connect.data.model.formatDuration
import com.minicoy.connect.ui.motion.shimmer
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** Everything one bubble needs, so the list item stays a plain, stable call. */
class BubbleModel(
    val m: UiMessage,
    val mine: Boolean,
    val showName: Boolean,
    val showTime: Boolean,
    val sender: Person?,
    val quote: ChatMessage?,
    val quoteMissing: Boolean,
    val quoteSender: String?,
    val reactions: Map<String, String>,
    val receipt: Receipt,
    val highlighted: Boolean,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    b: BubbleModel,
    myId: String,
    mediaUrl: suspend (String) -> String?,
    onLongPress: () -> Unit,
    onReply: () -> Unit,
    onQuoteClick: (String) -> Unit,
    onOpenImage: (ChatMessage) -> Unit,
    onOpenFile: (ChatMessage) -> Unit,
    onReactionTap: (String) -> Unit,
) {
    val mine = b.mine
    val msg = b.m.msg
    val shape = RoundedCornerShape(
        topStart = 20.dp, topEnd = 20.dp,
        bottomStart = if (mine || !b.showTime) 20.dp else 6.dp,
        bottomEnd = if (!mine || !b.showTime) 20.dp else 6.dp,
    )
    val bubbleColor = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val onBubble = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val subtle = onBubble.copy(alpha = 0.7f)
    val highlight by animateColorAsState(
        if (b.highlighted) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f) else Color.Transparent, label = "hl",
    )

    // Swipe right to reply.
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val trigger = with(density) { 64.dp.toPx() }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val fired = remember { booleanArrayOf(false) }

    Box(
        Modifier.fillMaxWidth()
            .background(highlight, RoundedCornerShape(12.dp))
            .then(if (b.m.pending) Modifier else Modifier.pointerInput(msg.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (drag.value >= trigger) onReply()
                        fired[0] = false
                        scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.6f)) }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f) } },
                ) { change, amount ->
                    val next = (drag.value + amount).coerceIn(0f, trigger * 1.4f)
                    if (next != drag.value) change.consume()
                    scope.launch { drag.snapTo(next) }
                    if (next >= trigger && !fired[0]) { fired[0] = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                }
            })
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Reply") { onReply(); true },
                    CustomAccessibilityAction("More actions") { onLongPress(); true },
                )
            },
    ) {
        // Reply arrow that fades in behind the bubble as it slides.
        Icon(
            Icons.AutoMirrored.Rounded.Reply, null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(22.dp)
                .graphicsLayer { alpha = (drag.value / trigger).coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * alpha; scaleY = scaleX },
        )
        Column(
            Modifier.fillMaxWidth().offset { IntOffset(drag.value.roundToInt(), 0) }
                .padding(top = if (b.showName) 8.dp else 0.dp),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        ) {
            if (b.showName) Text(
                b.sender?.fullName ?: "Former member",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
            )
            Column(
                Modifier.widthIn(max = 300.dp)
                    .clip(shape)
                    .background(bubbleColor)
                    .then(if (mine) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape))
                    .combinedClickable(
                        onClick = {
                            when (msg.kind) {
                                MessageKind.IMAGE -> if (!b.m.pending) onOpenImage(msg)
                                MessageKind.VIDEO, MessageKind.FILE -> if (!b.m.pending) onOpenFile(msg)
                                else -> {}
                            }
                        },
                        onLongClick = { if (!b.m.pending) onLongPress() },
                        onLongClickLabel = "Message actions",
                    )
                    .padding(4.dp),
            ) {
                if (msg.forwarded) Row(Modifier.padding(start = 10.dp, top = 4.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shortcut, null, tint = subtle, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Forwarded", style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic), color = subtle)
                }
                if (b.quote != null || b.quoteMissing) QuoteBox(b, mine, onQuoteClick)
                when (msg.kind) {
                    MessageKind.IMAGE -> ImageContent(b, mediaUrl)
                    MessageKind.VIDEO, MessageKind.FILE -> FileContent(msg, onBubble, mine)
                    MessageKind.VOICE -> VoiceContent(b, onBubble, mine, mediaUrl)
                }
                if (msg.body.isNotBlank()) Text(
                    com.minicoy.connect.ui.components.tapText(msg.body, link = if (mine) onBubble else MaterialTheme.colorScheme.primary),
                    style = MaterialTheme.typography.bodyLarge,
                    color = onBubble,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
                // Time, edited and read receipt, tucked in the corner.
                Row(
                    Modifier.align(Alignment.End).padding(start = 12.dp, end = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (msg.editedAt != null) Text("edited", style = MaterialTheme.typography.labelSmall, color = subtle)
                    Text(b.m.instant.atZone(ZoneId.systemDefault()).format(timeFmt), style = MaterialTheme.typography.labelSmall, color = subtle)
                    if (mine) ReceiptIcon(b.receipt, onBubble)
                }
            }
            if (b.reactions.isNotEmpty()) ReactionChips(b.reactions, myId, mine, onReactionTap)
        }
    }
}

@Composable
private fun ReceiptIcon(r: Receipt, onBubble: Color) {
    when (r) {
        Receipt.Sending -> Icon(Icons.Rounded.Schedule, "Sending", tint = onBubble.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
        Receipt.Sent -> Icon(Icons.Rounded.Done, "Sent", tint = onBubble.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
        Receipt.Read -> Icon(Icons.Rounded.DoneAll, "Read", tint = Color(0xFF9FF3F0), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun QuoteBox(b: BubbleModel, mine: Boolean, onQuoteClick: (String) -> Unit) {
    val q = b.quote
    val bar = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val bg = if (mine) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
    val text = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().widthIn(min = 160.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable(enabled = q != null) { q?.let { onQuoteClick(it.id) } },
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(bar))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (q == null) {
                Text("Original message was deleted", style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = text.copy(alpha = 0.7f))
            } else {
                Text(b.quoteSender ?: "Someone", style = MaterialTheme.typography.labelMedium, color = bar, maxLines = 1)
                Text(q.preview().ifBlank { "Message" }, style = MaterialTheme.typography.bodySmall, color = text.copy(alpha = 0.8f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun ImageContent(b: BubbleModel, mediaUrl: suspend (String) -> String?) {
    val path = b.m.msg.attachmentPath
    val url by produceState<String?>(null, path) { value = path?.let { mediaUrl(it) } }
    val ctx = LocalContext.current
    Box(
        Modifier.width(260.dp).aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (path == null || b.m.pending) {
            Box(Modifier.matchParentSize().shimmer())
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
        } else if (url != null) {
            SubcomposeAsyncImage(
                // The link changes every hour; the file never does, so cache by path.
                model = remember(url) {
                    ImageRequest.Builder(ctx).data(url).memoryCacheKey(path).diskCacheKey(path).crossfade(true).build()
                },
                contentDescription = b.m.msg.body.ifBlank { "Photo" },
                contentScale = ContentScale.Crop,
                loading = { Box(Modifier.matchParentSize().shimmer()) },
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Box(Modifier.matchParentSize().shimmer())
        }
    }
}

@Composable
private fun FileContent(msg: ChatMessage, onBubble: Color, mine: Boolean) {
    val video = msg.kind == MessageKind.VIDEO
    Row(
        Modifier.widthIn(min = 220.dp).clip(RoundedCornerShape(16.dp))
            .background(if (mine) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).background(if (mine) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (video) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.InsertDriveFile, null,
                tint = if (mine) onBubble else MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                msg.attachmentName?.ifBlank { null } ?: if (video) "Video" else "Document",
                style = MaterialTheme.typography.titleSmall, color = onBubble, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                if (video) "Video" else msg.attachmentName?.substringAfterLast('.', "")?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() && it.length <= 5 },
                msg.durationMs?.let { formatDuration(it) },
                ChatFiles.sizeLabel(msg.attachmentSize).ifEmpty { null },
            ).joinToString(" · ")
            Text(meta.ifEmpty { "Tap to open" }, style = MaterialTheme.typography.labelSmall, color = onBubble.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun VoiceContent(b: BubbleModel, onBubble: Color, mine: Boolean, mediaUrl: suspend (String) -> String?) {
    val player = LocalVoicePlayer.current
    val path = b.m.msg.attachmentPath
    val scope = rememberCoroutineScope()
    val active = player != null && path != null && player.playingPath == path
    val playing = active && player!!.isPlaying(path!!)
    if (active) LaunchedEffect(path) { while (true) { withFrameNanos { }; player!!.tick() } }
    val progress = if (active) player!!.progress else 0f
    val accent = if (mine) onBubble else MaterialTheme.colorScheme.primary
    Row(Modifier.width(240.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = if (mine) 0.2f else 0.12f))
                .clickable(enabled = path != null && !b.m.pending && player != null, onClickLabel = if (playing) "Pause" else "Play voice message") {
                    scope.launch { val url = mediaUrl(path!!); if (url != null) player!!.toggle(path, url) else player!!.unavailable() }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (active && player!!.loading) CircularProgressIndicator(Modifier.size(20.dp), color = accent, strokeWidth = 2.dp)
            else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = accent)
        }
        Spacer(Modifier.width(8.dp))
        // A simple waveform: the same bars every time for the same note, filled as it plays.
        val seed = remember(path) { (path ?: b.m.msg.id).hashCode() }
        Box(
            Modifier.weight(1f).height(28.dp).drawBehind {
                val bars = 28
                val gap = size.width / bars
                for (i in 0 until bars) {
                    val h = (0.25f + 0.75f * (((seed shr (i % 16)) xor (i * 2654435761L).toInt()) and 0xFF) / 255f) * size.height
                    val filled = i.toFloat() / bars < progress
                    drawRoundRect(
                        (if (filled) accent else accent.copy(alpha = 0.35f)),
                        topLeft = Offset(i * gap, (size.height - h) / 2),
                        size = Size(gap * 0.55f, h),
                        cornerRadius = CornerRadius(gap),
                    )
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(formatDuration(b.m.msg.durationMs ?: 0), style = MaterialTheme.typography.labelSmall, color = onBubble.copy(alpha = 0.75f))
    }
}

@Composable
private fun ReactionChips(reactions: Map<String, String>, myId: String, mine: Boolean, onTap: (String) -> Unit) {
    val counts = reactions.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    Row(
        Modifier.padding(top = 2.dp, start = if (mine) 0.dp else 8.dp, end = if (mine) 8.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        counts.forEach { (emoji, n) ->
            val minePick = reactions[myId] == emoji
            Row(
                Modifier.clip(CircleShape)
                    .background(if (minePick) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), CircleShape)
                    .clickable(onClickLabel = if (minePick) "Remove reaction" else "React $emoji") { onTap(emoji) }
                    .heightIn(min = 28.dp).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(emoji, style = MaterialTheme.typography.bodyMedium)
                if (n > 1) { Spacer(Modifier.width(4.dp)); Text("$n", style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}
