package com.minicoy.connect.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.minicoy.connect.data.BusinessName
import com.minicoy.connect.data.TapTarget
import com.minicoy.connect.data.TapTargets

/** What tappable texts need: the businesses that can be mentioned, and how to open something. */
class TapText(val shops: List<BusinessName>, val open: (TapTarget) -> Unit)

val LocalTapText = staticCompositionLocalOf { TapText(emptyList()) {} }

/** [text] with its web links, business mentions and @usernames ready to tap. */
@Composable
fun tapText(text: String, link: Color = MaterialTheme.colorScheme.primary): AnnotatedString {
    val tap = LocalTapText.current
    return remember(text, tap, link) {
        val spots = TapTargets.find(text, tap.shops)
        if (spots.isEmpty()) AnnotatedString(text) else buildAnnotatedString {
            append(text)
            spots.forEach { s ->
                val web = s.target is TapTarget.Web
                addLink(
                    LinkAnnotation.Clickable(
                        if (web) "link" else "mention",
                        TextLinkStyles(SpanStyle(color = link, fontWeight = if (web) null else FontWeight.SemiBold, textDecoration = if (web) TextDecoration.Underline else null)),
                    ) { tap.open(s.target) },
                    s.start, s.end,
                )
            }
        }
    }
}

/**
 * A text box's value with its cursor, over state kept as a plain String. The String only replaces
 * what's on screen when it was changed from elsewhere (cleared after sending, a draft restored).
 */
class CursorText internal constructor(initial: String) {
    var value by mutableStateOf(TextFieldValue(initial, TextRange(initial.length))); internal set
    internal var seen = initial
    internal val sent = ArrayDeque<String>()
}

@Composable
fun rememberCursorText(text: String): CursorText {
    val c = remember { CursorText(text) }
    if (text != c.seen) {
        c.seen = text
        val echo = c.sent.indexOf(text)
        if (echo >= 0) repeat(echo + 1) { c.sent.removeFirst() }
        else { c.sent.clear(); if (text != c.value.text) c.value = TextFieldValue(text, TextRange(text.length)) }
    }
    return c
}

fun CursorText.type(new: TextFieldValue, max: Int, onText: (String) -> Unit) {
    if (new.text.length > max) return
    if (new.text != value.text) { sent.addLast(new.text); onText(new.text) }
    value = new
}

/** Businesses to pick from while an "@" is being typed. Shows nothing otherwise. */
@Composable
fun MentionStrip(value: TextFieldValue, modifier: Modifier = Modifier, onPick: (TextFieldValue) -> Unit) {
    val shops = LocalTapText.current.shops
    val typed = if (value.selection.collapsed) TapTargets.typing(value.text, value.selection.end) else null
    val found = remember(typed, shops) { if (typed == null) emptyList() else TapTargets.suggest(typed, shops) }
    if (found.isEmpty()) return
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(found, key = { it.id }) { b ->
            SuggestionChip(
                onClick = {
                    val cursor = value.selection.end; val at = value.text.lastIndexOf('@', cursor - 1)
                    val put = "@${b.name} "
                    onPick(TextFieldValue(value.text.substring(0, at) + put + value.text.substring(cursor).trimStart(' '), TextRange(at + put.length)))
                },
                label = { Text(listOfNotNull(b.name, b.village).joinToString(" · "), maxLines = 1) },
                icon = { Icon(Icons.Rounded.Storefront, null) },
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

/** Starts a mention at the cursor: types the "@" so the businesses show. */
fun startMention(v: TextFieldValue): TextFieldValue {
    val i = v.selection.start; val put = if (i == 0 || v.text[i - 1].isWhitespace()) "@" else " @"
    return TextFieldValue(v.text.substring(0, i) + put + v.text.substring(v.selection.end), TextRange(i + put.length))
}

@Composable
fun MentionButton(enabled: Boolean = true, onClick: () -> Unit) {
    if (LocalTapText.current.shops.isEmpty()) return
    TextButton(onClick = onClick, enabled = enabled) { Text("@ Mention a business") }
}

/** The app's larger text box, with business mentions. */
@Composable
fun MentionTextField(text: String, onText: (String) -> Unit, label: String, minLines: Int, maxLength: Int, supportingText: String? = null) {
    val c = rememberCursorText(text)
    Column {
        OutlinedTextField(
            c.value, { c.type(it, maxLength, onText) }, label = { Text(label) }, minLines = minLines, shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(), supportingText = supportingText?.let { { Text(it) } },
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedBorderColor = MaterialTheme.colorScheme.outline),
        )
        MentionStrip(c.value) { c.type(it, maxLength, onText) }
        MentionButton { c.type(startMention(c.value), maxLength, onText) }
    }
}
