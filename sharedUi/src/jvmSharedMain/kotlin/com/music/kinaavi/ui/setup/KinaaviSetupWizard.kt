package com.music.kinaavi.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.kinaavi.data.plugins.PluginLiveValidator
import com.music.kinaavi.data.plugins.PluginVerificationResult
import com.music.kinaavi.data.plugins.PluginFailureKind
import com.music.kinaavi.data.servers.PersonalMusicServerBuilder
import com.music.kinaavi.data.servers.PersonalServerConfig
import com.music.kinaavi.data.servers.PersonalServerKind
import com.music.kinaavi.data.servers.ServerTestResult
import com.music.kinaavi.sharedui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Immutable
data class KinaaviSetupConfig(
    val themeMode: String = "dark",
    val languageTag: String = "",
    val accentSeed: Long? = null,
    val wallpaperIndex: Int = 0,
    val fontPreset: String = "Kinaavi Sans",
    val glassIntensity: Float = 1f,
    val dockLayout: String = "standard",
    val cardDensity: String = "comfortable",
    val deckStyle: String = "stack",
    val forcedAtmos: Boolean = true,
    val usbDacExclusive: Boolean = false,
    val downloadQuality: String = "lossless",
    val pluginUrl: String? = null,
    val personalServerJson: String? = null,
)

enum class SetupStep {
    WELCOME,
    APPEARANCE,
    AUDIO,
    PLUGIN,
    SERVER,
    PERMISSIONS,
}

private val accentSeeds = listOf(0xFF7B61FFL, 0xFF38BDF8L, 0xFFFF7A45L, 0xFF3ECF8EL, 0xFFFF5C8AL, 0xFFFFC93CL)
private val wallpaperAccents = listOf(
    Color(0xFF7B61FF), Color(0xFF38BDF8), Color(0xFFFF7A45), Color(0xFF3ECF8E),
    Color(0xFFFF5C8A), Color(0xFFFFC93C), Color(0xFF4DA3FF), Color(0xFF9B7BFF),
)
private val fontPresets = listOf(
    "Kinaavi Sans", "Noto Sans Tamil", "Noto Sans Malayalam", "Noto Sans Kannada",
    "Noto Sans Devanagari", "Serif Display", "Rounded", "Mono", "Classic", "Condensed",
)

@Composable
fun KinaaviSetupWizard(
    backupDateLabel: String?,
    onFinish: (KinaaviSetupConfig) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenBatterySettings: () -> Unit = {},
    pluginVerifier: suspend (String) -> PluginVerificationResult = { PluginLiveValidator().verify(it) },
    serverTester: suspend (PersonalServerConfig) -> ServerTestResult = { PersonalMusicServerBuilder.testConnection(it) },
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var stepIndex by remember { mutableIntStateOf(0) }
    val steps = SetupStep.entries
    val step = steps[stepIndex]

    var themeMode by remember { mutableStateOf("dark") }
    var accentSeed by remember { mutableStateOf<Long?>(null) }
    var wallpaperIndex by remember { mutableIntStateOf(0) }
    var fontPreset by remember { mutableStateOf(fontPresets.first()) }
    var glassIntensity by remember { mutableStateOf(1f) }
    var dockLayout by remember { mutableStateOf("standard") }
    var cardDensity by remember { mutableStateOf("comfortable") }
    var deckStyle by remember { mutableStateOf("stack") }
    var usbDac by remember { mutableStateOf(false) }
    var downloadQuality by remember { mutableStateOf("lossless") }

    var pluginUrl by remember { mutableStateOf("") }
    var pluginResult by remember { mutableStateOf<PluginVerificationResult?>(null) }
    var pluginVerifying by remember { mutableStateOf(false) }

    var serverKind by remember { mutableStateOf(PersonalServerKind.NAVIDROME) }
    var serverUrl by remember { mutableStateOf("") }
    var serverUser by remember { mutableStateOf("") }
    var serverTest by remember { mutableStateOf<ServerTestResult?>(null) }
    var serverTesting by remember { mutableStateOf(false) }

    val pluginGateOpen = pluginUrl.isBlank() || pluginResult?.canSave == true

    fun serverConfig() = PersonalServerConfig(kind = serverKind, baseUrl = serverUrl, username = serverUser)

    fun finish() {
        onFinish(
            KinaaviSetupConfig(
                themeMode = themeMode,
                accentSeed = accentSeed,
                wallpaperIndex = wallpaperIndex,
                fontPreset = fontPreset,
                glassIntensity = glassIntensity,
                dockLayout = dockLayout,
                cardDensity = cardDensity,
                deckStyle = deckStyle,
                forcedAtmos = true,
                usbDacExclusive = usbDac,
                downloadQuality = downloadQuality,
                pluginUrl = pluginUrl.takeIf { it.isNotBlank() && pluginResult?.canSave == true },
                personalServerJson = serverUrl.takeIf { it.isNotBlank() }?.let {
                    PersonalMusicServerBuilder.kinaaviServerJson(serverConfig())
                },
            ),
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(20.dp),
        ) {
            Text(
                text = stringResource(Res.string.setup_wizard_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEachIndexed { index, _ ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (index <= stepIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                            ),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (step) {
                    SetupStep.WELCOME -> {
                        Text(
                            text = stringResource(Res.string.setup_welcome_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(Res.string.setup_welcome_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (backupDateLabel != null) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(14.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.setup_backup_found, backupDateLabel),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    SetupStep.APPEARANCE -> {
                        Text(
                            text = stringResource(Res.string.setup_appearance_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        ChipRow(
                            options = listOf(
                                "dark" to stringResource(Res.string.setup_theme_dark),
                                "light" to stringResource(Res.string.setup_theme_light),
                                "oled" to stringResource(Res.string.setup_theme_oled),
                            ),
                            selected = themeMode,
                            onSelect = { themeMode = it },
                        )
                        Text(stringResource(Res.string.setup_accent), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            accentSeeds.forEach { seed ->
                                val selected = accentSeed == seed
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(seed.toInt()))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .clickable { accentSeed = seed },
                                )
                            }
                        }
                        Text(stringResource(Res.string.setup_wallpaper), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            wallpaperAccents.forEachIndexed { index, color ->
                                Box(
                                    Modifier
                                        .size(width = 44.dp, height = 30.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.35f), Color.Black)))
                                        .border(
                                            width = if (wallpaperIndex == index) 3.dp else 1.dp,
                                            color = if (wallpaperIndex == index) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable { wallpaperIndex = index },
                                )
                            }
                        }
                        Text(stringResource(Res.string.setup_font), style = MaterialTheme.typography.titleSmall)
                        ChipRow(fontPresets.map { it to it }, fontPreset) { fontPreset = it }
                        Text(stringResource(Res.string.setup_glass_intensity), style = MaterialTheme.typography.titleSmall)
                        Slider(value = glassIntensity, onValueChange = { glassIntensity = it }, valueRange = 0.25f..2.5f)
                        Text(stringResource(Res.string.setup_dock_layout), style = MaterialTheme.typography.titleSmall)
                        ChipRow(
                            listOf(
                                "standard" to stringResource(Res.string.setup_dock_standard),
                                "compact" to stringResource(Res.string.setup_dock_compact),
                                "minimal" to stringResource(Res.string.setup_dock_minimal),
                            ),
                            dockLayout,
                        ) { dockLayout = it }
                        Text(stringResource(Res.string.setup_card_density), style = MaterialTheme.typography.titleSmall)
                        ChipRow(
                            listOf(
                                "comfortable" to stringResource(Res.string.setup_density_comfortable),
                                "compact" to stringResource(Res.string.setup_density_compact),
                            ),
                            cardDensity,
                        ) { cardDensity = it }
                        Text(stringResource(Res.string.setup_deck_style), style = MaterialTheme.typography.titleSmall)
                        ChipRow(
                            listOf(
                                "stack" to stringResource(Res.string.setup_deck_stack),
                                "classic" to stringResource(Res.string.setup_deck_classic),
                                "immersive" to stringResource(Res.string.setup_deck_immersive),
                            ),
                            deckStyle,
                        ) { deckStyle = it }
                    }
                    SetupStep.AUDIO -> {
                        Text(
                            text = stringResource(Res.string.setup_audio_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(Res.string.setup_forced_atmos),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = true, onCheckedChange = null)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(Res.string.setup_usb_dac),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = usbDac, onCheckedChange = { usbDac = it })
                        }
                        Text(stringResource(Res.string.setup_download_quality), style = MaterialTheme.typography.titleSmall)
                        ChipRow(
                            listOf(
                                "lossless" to stringResource(Res.string.setup_quality_lossless),
                                "high" to stringResource(Res.string.setup_quality_high),
                                "data_saver" to stringResource(Res.string.setup_quality_data_saver),
                            ),
                            downloadQuality,
                        ) { downloadQuality = it }
                    }
                    SetupStep.PLUGIN -> {
                        Text(
                            text = stringResource(Res.string.setup_plugin_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = pluginUrl,
                            onValueChange = {
                                pluginUrl = it
                                pluginResult = null
                            },
                            label = { Text(stringResource(Res.string.setup_plugin_url_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                pluginVerifying = true
                                scope.launch {
                                    pluginResult = runCatching { pluginVerifier(pluginUrl) }
                                        .getOrElse { PluginVerificationResult.Failed(PluginFailureKind.STREAM_UNREACHABLE, it.message ?: "") }
                                    pluginVerifying = false
                                }
                            },
                            enabled = pluginUrl.isNotBlank() && !pluginVerifying,
                        ) {
                            Text(stringResource(Res.string.setup_verify_plugin))
                        }
                        val result = pluginResult
                        if (result != null) {
                            Text(
                                text = if (result.canSave) stringResource(Res.string.setup_plugin_ok) else stringResource(Res.string.setup_plugin_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (result.canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    SetupStep.SERVER -> {
                        Text(
                            text = stringResource(Res.string.setup_server_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(Res.string.setup_server_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ChipRow(
                            PersonalServerKind.entries.map { it.name to it.name },
                            serverKind.name,
                        ) { serverKind = PersonalServerKind.valueOf(it) }
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = {
                                serverUrl = it
                                serverTest = null
                            },
                            label = { Text(stringResource(Res.string.setup_server_url_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = serverUser,
                            onValueChange = { serverUser = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val snippet = remember(serverKind, serverUrl, serverUser) {
                            PersonalMusicServerBuilder.setupSnippet(serverConfig())
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = snippet,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = {
                                clipboard.setText(AnnotatedString(snippet))
                            }) {
                                Text(stringResource(Res.string.setup_copy_snippet))
                            }
                            TextButton(
                                onClick = {
                                    serverTesting = true
                                    scope.launch {
                                        serverTest = runCatching { serverTester(serverConfig()) }
                                            .getOrElse { ServerTestResult(false, it.message ?: "") }
                                        serverTesting = false
                                    }
                                },
                                enabled = serverUrl.isNotBlank() && !serverTesting,
                            ) {
                                Text(stringResource(Res.string.setup_test_server))
                            }
                        }
                        serverTest?.let { result ->
                            Text(
                                text = if (result.ok) {
                                    "${stringResource(Res.string.setup_server_ok)} ${result.detail}"
                                } else {
                                    result.detail
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (result.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    SetupStep.PERMISSIONS -> {
                        Text(
                            text = stringResource(Res.string.setup_permissions_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(Res.string.setup_permissions_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onOpenBatterySettings) {
                            Text(stringResource(Res.string.setup_battery_button))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stepIndex > 0) {
                    TextButton(onClick = { stepIndex-- }) {
                        Text(stringResource(Res.string.setup_back))
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(Res.string.setup_back))
                    }
                }
                val isLast = stepIndex == steps.lastIndex
                val nextEnabled = step != SetupStep.PLUGIN || pluginGateOpen
                Button(
                    onClick = { if (isLast) finish() else stepIndex++ },
                    enabled = nextEnabled,
                ) {
                    Text(stringResource(if (isLast) Res.string.setup_finish else Res.string.setup_next))
                }
            }
        }
    }
}

@Composable
private fun ChipRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(label) },
            )
        }
        Spacer(Modifier.width(2.dp))
    }
}
