package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.kinaavi.data.settings.AppBackgroundStyle
import com.music.kinaavi.data.settings.AppFont
import com.music.kinaavi.data.settings.AppSettings
import com.music.kinaavi.data.settings.ThemeMode
import kotlin.math.roundToInt

private data class AccentPreset(val label: String, val seedHex: Long?)

private val AccentPresets = listOf(
    AccentPreset("Default brass", null),
    AccentPreset("Clay", 0xFFB0764FL),
    AccentPreset("Sage", 0xFF7D8C6FL),
    AccentPreset("Slate", 0xFF7A8B99L),
    AccentPreset("Crimson", 0xFF9E3B34L),
    AccentPreset("Teal", 0xFF4E7A72L),
)

@Composable
fun HomeAppearanceDialog(onDismiss: () -> Unit) {
    val accentHex by AppSettings.aiAccentSeedHex.collectAsStateWithLifecycle()
    val themeMode by AppSettings.themeMode.collectAsStateWithLifecycle()
    val backgroundDim by AppSettings.backgroundDimPercent.collectAsStateWithLifecycle()
    val font by AppSettings.appFont.collectAsStateWithLifecycle()
    val textScale by AppSettings.textScale.collectAsStateWithLifecycle()
    val background by AppSettings.appBackgroundStyle.collectAsStateWithLifecycle()

    // Custom accent: RGB sliders seeded from the current accent (brass default).
    val seedColor = Color(accentHex ?: 0xFFC9A227L)
    var customR by remember { mutableFloatStateOf(seedColor.red * 255f) }
    var customG by remember { mutableFloatStateOf(seedColor.green * 255f) }
    var customB by remember { mutableFloatStateOf(seedColor.blue * 255f) }
    val customColor = Color(
        red = (customR.roundToInt() / 255f).coerceIn(0f, 1f),
        green = (customG.roundToInt() / 255f).coerceIn(0f, 1f),
        blue = (customB.roundToInt() / 255f).coerceIn(0f, 1f),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Home appearance", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Accent color", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccentPresets.forEach { preset ->
                        val selected = accentHex == preset.seedHex ||
                            (preset.seedHex == null && accentHex == null)
                        val swatch = preset.seedHex?.let { Color(it) } ?: Color(0xFFC9A227)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        AppSettings.setAiAccentSeedHex(preset.seedHex)
                                        val c = Color(preset.seedHex ?: 0xFFC9A227L)
                                        customR = c.red * 255f
                                        customG = c.green * 255f
                                        customB = c.blue * 255f
                                    },
                            )
                            Text(preset.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Custom color", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(customColor)
                            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape),
                    )
                    Spacer(Modifier.padding(horizontal = 6.dp))
                    Text(
                        "#%02X%02X%02X".format(customR.roundToInt(), customG.roundToInt(), customB.roundToInt()),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        val argb = (0xFFL shl 24) or
                            ((customR.roundToInt().toLong() and 0xFF) shl 16) or
                            ((customG.roundToInt().toLong() and 0xFF) shl 8) or
                            (customB.roundToInt().toLong() and 0xFF)
                        AppSettings.setAiAccentSeedHex(argb)
                    }) { Text("Apply color") }
                }
                Text("Red · ${customR.roundToInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = customR, onValueChange = { customR = it }, valueRange = 0f..255f)
                Text("Green · ${customG.roundToInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = customG, onValueChange = { customG = it }, valueRange = 0f..255f)
                Text("Blue · ${customB.roundToInt()}", style = MaterialTheme.typography.labelSmall)
                Slider(value = customB, onValueChange = { customB = it }, valueRange = 0f..255f)
                Spacer(Modifier.height(8.dp))
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                ThemeMode.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AppSettings.setThemeMode(option) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = themeMode == option, onClick = { AppSettings.setThemeMode(option) })
                        Text(option.label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Font", style = MaterialTheme.typography.labelLarge)
                AppFont.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AppSettings.setAppFont(option) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = font == option, onClick = { AppSettings.setAppFont(option) })
                        Text(
                            option.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Text size · ${(textScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = textScale,
                    onValueChange = { AppSettings.setTextScale(it) },
                    valueRange = 0.85f..1.3f,
                )
                Spacer(Modifier.height(8.dp))
                Text("Background", style = MaterialTheme.typography.labelLarge)
                AppBackgroundStyle.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AppSettings.setAppBackgroundStyle(option) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = background == option,
                            onClick = { AppSettings.setAppBackgroundStyle(option) },
                        )
                        Text(option.label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Background brightness · dim $backgroundDim%",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = backgroundDim.toFloat(),
                    onValueChange = { AppSettings.setBackgroundDimPercent(it.roundToInt()) },
                    valueRange = 0f..85f,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
