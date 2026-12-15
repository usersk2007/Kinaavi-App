package com.music.kinaavi.ui.components

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.kinaavi.R
import com.music.kinaavi.data.model.TopPickMood
import com.music.kinaavi.data.settings.AppSettings
import com.music.kinaavi.ui.voice.PrismVoicePill
import com.music.kinaavi.voice.VoiceAiEngine
import com.music.kinaavi.voice.VoiceErrorAction
import com.music.kinaavi.voice.VoicePhase
import com.music.kinaavi.voice.VoiceUiState
import com.music.kinaavi.voice.VoiceWakeService

data class AiLanguageOption(
    val code: String,
    val label: String,
    val sub: String,
)

val AI_LANGUAGE_OPTIONS: List<AiLanguageOption> = listOf(
    AiLanguageOption("ta-en", "Tamil + English", "Tanglish"),
    AiLanguageOption("ta", "Tamil", "தமிழ்"),
    AiLanguageOption("hi", "Hindi", "हिन्दी"),
    AiLanguageOption("te", "Telugu", "తెలుగు"),
    AiLanguageOption("ml", "Malayalam", "മലയാളം"),
    AiLanguageOption("kn", "Kannada", "ಕನ್ನಡ"),
    AiLanguageOption("tcy", "Tulu", "ತುಳು"),
    AiLanguageOption("tod", "Toda", "Tamil script"),
    AiLanguageOption("pa", "Punjabi", "ਪੰਜਾਬੀ"),
    AiLanguageOption("bn", "Bengali", "বাংলা"),
    AiLanguageOption("mr", "Marathi", "मराठी"),
    AiLanguageOption("en", "English", "Global"),
    AiLanguageOption("es", "Spanish", "Español"),
    AiLanguageOption("fr", "French", "Français"),
    AiLanguageOption("de", "German", "Deutsch"),
    AiLanguageOption("ja", "Japanese", "日本語"),
    AiLanguageOption("ko", "Korean", "한국어"),
    AiLanguageOption("ar", "Arabic", "العربية"),
    AiLanguageOption("auto", "Auto Mix", "All Languages"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAiSetupDialog(
    isFirstTimeIntro: Boolean,
    onRequestMicPermission: () -> Unit,
    onSave: (
        userName: String,
        assistantName: String,
        languageCode: String,
        voicePresetId: String,
        voiceName: String,
        backgroundWake: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VoiceAiEngine.initialize(context)
        VoiceAiEngine.refreshVoices()
    }
    val initialUserName by AppSettings.aiUserName.collectAsStateWithLifecycle()
    val initialAssistantName by AppSettings.aiAssistantName.collectAsStateWithLifecycle()
    val initialLanguage by AppSettings.aiLanguage.collectAsStateWithLifecycle()
    val initialPreset by AppSettings.aiVoicePreset.collectAsStateWithLifecycle()
    val initialVoiceName by AppSettings.aiVoiceName.collectAsStateWithLifecycle()
    val initialWake by AppSettings.aiBackgroundWake.collectAsStateWithLifecycle()
    val availableVoices by VoiceAiEngine.availableVoices.collectAsStateWithLifecycle()

    var userName by remember(initialUserName) { mutableStateOf(initialUserName) }
    var assistantName by remember(initialAssistantName) {
        mutableStateOf(initialAssistantName.ifBlank { "Kinaavi" })
    }
    var languageCode by remember(initialLanguage) { mutableStateOf(initialLanguage) }
    var voicePresetId by remember(initialPreset) { mutableStateOf(initialPreset) }
    var voiceName by remember(initialVoiceName) { mutableStateOf(initialVoiceName) }
    var backgroundWake by remember(initialWake) { mutableStateOf(initialWake) }
    var showSystemVoices by remember { mutableStateOf(false) }

    val micGranted = VoiceAiEngine.hasMicPermission(context)
    val batteryUnrestricted = VoiceAiEngine.isBatteryOptimizationIgnored(context)
    val shape = RoundedCornerShape(28.dp)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(9.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isFirstTimeIntro) "Meet Built-in Voice AI" else "Voice AI Personalization",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Say \"Hey ${assistantName.ifBlank { "Kinaavi" }}\" to control music",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Set your name so your assistant greets you personally, choose a wake name, language, and voice style.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it },
                    label = { Text("Your name (for greeting)") },
                    placeholder = { Text("e.g. Shyam") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                )

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = assistantName,
                    onValueChange = { assistantName = it },
                    label = { Text("AI wake name (Hey <Name>)") },
                    placeholder = { Text("Kinaavi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Assistant Language",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AI_LANGUAGE_OPTIONS.forEach { lang ->
                        val selected = languageCode == lang.code
                        SelectableAiChip(
                            title = lang.label,
                            subtitle = lang.sub,
                            selected = selected,
                            onClick = { languageCode = lang.code },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Voice Style & Personality",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FilledTonalButton(
                        onClick = {
                            VoiceAiEngine.previewVoice(
                                context = context,
                                languageCode = languageCode,
                                voiceName = voiceName,
                                presetId = voicePresetId,
                                assistantName = assistantName.ifBlank { "Kinaavi" },
                                userName = userName,
                            )
                        },
                    ) {
                        Icon(Icons.Rounded.VolumeUp, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Voice", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceAiEngine.VOICE_PRESETS.forEach { preset ->
                        SelectableAiChip(
                            title = preset.label,
                            subtitle = null,
                            selected = voicePresetId == preset.id,
                            onClick = { voicePresetId = preset.id },
                        )
                    }
                }

                if (availableVoices.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { showSystemVoices = !showSystemVoices }) {
                        Icon(Icons.Rounded.RecordVoiceOver, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (showSystemVoices) {
                                "Hide curated voices (${availableVoices.size})"
                            } else {
                                "Curated system voices (${availableVoices.size})"
                            },
                        )
                    }
                    if (showSystemVoices) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SelectableAiChip(
                                title = "Auto for language",
                                subtitle = null,
                                selected = voiceName.isBlank(),
                                onClick = { voiceName = "" },
                            )
                            availableVoices.take(12).forEach { v ->
                                SelectableAiChip(
                                    title = v.displayLabel,
                                    subtitle = null,
                                    selected = voiceName == v.name,
                                    onClick = { voiceName = v.name },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Background & Lock-Screen Wake",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Listen for \"Hey ${assistantName.ifBlank { "Kinaavi" }}\" while screen is locked or app is in background.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = backgroundWake,
                                onCheckedChange = { checked ->
                                    backgroundWake = checked
                                    if (checked && !micGranted) {
                                        onRequestMicPermission()
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tip: Leaving this off keeps battery usage at 0% with no constant microphone indicator — tap the mic icon or headset button anytime to speak.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (backgroundWake && (!micGranted || !batteryUnrestricted)) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!micGranted) {
                                    OutlinedButton(onClick = onRequestMicPermission) {
                                        Icon(Icons.Rounded.Mic, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Allow Mic")
                                    }
                                }
                                if (!batteryUnrestricted) {
                                    OutlinedButton(
                                        onClick = {
                                            VoiceAiEngine.handleErrorAction(
                                                context,
                                                VoiceErrorAction.OPEN_BATTERY_SETTINGS,
                                            )
                                        },
                                    ) {
                                        Icon(Icons.Rounded.BatteryChargingFull, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Battery")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(if (isFirstTimeIntro) "Later" else "Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                userName.trim(),
                                assistantName.trim().ifBlank { "Kinaavi" },
                                languageCode,
                                voicePresetId,
                                voiceName,
                                backgroundWake,
                            )
                        },
                    ) {
                        Text(if (isFirstTimeIntro) "Save & Activate" else "Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableAiChip(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val chipShape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(chipShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
            )
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.1f),
                shape = chipShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun VoiceAiOverlayDialog(
    state: VoiceUiState,
    assistantName: String,
    onRetryMic: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
    val idlePulse by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val dynamicScale = when (state.phase) {
        VoicePhase.LISTENING -> (1.0f + (state.rmsDb / 18f)).coerceIn(0.95f, 1.42f)
        VoicePhase.GREETING_SPEAKING,
        VoicePhase.SPEAKING -> idlePulse
        else -> 1.0f
    }

    val shape = RoundedCornerShape(30.dp)
    val prismGradient = Brush.linearGradient(
        listOf(
            Color(0xFF15122B),
            Color(0xFF0E1D33),
            Color(0xFF12101B),
        ),
    )
    val spectrumTransition = rememberInfiniteTransition(label = "spectrum")
    val wavePhase by spectrumTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(1100), repeatMode = RepeatMode.Restart),
        label = "wave",
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF8B5CF6).copy(alpha = 0.55f), Color(0xFF38BDF8).copy(alpha = 0.55f)),
                    ),
                    shape = shape,
                ),
            shape = shape,
            color = Color(0xFF0E0D17),
            tonalElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(prismGradient)
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF7DD3FC),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${assistantName.ifBlank { "Kinaavi" }} Prism AI",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.78f))
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Responsive 9-bar Obsidian Prism aurora equalizer card
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF7C3AED).copy(alpha = 0.24f),
                                    Color(0xFF0EA5E9).copy(alpha = 0.22f),
                                    Color(0xFFEC4899).copy(alpha = 0.18f),
                                ),
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                        .clickable {
                            if (state.phase == VoicePhase.ERROR || state.phase == VoicePhase.SPEAKING) {
                                onRetryMic()
                            }
                        },
                ) {
                    when (state.phase) {
                        VoicePhase.PROCESSING -> CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = Color(0xFF7DD3FC),
                            strokeWidth = 3.dp,
                        )
                        VoicePhase.ERROR -> Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(34.dp),
                        )
                        else -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val energy = when (state.phase) {
                                    VoicePhase.LISTENING -> ((state.rmsDb + 2f) / 10f).coerceIn(0.28f, 1f)
                                    VoicePhase.GREETING_SPEAKING,
                                    VoicePhase.SPEAKING -> 0.78f * idlePulse
                                    else -> 0.22f
                                }
                                for (i in 0 until 9) {
                                    val barOsc = kotlin.math.abs(kotlin.math.sin(wavePhase + i * 0.72f))
                                    val barH = (14f + 46f * energy * barOsc).coerceIn(10f, 64f).dp
                                    Box(
                                        Modifier
                                            .width(6.dp)
                                            .height(barH)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFF38BDF8), Color(0xFFA855F7)),
                                                ),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                val statusTitle = when (state.phase) {
                    VoicePhase.GREETING_SPEAKING -> "Saying hello..."
                    VoicePhase.LISTENING -> "Listening..."
                    VoicePhase.PROCESSING -> "Running command..."
                    VoicePhase.SPEAKING -> "Responding..."
                    VoicePhase.ERROR -> state.errorTitle ?: "Voice assistant error"
                    VoicePhase.IDLE -> "Tap mic to speak"
                }
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (state.phase == VoicePhase.ERROR) Color(0xFFF87171) else Color.White,
                    textAlign = TextAlign.Center,
                )

                val bodyText = when {
                    state.phase == VoicePhase.ERROR && !state.errorDetail.isNullOrBlank() -> state.errorDetail
                    state.partialTranscript.isNotBlank() -> "\"${state.partialTranscript}\""
                    state.assistantMessage.isNotBlank() -> state.assistantMessage
                    else -> "Try: \"Play Leo songs in Tamil\", \"Ocean Abyss background\", \"Pause\", or \"Next song\""
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.74f),
                    textAlign = TextAlign.Center,
                )

                if (state.assistantMessage.isNotBlank() && state.phase == VoicePhase.SPEAKING) {
                    Spacer(Modifier.height(6.dp))
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.errorAction != null) {
                        val fixLabel = when (state.errorAction) {
                            VoiceErrorAction.GRANT_MIC_PERMISSION -> "Allow Mic"
                            VoiceErrorAction.INSTALL_TTS_DATA -> "Install Voice Pack"
                            VoiceErrorAction.OPEN_BATTERY_SETTINGS -> "Battery Settings"
                            VoiceErrorAction.OPEN_APP_SETTINGS -> "App Settings"
                        }
                        Button(
                            onClick = {
                                if (state.errorAction == VoiceErrorAction.GRANT_MIC_PERMISSION) {
                                    onRequestMicPermission()
                                } else {
                                    VoiceAiEngine.handleErrorAction(context, state.errorAction)
                                }
                            },
                        ) {
                            Text(fixLabel)
                        }
                    }

                    FilledTonalButton(onClick = onRetryMic) {
                        Icon(Icons.Rounded.Mic, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.phase == VoicePhase.LISTENING) "Restart" else "Speak Again")
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceAiFeatureDialogsHost(
    pendingMoodPrompt: Pair<TopPickMood, String>?,
    selectedMoodLanguage: String,
    onSelectMoodLanguage: (TopPickMood, String, String) -> Unit,
    onDismissMoodPrompt: () -> Unit,
    showSetupDialog: Boolean,
    onCloseSetupDialog: () -> Unit,
    voiceUiState: VoiceUiState,
    aiAssistantName: String,
    onRequestMicPermission: () -> Unit,
) {
    val context = LocalContext.current
    val onboardingComplete by AppSettings.onboardingComplete.collectAsStateWithLifecycle()
    val aiEnabled by AppSettings.aiEnabled.collectAsStateWithLifecycle()
    val aiIntroduced by AppSettings.aiIntroduced.collectAsStateWithLifecycle()
    var showFullVoiceSetup by remember { mutableStateOf(false) }

    pendingMoodPrompt?.let { (mood, moodTitle) ->
        BackHandler { onDismissMoodPrompt() }
        MoodLanguageDialog(
            moodTitle = moodTitle,
            dialogTitle = stringResource(R.string.mood_choose_language_title),
            dialogSubtitle = stringResource(R.string.mood_choose_language_subtitle),
            cancelLabel = stringResource(R.string.cancel),
            selectedLanguageCode = selectedMoodLanguage.ifBlank { null },
            onSelectLanguage = { option -> onSelectMoodLanguage(mood, moodTitle, option.code) },
            onDismiss = onDismissMoodPrompt,
        )
    }

    if (onboardingComplete && aiEnabled && (!aiIntroduced || showSetupDialog)) {
        val firstTimeIntro = !aiIntroduced
        BackHandler {
            AppSettings.setAiIntroduced(true)
            onCloseSetupDialog()
        }
        if (firstTimeIntro && !showFullVoiceSetup) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                PrismVoicePill(
                    onClick = { showFullVoiceSetup = true },
                    onDismiss = {
                        AppSettings.setAiIntroduced(true)
                        onCloseSetupDialog()
                    },
                )
            }
        } else {
        VoiceAiSetupDialog(
            isFirstTimeIntro = firstTimeIntro,
            onRequestMicPermission = onRequestMicPermission,
            onSave = { userName, assistantName, langCode, presetId, voiceName, backgroundWake ->
                AppSettings.setAiUserName(userName)
                AppSettings.setAiAssistantName(assistantName)
                AppSettings.setAiLanguage(langCode)
                AppSettings.setAiVoicePreset(presetId)
                AppSettings.setAiVoiceName(voiceName)
                AppSettings.setAiBackgroundWake(backgroundWake)
                AppSettings.setAiIntroduced(true)
                onCloseSetupDialog()
                if (backgroundWake && !VoiceAiEngine.hasMicPermission(context)) {
                    onRequestMicPermission()
                } else {
                    VoiceWakeService.sync(context)
                }
            },
            onDismiss = {
                AppSettings.setAiIntroduced(true)
                onCloseSetupDialog()
            },
        )
        }
    }

    if (voiceUiState.sheetVisible) {
        BackHandler { VoiceAiEngine.dismissSheet() }
        VoiceAiOverlayDialog(
            state = voiceUiState,
            assistantName = aiAssistantName,
            onRetryMic = {
                VoiceAiEngine.startInteractiveSession(context, greetFirst = false)
            },
            onRequestMicPermission = onRequestMicPermission,
            onDismiss = { VoiceAiEngine.dismissSheet() },
        )
    }
}
