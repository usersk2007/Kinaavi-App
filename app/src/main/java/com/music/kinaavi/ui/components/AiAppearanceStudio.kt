package com.music.kinaavi.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class AiThemeTokens(
    val accentHex: Long,
    val dimPercent: Int,
    val label: String,
)

fun parseAiThemePrompt(prompt: String): AiThemeTokens {
    val p = prompt.lowercase()
    return when {
        "neon" in p || "blue" in p || "cyber" in p -> AiThemeTokens(0xFF00D4FFL, 55, "Neon Blue")
        "frosted" in p || "apple" in p || "glass" in p -> AiThemeTokens(0xFFFA2D48L, 35, "Frosted Glass")
        "emerald" in p || "green" in p || "forest" in p -> AiThemeTokens(0xFF1DB954L, 50, "Emerald Dark")
        "gold" in p || "amber" in p || "warm" in p -> AiThemeTokens(0xFFFFB300L, 45, "Warm Gold")
        "purple" in p || "violet" in p -> AiThemeTokens(0xFF9D4EDDL, 55, "Deep Violet")
        else -> AiThemeTokens(0xFFFA2D48L, 48, "Custom Dark")
    }
}

@Composable
fun AiAppearanceStudioDialog(
    onDismiss: () -> Unit,
    onApply: (AiThemeTokens) -> Unit,
) {
    var prompt by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI Appearance Studio", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Describe your desired theme, colors, or glass feel:")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("e.g. Dark neon blue with minimal cards") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(parseAiThemePrompt(prompt)) },
                enabled = prompt.isNotBlank(),
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
