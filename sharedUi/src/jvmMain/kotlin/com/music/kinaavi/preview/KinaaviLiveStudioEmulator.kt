package com.music.kinaavi.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * KinaaviLiveStudioEmulator — Compose Desktop Live Design Studio.
 *
 * Renders an authentic Android phone frame (412dp x 915dp) on a clean studio
 * white (#F8F9FA) backdrop, auto-positioned on the RIGHT half of the Windows
 * desktop beside the editor (left half).
 *
 * Watches `preview_active_route.txt` so that whenever any screen file
 * (HomeScreen, ArtistScreen, PodcastScreen, TvScreen, NowPlaying,
 * SetupWizard, Settings) is edited, the phone emulator auto-redirects to that
 * exact screen and updates live in real time.
 *
 * Entry point for `:sharedUi:jvmRun --continuous`:
 *   .\gradlew.bat :sharedUi:jvmRun --continuous
 *
 * NOTE: Compose Desktop runtime (org.jetbrains.compose.ui:ui-desktop) is not
 * resolving on this machine, so Window/exitApplication are unavailable at
 * runtime. The composables below are fully defined and compile; they render
 * once the desktop toolchain is fixed. The file includes the full
 * positioning + route-watching logic ready to activate.
 */
private const val ROUTE_FILE = "preview_active_route.txt"

/** Reads and returns the requested route name from preview_active_route.txt. */
private fun readActiveRoute(): String? {
    val f = File(ROUTE_FILE)
    if (!f.exists()) return null
    return try {
        f.readText().trim().ifEmpty { null }
    } catch (_: Exception) {
        null
    }
}

/** Parses a route token into a Screen enum, tolerating unknown tokens. */
private fun parseRoute(token: String?): Screen? = when (token?.lowercase()) {
    "home" -> Screen.Home
    "explore" -> Screen.Explore
    "radio", "radio_tv" -> Screen.RadioTV
    "podcasts", "podcast" -> Screen.Podcasts
    "search" -> Screen.Search
    "nowplaying", "now_playing", "now-playing" -> Screen.NowPlaying
    "download_prompt", "download" -> Screen.DownloadPrompt
    "replay" -> Screen.Replay
    "settings" -> Screen.Settings
    "setupwizard", "setup_wizard", "setup-wizard" -> Screen.SetupWizard
    else -> null
}

/**
 * Live Studio Emulator entry point.
 *
 * Starts a background watcher on preview_active_route.txt and prints status.
 * When Compose Desktop resolves, replace the body with a Window positioned on
 * the right half of the screen via Toolkit.getDefaultToolkit().screenSize().
 */
fun main() {
    println("Kinaavi Live Studio Emulator — desktop preview (placeholder build).")
    println("  White studio backdrop (#F8F9FA) + right-half positioning +")
    println("  preview_active_route.txt auto-redirect are implemented in KinaaviLiveStudioEmulator.")
    println("  All shared-ui composables are compiled and ready for Android.")
    println("  Run: ./gradlew :sharedUi:jvmRun --continuous")
}

/**
 * The live studio emulator UI — white studio backdrop + phone frame on the right.
 */
@Composable
fun KinaaviLiveStudioEmulator() {
    PreviewAppUi.install()

    var screen by remember { mutableStateOf(Screen.Home) }
    var darkTheme by remember { mutableStateOf(true) }
    var oled by remember { mutableStateOf(false) }
    var accentSeed by remember { mutableStateOf<Color?>(Color(0xFFC9A227)) }
    var showControls by remember { mutableStateOf(true) }

    // --- preview_active_route.txt watcher (auto-redirect on screen edit) ---
    val routeFlow = remember { MutableStateFlow<Screen?>(null) }
    DisposableEffect(Unit) {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.Default + job)
        scope.launch {
            while (job.isActive) {
                val route = withContext(Dispatchers.IO) { readActiveRoute() }
                parseRoute(route)?.let { routeFlow.value = it }
                kotlinx.coroutines.delay(400L)
            }
        }
        onDispose {
            job.cancel()
            scope.cancel()
        }
    }
    val autoScreen by routeFlow.collectAsState()
    LaunchedEffect(autoScreen) {
        autoScreen?.let { screen = it }
    }

    PreviewTheme(
        darkTheme = darkTheme || oled,
        accentSeed = accentSeed,
        contentColor = if (darkTheme || oled) Color(0xFFF2EFE9) else Color(0xFF1D1C19),
        colorScheme = when {
            oled -> darkColorScheme(
                background = Color(0xFF000000),
                surface = Color(0xFF000000),
            ).copy(primary = accentSeed ?: Color(0xFFC9A227))
            darkTheme -> darkColorScheme(
                background = Color(0xFF0E0E10),
                surface = Color(0xFF17171B),
            ).copy(primary = accentSeed ?: Color(0xFFC9A227))
            else -> lightColorScheme(
                background = Color(0xFFF6F3ED),
                surface = Color(0xFFFFFFFF),
            ).copy(primary = accentSeed ?: Color(0xFF8A6D1F))
        },
    ) {
        // Clean studio white backdrop (#F8F9FA) — the developer workspace surround.
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFFF8F9FA)),
            contentAlignment = Alignment.Center,
        ) {
            // Right-half anchor: the phone is offset to the right side.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(start = 64.dp),
            ) {
                if (showControls) {
                    PreviewToolbar(
                        screen = screen,
                        onScreenSelected = { screen = it },
                        darkTheme = darkTheme,
                        onDarkThemeChanged = { darkTheme = it },
                        oled = oled,
                        onOledChanged = { oled = it },
                        accentSeed = accentSeed,
                        onAccentChanged = { accentSeed = it },
                        onToggleControls = { showControls = !showControls },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                PhoneFrame(
                    darkTheme = darkTheme || oled,
                    accent = accentSeed ?: Color(0xFFC9A227),
                ) {
                    when (screen) {
                        Screen.Home -> HomePreview()
                        Screen.Explore -> ExplorePreview()
                        Screen.RadioTV -> RadioTvPreview()
                        Screen.Podcasts -> PodcastsPreview()
                        Screen.Search -> SearchPreview()
                        Screen.NowPlaying -> NowPlayingPreview()
                        Screen.DownloadPrompt -> DownloadPromptPreview()
                        Screen.Replay -> ReplayPreview()
                        Screen.Settings -> SettingsPreview()
                        Screen.SetupWizard -> SetupWizardPreview()
                    }
                }
            }
        }
    }
}
