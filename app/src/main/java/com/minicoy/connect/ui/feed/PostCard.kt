package com.minicoy.connect.ui.feed

import androidx.compose.foundation.layout.height
import com.minicoy.connect.ui.components.islandCard
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column as Col
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import com.minicoy.connect.ui.components.AlertDialog
import com.minicoy.connect.ui.components.DropdownMenu
import com.minicoy.connect.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.minicoy.connect.data.model.FeedPost
import com.minicoy.connect.ui.components.Avatar
import com.minicoy.connect.ui.components.timeAgo
import com.minicoy.connect.ui.theme.Coral
import com.minicoy.connect.ui.theme.OceanNavy

/** Card in the feed. Tapping the body opens the post; the heart likes it in place. */
@Composable
fun PostCard(
    post: FeedPost,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onLike: () -> Unit,
    onDelete: () -> Unit,
    onReport: (String) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    onBlock: (() -> Unit)? = null,
    onAuthor: ((String) -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    onLikers: (() -> Unit)? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var confirmBlock by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxWidth()
            .islandCard()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = !expanded, onClick = onOpen),
    ) {
        // The post's village, in that village's colours with its emblem.
        com.minicoy.connect.ui.theme.VillageThemes.of(post.village)?.let { vt ->
            com.minicoy.connect.ui.theme.VillageBackdrop(vt, Modifier.fillMaxWidth().height(40.dp), emblemSize = 44.dp, minis = false) {
                Row(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.minicoy.connect.ui.theme.VillageEmblem(vt, 22.dp, animate = false)
                    Spacer(Modifier.width(8.dp))
                    Text(vt.village, style = MaterialTheme.typography.labelLarge, color = vt.onGradient)
                }
            }
        }
        // Author row
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = onAuthor != null, onClickLabel = "Open profile") { onAuthor?.invoke(post.authorId) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(post.authorAvatar, post.authorName, 40.dp)
                Spacer(Modifier.width(12.dp))
                Col(Modifier.weight(1f)) {
                    Text(post.authorName.ifBlank { "Islander" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(post.authorUsername?.let { "@$it" }, post.village, timeAgo(post.createdAt)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "More options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (canDelete) DropdownMenuItem(text = { Text("Delete post") }, onClick = { menuOpen = false; confirmDelete = true })
                    DropdownMenuItem(text = { Text("Report post") }, onClick = { menuOpen = false; reporting = true })
                    if (onBlock != null) DropdownMenuItem(
                        text = { Text("Block ${post.authorName.substringBefore(' ').ifBlank { "this person" }}") },
                        onClick = { menuOpen = false; confirmBlock = true },
                    )
                }
            }
        }

        // Long posts can be dragged open right in the feed.
        if (expanded) Text(com.minicoy.connect.ui.components.tapText(post.body), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        else com.minicoy.connect.ui.components.DragOutText(
            post.body, MaterialTheme.typography.bodyLarge, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), lines = 6,
        )

        if (post.imageUrl != null) {
            AsyncImage(
                model = post.imageUrl,
                contentDescription = "Photo by ${post.authorName}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LikeButton(post.likedByMe, post.likeCount, onLike)
            Row(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(onClick = onOpen).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "Comments", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(post.commentCount.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { sharePost(context, post) }) {
                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.weight(1f))
            if (onSave != null) SaveButton(post.savedByMe, onSave)
        }
        if (onLikers != null && post.likeCount > 0) {
            Text(
                if (post.likeCount == 1L) "Liked by 1 person" else "Liked by ${post.likeCount} people",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = "See who liked this", onClick = onLikers).padding(4.dp),
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this post?") },
            text = { Text("It will be removed for everyone, with its likes and comments. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (confirmBlock && onBlock != null) AlertDialog(
        onDismissRequest = { confirmBlock = false },
        title = { Text("Block ${post.authorName.substringBefore(' ').ifBlank { "this person" }}?") },
        text = { Text("You won't see their posts, comments, news, listings or group messages, and they can't message you. They aren't told. You can unblock them from your Profile.") },
        confirmButton = { TextButton(onClick = { confirmBlock = false; onBlock() }) { Text("Block") } },
        dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("Cancel") } },
    )
    if (reporting) ReportDialog(onDismiss = { reporting = false }, onReport = { reporting = false; onReport(it) })
}

/** Coral heart that pops when liked, with a burst ring and sparks; the count rolls up or down. */
@Composable
fun LikeButton(liked: Boolean, count: Long, onClick: () -> Unit) {
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var lastLiked by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked && !lastLiked) {
            launch { burst.snapTo(0f); burst.animateTo(1f, tween(560, easing = com.minicoy.connect.ui.motion.Motion.EaseSmooth)) }
            scale.snapTo(0.6f)
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium))
        }
        lastLiked = liked
    }
    val coral = MaterialTheme.colorScheme.tertiary
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (liked) "Unlike" else "Like",
            tint = if (liked) coral else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
                .drawBehind {
                    val p = burst.value
                    if (p < 1f) {
                        val c = center
                        drawCircle(coral.copy(alpha = (1f - p) * 0.8f), radius = size.minDimension * (0.3f + 0.7f * p),
                            center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx() * (1f - p) + 0.5f))
                        repeat(7) { i ->
                            val ang = Math.toRadians(i * 360.0 / 7 - 90)
                            val r = size.minDimension * (0.5f + 0.55f * p)
                            drawCircle(coral.copy(alpha = 1f - p), radius = 2.dp.toPx() * (1f - p * 0.6f),
                                center = androidx.compose.ui.geometry.Offset(c.x + r * kotlin.math.cos(ang).toFloat(), c.y + r * kotlin.math.sin(ang).toFloat()))
                        }
                    }
                }
                .scale(scale.value),
        )
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically(tween(280)) { if (up) it else -it } + fadeIn(tween(280))) togetherWith
                    (slideOutVertically(tween(280)) { if (up) -it else it } + fadeOut(tween(200)))
            },
            label = "likes",
        ) { n ->
            Text(
                n.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = if (liked) coral else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val reportReasons = listOf("Spam or advertising", "Rude or abusive", "False information", "Private information shared", "Something else")

@Composable
fun ReportDialog(onDismiss: () -> Unit, onReport: (String) -> Unit, title: String = "Report this post") {
    var choice by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Col {
                Text(
                    "Moderators will review it. The author won't know who reported it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(8.dp))
                reportReasons.forEach { reason ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = choice == reason, role = Role.RadioButton, onClick = { choice = reason }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == reason, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { choice?.let(onReport) }, enabled = choice != null) { Text("Report") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Bookmark that springs when saved. Saved posts are private to me. */
@Composable
fun SaveButton(saved: Boolean, onClick: () -> Unit) {
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(saved) }
    LaunchedEffect(saved) {
        if (saved && !last) {
            scale.snapTo(0.7f)
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
        last = saved
    }
    IconButton(onClick = onClick) {
        Icon(
            if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            contentDescription = if (saved) "Remove from saved" else "Save post",
            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp).scale(scale.value),
        )
    }
}

/** Shares the post as text through Android's share sheet (WhatsApp, SMS, …). */
fun sharePost(context: android.content.Context, post: FeedPost) {
    val who = post.authorUsername?.let { "@$it" } ?: post.authorName.ifBlank { "an islander" }
    val text = buildString {
        append(post.body.trim().take(600))
        append("\n\n— $who")
        post.village?.let { append(", $it") }
        append(" on Minicoy Connect")
    }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_TEXT, text)
    context.startActivity(android.content.Intent.createChooser(send, "Share post"))
}
