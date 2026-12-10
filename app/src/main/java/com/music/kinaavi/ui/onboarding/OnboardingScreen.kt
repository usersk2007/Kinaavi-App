package com.music.kinaavi.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.kinaavi.data.sources.SourceHealth
import com.music.kinaavi.data.sources.SourceRegistry
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.kinaavi.R
import com.music.kinaavi.data.settings.AppFont
import com.music.kinaavi.data.settings.ThemeMode
import com.music.kinaavi.sharedui.resources.Res
import com.music.kinaavi.sharedui.resources.ic_google_g
import com.music.kinaavi.sharedui.resources.ic_logo
import org.jetbrains.compose.resources.painterResource
import com.music.kinaavi.ui.icons.AuroraIcons
import com.music.kinaavi.ui.icons.KinaaviIcons
import com.music.kinaavi.ui.player.MeshGradientBackground
import com.music.kinaavi.ui.player.MESH_CYCLE_MILLIS
import com.music.kinaavi.ui.player.MeshPalette
import com.music.kinaavi.ui.player.WelcomeMeshPalettes
import com.music.kinaavi.ui.player.cyclingMeshPalette

/**
 * The welcome pages: a name for Listen Together, an optional plugin (addon)
 * link, an optional personal Musixmatch key, then the YouTube sign-in.
 *
 * Shown once — to new installs and, because the flag it sets is new, to anyone
 * updating from a build without it. The second page is skipped for an account
 * that is already signed in; asking somebody to connect what is connected
 * reads as the app having forgotten them.
 *
 * Always drawn dark, whatever the theme, for the same reason Replay is: the
 * mesh is colour, and white type is what sits on colour.
 */
@Composable
fun OnboardingScreen(
    signedIn: Boolean,
    initialName: String,
    initialMusixmatchKey: String = "",
    initialThemeMode: ThemeMode = ThemeMode.DARK,
    initialAppFont: AppFont = AppFont.DEFAULT,
    initialLiquidGlass: Boolean = true,
    /** Saves the party name. Called on Next, before the preferences page. */
    onNameChosen: (String) -> Unit,
    onThemeModeChosen: (ThemeMode) -> Unit = {},
    onAppFontChosen: (AppFont) -> Unit = {},
    onLiquidGlassChanged: (Boolean) -> Unit = {},
    /** Saves the listener's own personal Musixmatch developer API key. */
    onMusixmatchKeySaved: (String) -> Unit = {},
    /** Opens the Google sign-in. The caller finishes onboarding once it lands. */
    onSignIn: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(PAGE_NAME) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var musixmatchKey by rememberSaveable { mutableStateOf(initialMusixmatchKey) }
    var customAddonUrl by rememberSaveable { mutableStateOf("") }
    var pluginSetupStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var pluginStatusGood by rememberSaveable { mutableStateOf(false) }
    var pluginSaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val uriHandler = LocalUriHandler.current

    BackHandler(enabled = page > PAGE_NAME) {
        page = when (page) {
            PAGE_CONNECT -> PAGE_MUSIXMATCH
            PAGE_MUSIXMATCH -> PAGE_PLUGINS
            PAGE_PLUGINS -> PAGE_PREFS
            else -> PAGE_NAME
        }
    }
    // "Sign in with Google" goes through the app's own sign-in WebView, raised
    // over this page; the account landing is what ends the welcome.
    LaunchedEffect(signedIn, page) {
        if (signedIn && page == PAGE_CONNECT) onFinish()
    }

    // The mesh never settles on one palette: each crossfade is as long as the
    // hold, so one runs straight into the next.
    val palette = cyclingMeshPalette(
        when (page) {
            PAGE_NAME -> WelcomeMeshPalettes
            PAGE_PREFS -> PrefsPalettes
            PAGE_PLUGINS -> PluginsPalettes
            PAGE_MUSIXMATCH -> MusixmatchPalettes
            else -> ConnectPalettes
        },
    )

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            // Swallows every touch the pages don't, so nothing reaches the app
            // laid out underneath — and a tap on the backdrop puts the keyboard
            // away, which is where a thumb goes to dismiss one.
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
    ) {
        MeshGradientBackground(
            palette = palette,
            trackKey = page,
            continuous = false,
            driftMillis = 6_000,
            colorFadeMillis = MESH_CYCLE_MILLIS,
        )
        // The mesh carries its own light scrim for a player's controls; two
        // full-width buttons and a paragraph want the foot of it a shade deeper.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.05f),
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.45f),
                    ),
                ),
        )

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState > initialState
                val slide = tween<IntOffset>(420)
                (slideInHorizontally(slide) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(320, 100)))
                    .togetherWith(
                        slideOutHorizontally(slide) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(200)),
                    )
            },
            label = "onboardingPage",
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
        ) { shown ->
            OnboardingPage {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable { onFinish() }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                when (shown) {
                    PAGE_NAME -> NamePage(
                        name = name,
                        onNameChange = { name = it.take(NAME_LIMIT) },
                        onNext = next@{
                            val chosen = name.trim()
                            if (chosen.isEmpty()) return@next
                            focusManager.clearFocus()
                            onNameChosen(chosen)
                            page = PAGE_PREFS
                        },
                    )
                    PAGE_PREFS -> PreferencesPage(
                        themeMode = initialThemeMode,
                        appFont = initialAppFont,
                        liquidGlass = initialLiquidGlass,
                        onThemeModeChosen = onThemeModeChosen,
                        onAppFontChosen = onAppFontChosen,
                        onLiquidGlassChanged = onLiquidGlassChanged,
                        onBack = { page = PAGE_NAME },
                        onNext = {
                            focusManager.clearFocus()
                            page = PAGE_PLUGINS
                        },
                    )
                    PAGE_PLUGINS -> PluginsSetupPage(
                        addonUrl = customAddonUrl,
                        onAddonUrlChange = {
                            customAddonUrl = it.trim()
                            pluginSetupStatus = null
                            pluginStatusGood = false
                        },
                        status = pluginSetupStatus,
                        statusIsGood = pluginStatusGood,
                        saving = pluginSaving,
                        onBack = { page = PAGE_PREFS },
                        onContinue = {
                            focusManager.clearFocus()
                            val url = customAddonUrl.trim()
                            if (url.isBlank()) {
                                page = PAGE_MUSIXMATCH
                            } else if (!pluginSaving) {
                                pluginSaving = true
                                scope.launch {
                                    // The same identify -> duplicate -> probe
                                    // the Settings editor runs, so a link pasted
                                    // here is judged exactly as one pasted there
                                    // would be: a manifest spelling of an addon
                                    // already added says so instead of adding it
                                    // twice, and a server that refuses is named
                                    // before the welcome moves on.
                                    val identified = withContext(Dispatchers.IO) {
                                        runCatching { SourceRegistry.identify(url) }
                                            .getOrElse { Result.failure(it) }
                                    }
                                    val found = identified.getOrNull()
                                    pluginSaving = false
                                    if (found == null) {
                                        pluginStatusGood = false
                                        pluginSetupStatus =
                                            identified.exceptionOrNull()?.message
                                                ?: "That link could not be read as a plugin. Paste the plugin's manifest link and try again."
                                        return@launch
                                    }
                                    SourceRegistry.duplicateOf(found.baseUrl)?.let { existing ->
                                        pluginStatusGood = false
                                        pluginSetupStatus =
                                            "Already added as ${existing.displayName}"
                                        return@launch
                                    }
                                    val health = withContext(Dispatchers.IO) {
                                        runCatching { SourceRegistry.probeCandidate(found) }
                                            .getOrElse {
                                                SourceHealth.Unreachable(it.message ?: "Failed")
                                            }
                                    }
                                    // Stored even when the probe is unhappy — a
                                    // sleeping server is still worth keeping,
                                    // as in Settings — but the welcome only
                                    // moves on by itself when it answered.
                                    SourceRegistry.add(found.copy(enabled = true))
                                    when (health) {
                                        is SourceHealth.Ok -> {
                                            pluginStatusGood = true
                                            pluginSetupStatus = listOfNotNull(
                                                "Connected",
                                                found.label.ifBlank { "Custom Addon" },
                                                health.detail,
                                            ).joinToString(" · ")
                                            page = PAGE_MUSIXMATCH
                                        }
                                        is SourceHealth.Rejected -> {
                                            pluginStatusGood = false
                                            pluginSetupStatus = health.reason
                                        }
                                        is SourceHealth.Unreachable -> {
                                            pluginStatusGood = false
                                            pluginSetupStatus = health.reason
                                        }
                                    }
                                }
                            }
                        },
                        onSkipWithFree = {
                            focusManager.clearFocus()
                            page = PAGE_MUSIXMATCH
                        },
                    )
                    PAGE_MUSIXMATCH -> MusixmatchSetupPage(
                        apiKey = musixmatchKey,
                        onApiKeyChange = { musixmatchKey = it.take(128) },
                        onOpenPortal = {
                            runCatching {
                                uriHandler.openUri(com.music.kinaavi.data.lyrics.Musixmatch.DEVELOPER_PORTAL_URL)
                            }
                        },
                        onBack = { page = PAGE_PLUGINS },
                        onContinue = { saveKey ->
                            focusManager.clearFocus()
                            if (saveKey && musixmatchKey.isNotBlank()) {
                                onMusixmatchKeySaved(musixmatchKey)
                            }
                            if (signedIn) onFinish() else page = PAGE_CONNECT
                        },
                    )
                    else -> ConnectPage(
                        onBack = { page = PAGE_MUSIXMATCH },
                        onSignIn = onSignIn,
                        onSkip = onFinish,
                    )
                }
            }
        }
    }
}

/** The column every page is laid out in, capped so a tablet doesn't stretch it. */
@Composable
private fun OnboardingPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 28.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.NamePage(
    name: String,
    onNameChange: (String) -> Unit,
    onNext: () -> Unit,
) {
    // With the keyboard up there is room for the title or the logo, not both;
    // the title is the one that says where you are.
    val keyboardUp = WindowInsets.isImeVisible
    AnimatedVisibility(
        visible = !keyboardUp,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column {
            Spacer(Modifier.height(56.dp))
            Image(
                painter = painterResource(Res.drawable.ic_logo),
                contentDescription = "Kinaavi",
                modifier = Modifier.size(48.dp),
            )
        }
    }
    Spacer(Modifier.height(24.dp))
    val firstName = name.trim().substringBefore(' ').takeIf { it.isNotBlank() }
                        Title(if (firstName != null) "Welcome, $firstName" else "Welcome to Kinaavi")
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Lossless sound, live radio, podcasts and TV — tuned to you.",
        style = MaterialTheme.typography.labelLarge,
        color = Color(0xFF5EE7FF),
    )

    Spacer(Modifier.weight(1f))

    Text(
        text = stringResource(R.string.onboarding_name_prompt),
        style = MaterialTheme.typography.titleMedium,
        fontSize = 17.sp,
        color = Color.White.copy(alpha = 0.78f),
        modifier = Modifier.padding(start = 4.dp),
    )
    Spacer(Modifier.height(12.dp))
    NameField(value = name, onValueChange = onNameChange, onDone = onNext)
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.onboarding_name_footer),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.55f),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Spacer(Modifier.height(28.dp))
    PillButton(
        label = stringResource(R.string.onboarding_next),
        onClick = onNext,
        enabled = name.isNotBlank(),
        primary = true,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.ConnectPage(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSkip: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.onboarding_connect_title))
    Spacer(Modifier.height(14.dp))
    Text(
        text = stringResource(R.string.onboarding_connect_body),
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        color = Color.White.copy(alpha = 0.72f),
    )

    Spacer(Modifier.weight(1f))

    PillButton(
        label = stringResource(R.string.onboarding_sign_in_google),
        onClick = onSignIn,
        primary = true,
        leading = {
            Image(
                painter = painterResource(Res.drawable.ic_google_g),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
    )
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = stringResource(R.string.onboarding_skip_sign_in),
        onClick = onSkip,
        primary = false,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.PreferencesPage(
    themeMode: ThemeMode,
    appFont: AppFont,
    liquidGlass: Boolean,
    onThemeModeChosen: (ThemeMode) -> Unit,
    onAppFontChosen: (AppFont) -> Unit,
    onLiquidGlassChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title("Make it yours")
    Spacer(Modifier.height(12.dp))
    Text(
        text = "Set the look once, here — every choice stays editable in Settings.",
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = Color.White.copy(alpha = 0.72f),
    )
    Spacer(Modifier.height(24.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(28.dp))
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AuroraIcons.HalfCircle, contentDescription = null, tint = Color(0xFF5EE7FF), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ThemeMode.SYSTEM to AuroraIcons.HalfCircle,
                    ThemeMode.LIGHT to AuroraIcons.Sun,
                    ThemeMode.DARK to AuroraIcons.Moon,
                ).forEach { (mode, icon) ->
                    val selected = themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable { onThemeModeChosen(mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = if (selected) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) Color.Black else Color.White,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AuroraIcons.TypeAa, contentDescription = null, tint = Color(0xFF5EE7FF), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Type face",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AppFont.DEFAULT to ("Outfit" to "Geometric glass sans · new default"),
                    AppFont.LEGACY to ("SF Pro Classic" to "The original Kinaavi face"),
                    AppFont.EDITORIAL_SERIF to ("Editorial Serif" to "Warm book serif"),
                    AppFont.GEOMETRIC_SANS to ("Geometric Sans" to "Clean, wide letterforms"),
                    AppFont.ROUNDED_SOFT to ("Rounded Soft" to "Friendly rounded terminals"),
                ).forEach { (font, labelAndSub) ->
                    val selected = appFont == font
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable { onAppFontChosen(font) }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = labelAndSub.first,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) Color.Black else Color.White,
                            )
                            Text(
                                text = labelAndSub.second,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) Color.Black.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.58f),
                            )
                        }
                        if (selected) {
                            Icon(AuroraIcons.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AuroraIcons.DropletHalf, contentDescription = null, tint = Color(0xFF5EE7FF), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Liquid glass",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Text(
                        text = "Frosted blur on cards, bars and the player",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.58f),
                    )
                }
                Switch(
                    checked = liquidGlass,
                    onCheckedChange = onLiquidGlassChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF38BDF8),
                        uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        uncheckedTrackColor = Color.White.copy(alpha = 0.18f),
                        uncheckedBorderColor = Color.Transparent,
                        checkedBorderColor = Color.Transparent,
                    ),
                )
            }
        }
    }
    Spacer(Modifier.weight(1f))
    PillButton(label = stringResource(R.string.onboarding_next), onClick = onNext, primary = true)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.PluginsSetupPage(
    addonUrl: String,
    onAddonUrlChange: (String) -> Unit,
    status: String?,
    statusIsGood: Boolean = false,
    saving: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onSkipWithFree: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title("Lossless & Open Engines")
    Spacer(Modifier.height(12.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .border(0.8.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "FREE LOSSLESS ACTIVE",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF5EE7FF),
            )
            Text(
                text = "Monochrome FLAC + YouTube Music",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            Text(
                text = "Built in and ready automatically. Streams CD/Hi-Res FLAC & Spatial DSP without requiring any personal account or API token.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.26f))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "OPTIONAL · CUSTOM ADDON / HI-RES 24-BIT",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF8FD8FF),
            )
            Text(
                text = "Have your own Tidal / Qobuz / Muzo addon? Copy its manifest link from your plugin provider's website or README, then paste it below — you can also edit it later under Settings -> Add-ons & Hi-Res Servers.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .clickable { runCatching { uriHandler.openUri("https://data.kouzu.in") } }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AuroraIcons.Globe, contentDescription = null, tint = Color(0xFF5EE7FF), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Where do I get a plugin link?",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
    Spacer(Modifier.weight(1f))
    if (!status.isNullOrBlank()) {
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = if (statusIsGood) Color(0xFF5EE7FF) else Color(0xFFFFD580),
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (addonUrl.isEmpty()) {
            Text(
                text = "Optional: https://your-addon.example/manifest.json",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.44f),
                maxLines = 1,
            )
        }
        BasicTextField(
            value = addonUrl,
            onValueChange = onAddonUrlChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onContinue() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (addonUrl.isBlank()) {
        // One tap instead of a hunt for long-press paste: the link a plugin
        // provider just handed over is already on the clipboard.
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f))
                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                .clickable {
                    clipboard.getText()?.text?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let(onAddonUrlChange)
                }
                .padding(horizontal = 18.dp, vertical = 9.dp),
        ) {
            Text(
                text = "Paste plugin link from clipboard",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = when {
            saving -> "Checking addon..."
            addonUrl.isNotBlank() -> "Connect Addon & Continue"
            else -> "Continue with Free Lossless"
        },
        onClick = if (addonUrl.isNotBlank()) onContinue else onSkipWithFree,
        primary = true,
    )
    if (addonUrl.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        PillButton(
            label = "Skip Addon for Now",
            onClick = onSkipWithFree,
            primary = false,
        )
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.MusixmatchSetupPage(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onOpenPortal: () -> Unit,
    onBack: () -> Unit,
    onContinue: (saveKey: Boolean) -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title("Your own Lyrics API")
    Spacer(Modifier.height(12.dp))
    Text(
        text = "Create a free personal Musixmatch developer key (100+ songs/day) and paste it here so your lyrics quota is yours alone and never shared.",
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = Color.White.copy(alpha = 0.78f),
    )
    Spacer(Modifier.weight(1f))
    ApiKeyField(
        value = apiKey,
        onValueChange = onApiKeyChange,
        onDone = { onContinue(true) },
    )
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = "Open developer.musixmatch.com",
        onClick = onOpenPortal,
        primary = false,
    )
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = if (apiKey.isNotBlank()) "Save Key & Continue" else "Continue with Free Lyrics",
        onClick = { onContinue(apiKey.isNotBlank()) },
        primary = true,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ApiKeyField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    val style = MaterialTheme.typography.titleMedium.copy(
        fontSize = 18.sp,
        color = Color.White,
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = "Paste Musixmatch API key...",
                style = style,
                color = Color.White.copy(alpha = 0.42f),
                maxLines = 1,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Replay's heading, scaled up: the one line each page exists to say. */
@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.displayLarge.copy(
            fontSize = 40.sp,
            lineHeight = 44.sp,
            letterSpacing = (-1.2).sp,
        ),
        color = Color.White,
    )
}

/**
 * The name, set in the heading's own face and weight so what you type reads
 * as part of the page rather than a form on top of it.
 */
@Composable
private fun NameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    val style = MaterialTheme.typography.displayLarge.copy(
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.6).sp,
        color = Color.White,
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                AuroraIcons.Person,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.onboarding_name_hint),
                        style = style,
                        color = Color.White.copy(alpha = 0.38f),
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { onDone() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * A full-width capsule. Primary is white on the mesh, the way Apple Music's
 * own welcome sheet does it; secondary is the same shape in frosted white, so
 * the pair reads as a choice rather than a button and an afterthought.
 */
@Composable
private fun PillButton(
    label: String,
    onClick: () -> Unit,
    primary: Boolean,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 900f), label = "pillScale")
    val alpha by animateFloatAsState(if (enabled) 1f else 0.4f, tween(180), label = "pillAlpha")
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp,
            fontWeight = FontWeight.W700,
            color = if (primary) Color.Black else Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = KinaaviIcons.ChevronRight,
            contentDescription = stringResource(R.string.onboarding_back),
            tint = Color.White,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { scaleX = -1f },
        )
    }
}

private const val PAGE_NAME = 0
private const val PAGE_PREFS = 1
private const val PAGE_PLUGINS = 2
private const val PAGE_MUSIXMATCH = 3
private const val PAGE_CONNECT = 4

/** Long enough for a full name; the party server keeps the first 80. */
private const val NAME_LIMIT = 40

private val PrefsPalettes = listOf(
    MeshPalette(listOf(Color(0xFF8B7CFF), Color(0xFF5EE7FF), Color(0xFF1D4ED8), Color(0xFF070B16))),
    MeshPalette(listOf(Color(0xFFFFB35C), Color(0xFF38BDF8), Color(0xFF6D28D9), Color(0xFF081426))),
)

private val PluginsPalettes = listOf(
    MeshPalette(listOf(Color(0xFF062A3A), Color(0xFF0E7490), Color(0xFF2563EB), Color(0xFF050B18))),
    MeshPalette(listOf(Color(0xFF0B1B33), Color(0xFF155E8A), Color(0xFF38BDF8), Color(0xFF0A1226))),
)

private val MusixmatchPalettes = listOf(
    MeshPalette(listOf(Color(0xFFFFB35C), Color(0xFF5EE7FF), Color(0xFF2563EB), Color(0xFF0A1428))),
    MeshPalette(listOf(Color(0xFF38BDF8), Color(0xFF8B7CFF), Color(0xFF0891B2), Color(0xFF050B18))),
)

/** The account page in the same aurora-glass family as the pages before it. */
private val ConnectPalettes = listOf(
    MeshPalette(listOf(Color(0xFF5EE7FF), Color(0xFF2962FF), Color(0xFF8B7CFF), Color(0xFF0A1030))),
    MeshPalette(listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFFFFB35C), Color(0xFF081426))),
    MeshPalette(listOf(Color(0xFF2BD9C7), Color(0xFF1E9BE0), Color(0xFF3D5AFE), Color(0xFF06222E))),
    MeshPalette(listOf(Color(0xFF4F7CFF), Color(0xFF8B7CFF), Color(0xFF2BD9FF), Color(0xFF0A0F24))),
)
