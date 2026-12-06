package com.music.kinaavi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupWizardDialog(
    onDismiss: () -> Unit,
    onComplete: (themeStyle: String, language: String, addonUrl: String) -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var selectedTheme by remember { mutableStateOf("Liquid Glass") }
    var selectedLanguage by remember { mutableStateOf("Tamil") }
    var addonUrl by remember { mutableStateOf("") }

    val themes = listOf("Liquid Glass", "Pure Dark", "Neon Blue", "Frosted Light")
    val languages = listOf("Tamil", "English", "Hindi", "Telugu", "Malayalam", "Spanish", "Arabic")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (step) {
                    0 -> "1/3 · UI Theme"
                    1 -> "2/3 · Default Language"
                    else -> "3/3 · Add-on Source"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                when (step) {
                    0 -> {
                        Text("Choose your preferred layout & glass style:")
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            themes.forEach { t ->
                                FilterChip(
                                    selected = selectedTheme == t,
                                    onClick = { selectedTheme = t },
                                    label = { Text(t) },
                                )
                            }
                        }
                    }
                    1 -> {
                        Text("Default language for Radio, Podcast & TV:")
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            languages.forEach { lang ->
                                FilterChip(
                                    selected = selectedLanguage == lang,
                                    onClick = { selectedLanguage = lang },
                                    label = { Text(lang) },
                                )
                            }
                        }
                    }
                    else -> {
                        Text("Optional M3U, RSS, or JSON add-on URL:")
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = addonUrl,
                            onValueChange = { addonUrl = it },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step > 0) {
                    TextButton(onClick = { step-- }) { Text("Back") }
                }
                TextButton(
                    onClick = {
                        if (step < 2) step++ else onComplete(selectedTheme, selectedLanguage, addonUrl.trim())
                    },
                ) {
                    Text(if (step < 2) "Next" else "Finish")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Skip") }
        },
    )
}
