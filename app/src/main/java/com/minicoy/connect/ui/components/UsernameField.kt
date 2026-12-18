package com.minicoy.connect.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.minicoy.connect.ui.theme.adaptive

/** "@handle" input with live availability: spinner while checking, green tick, or the reason it can't be used. */
@Composable
fun UsernameField(
    value: String,
    onValueChange: (String) -> Unit,
    problem: String?,
    checking: Boolean,
    ok: Boolean,
    modifier: Modifier = Modifier,
    hint: String = "Your unique @handle. Lowercase letters, numbers, dots and underscores.",
) {
    val green = androidx.compose.ui.graphics.Color(0xFF2E8B57).adaptive()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("Username") },
        prefix = { Text("@", color = MaterialTheme.colorScheme.onSurfaceVariant) },
        singleLine = true,
        isError = problem != null,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Next,
        ),
        trailingIcon = {
            when {
                checking -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                problem != null -> Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                ok -> Icon(Icons.Rounded.CheckCircle, "Available", tint = green)
            }
        },
        supportingText = {
            Text(
                when {
                    problem != null -> problem
                    ok -> "@$value is available"
                    checking -> "Checking…"
                    else -> hint
                },
                color = if (ok && problem == null) green else if (problem != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        ),
    )
}
