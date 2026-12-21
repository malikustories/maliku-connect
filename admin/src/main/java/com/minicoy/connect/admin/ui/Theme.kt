package com.minicoy.connect.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// Same palette as the main app (island cream / Night Lagoon), with coral marking "admin".
private val Lagoon = Color(0xFF0B7F8A)
private val LagoonGlow = Color(0xFF4FC3C9)
private val Coral = Color(0xFFC6432F)
private val CoralNight = Color(0xFFFF8A7A)

private val Light = lightColorScheme(
    primary = Lagoon, onPrimary = Color.White, primaryContainer = Color(0xFFE3F3F4), onPrimaryContainer = Color(0xFF0B2A3C),
    secondary = Coral, onSecondary = Color.White, secondaryContainer = Color(0xFFCDE9EB), onSecondaryContainer = Color(0xFF0B2A3C),
    background = Color(0xFFFAF7F1), onBackground = Color(0xFF0B2A3C),
    surface = Color.White, onSurface = Color(0xFF0B2A3C), surfaceVariant = Color(0xFFF0EADF), onSurfaceVariant = Color(0xA30B2A3C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFF6F1E8),
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color.White,
    error = Coral, errorContainer = Color(0xFFFBE3DF), onErrorContainer = Color(0xFF5A1A10),
)
private val Dark = darkColorScheme(
    primary = LagoonGlow, onPrimary = Color(0xFF00363A), primaryContainer = Color(0xFF0F3A40), onPrimaryContainer = Color(0xFFE6EEF0),
    secondary = CoralNight, onSecondary = Color(0xFF4A0F06), secondaryContainer = Color(0xFF0F3A40), onSecondaryContainer = Color(0xFFE6EEF0),
    background = Color(0xFF0A1620), onBackground = Color(0xFFE6EEF0),
    surface = Color(0xFF12222E), onSurface = Color(0xFFE6EEF0), surfaceVariant = Color(0xFF1A2D3B), onSurfaceVariant = Color(0xB3E6EEF0),
    surfaceContainerLowest = Color(0xFF0A1620), surfaceContainerLow = Color(0xFF12222E), surfaceContainer = Color(0xFF12222E),
    surfaceContainerHigh = Color(0xFF12222E), surfaceContainerHighest = Color(0xFF12222E),
    error = CoralNight, errorContainer = Color(0xFF5A2219), onErrorContainer = Color(0xFFFFDAD3),
)

@Composable
fun AdminTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** A big number with a label, for the dashboard grid. */
@Composable
fun StatCard(label: String, value: Int, modifier: Modifier = Modifier, hint: String? = null, alert: Boolean = false, icon: ImageVector? = null) {
    Card(
        modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (alert) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (icon != null) Box(Modifier.size(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("%,d".format(value), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(top = 8.dp, bottom = 4.dp))
}

@Composable
fun Chip(text: String, color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        TextButton(onClick = onRetry) { Text("Try again") }
    }
}

/** Turns server errors into a short, readable line. */
fun Throwable.friendly(): String {
    // Server errors carry the database's own sentence (e.g. "The app owner cannot be suspended") in .error;
    // the plain message starts with "Code: 42702", which means nothing to a person.
    val rest = this as? io.github.jan.supabase.exceptions.RestException
    val m = rest?.error?.takeIf { it.isNotBlank() } ?: message.orEmpty()
    return when {
        this is com.minicoy.connect.admin.data.NotOwnerException -> m
        m.contains("Invalid login credentials", true) -> "Wrong email or password."
        m.contains("Owner only") -> "This account isn't the owner account."
        m.contains("Unable to resolve host", true) || m.contains("timeout", true) || m.contains("Failed to connect", true) ->
            "No internet connection. Check your connection and try again."
        else -> Regex("""(?:ERROR:\s*)?([A-Z][^\n]{3,160})""").find(m.substringAfter("message\":\"", m))?.groupValues?.get(1)
            ?.substringBefore("\"")?.trim() ?: "Something went wrong. Please try again."
    }
}
