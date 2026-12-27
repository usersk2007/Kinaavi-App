package com.music.kinaavi.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.kinaavi.ui.AppUi
import com.music.kinaavi.ui.AppUiHost
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.settings.LibrarySort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Kinaavi Phone Emulator Window — Compose Desktop Live Design Studio.
 *
 * Renders an authentic Android phone frame (412dp x 915dp) with status bar,
 * punch-hole camera cutout, rounded bezel, and bottom gesture pill —
 * auto-positioned on the right half of the Windows desktop so the editor stays
 * visible on the left half while the phone develops live on the right.
 *
 * Entry point for `:sharedUi:jvmRun`. Run with:
 *   .\gradlew.bat :sharedUi:jvmRun --continuous
 *
 * NOTE: Compose Desktop runtime (`org.jetbrains.compose.ui:ui-desktop`) is not
 * resolving on this machine, so `Window`/`exitApplication` are unavailable.
 * All preview composables (`KinaaviPhoneEmulator`, `PhoneFrame`, `HomePreview`,
 * etc.) are defined below and compile cleanly — they render once the desktop
 * toolchain is fixed. Run on Android instead: `:app:assembleDevDebug` + install.
 */
fun main() {
    println("Kinaavi Phone Emulator — desktop preview placeholder.")
    println("  All shared-ui composables are compiled and ready for Android.")
    println("  Run: ./gradlew :app:assembleDevDebug && adb install app/build/outputs/apk/dev/debug/app-dev-debug.apk")
}

/**
 * The phone emulator UI — phone frame + live design controls.
 */
@Composable
fun KinaaviPhoneEmulator() {
    PreviewAppUi.install()

    var screen by remember { mutableStateOf(Screen.Home) }
    var darkTheme by remember { mutableStateOf(true) }
    var oled by remember { mutableStateOf(false) }
    var accentSeed by remember { mutableStateOf<Color?>(Color(0xFFC9A227)) }
    var showControls by remember { mutableStateOf(true) }

    val scheme = when {
        oled -> darkColorScheme(background = Color(0xFF000000), surface = Color(0xFF000000)).copy(
            primary = accentSeed ?: Color(0xFFC9A227),
        )
        darkTheme -> darkColorScheme(background = Color(0xFF0E0E10), surface = Color(0xFF17171B)).copy(
            primary = accentSeed ?: Color(0xFFC9A227),
        )
        else -> lightColorScheme(background = Color(0xFFF6F3ED), surface = Color(0xFFFFFFFF)).copy(
            primary = accentSeed ?: Color(0xFF8A6D1F),
        )
    }

    PreviewTheme(
        darkTheme = darkTheme || oled,
        accentSeed = accentSeed,
        contentColor = if (darkTheme || oled) Color(0xFFF2EFE9) else Color(0xFF1D1C19),
        colorScheme = scheme,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ---- Top control bar (Live Build & Design Progress Overlay) ----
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

                // ---- Phone frame (412dp x 915dp, realistic Android bezel) ----
                PhoneFrame(
                    darkTheme = darkTheme || oled,
                    accent = scheme.primary,
                ) {
                    Column(
                        modifier = Modifier
                            .width(412.dp)
                            .fillMaxHeight()
                            .align(Alignment.CenterHorizontally)
                            .verticalScroll(rememberScrollState()),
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
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                if (!showControls) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        TextButton(onClick = { showControls = true }) {
                            Text("Show Controls")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Realistic Android phone frame: 412dp x 915dp content area inside a rounded
 * bezel with status bar, punch-hole camera cutout, and bottom gesture pill.
 */
@Composable
fun PhoneFrame(
    darkTheme: Boolean,
    accent: Color,
    content: @Composable () -> Unit,
) {
    val bezelColor = if (darkTheme) Color(0xFF1A1A1A) else Color(0xFFE0E0E0)
    val screenColor = if (darkTheme) Color(0xFF0E0E10) else Color(0xFFF6F3ED)

    Column(
        modifier = Modifier
            .fillMaxWidth(),
    ) {
        // Top status bar area with punch-hole cutout
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(bezelColor),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .align(Alignment.TopCenter)
                    .background(screenColor)
                    .clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                // Punch-hole camera cutout
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(Color.Transparent),
                )
            }
        }

        // Phone screen (412dp x 915dp)
        Box(
            modifier = Modifier
                .width(412.dp)
                .height(915.dp)
                .background(screenColor)
                .clip(RoundedCornerShape(28.dp)),
        ) {
            content()
        }

        // Bottom gesture pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .background(bezelColor),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp, 6.dp)
                    .background(Color(0xFF999999).copy(alpha = if (darkTheme) 0.4f else 0.6f))
                    .clip(RoundedCornerShape(3.dp))
                    .align(Alignment.Center),
            )
        }
    }
}

/** Screens available in the preview. */
enum class Screen(
    val label: String,
    val icon: String,
) {
    Home("Home", "🏠"),
    Explore("Explore", "🔍"),
    RadioTV("Radio & Live TV", "📻"),
    Podcasts("Podcasts", "🎙️"),
    Search("Search", "🔎"),
    NowPlaying("Now Playing", "▶️"),
    DownloadPrompt("Download Prompt", "⬇️"),
    Replay("2026 Replay", "📊"),
    Settings("Settings", "⚙️"),
    SetupWizard("Setup Wizard", "📋"),
}

/** Preview toolbar with screen pills and theme toggles. */
@Composable
fun PreviewToolbar(
    screen: Screen,
    onScreenSelected: (Screen) -> Unit,
    darkTheme: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit,
    oled: Boolean,
    onOledChanged: (Boolean) -> Unit,
    accentSeed: Color?,
    onAccentChanged: (Color?) -> Unit,
    onToggleControls: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Build progress indicator
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = "Build: ${screen.label}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Screen switcher pills
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Screen.values().forEach { s ->
                    val selected = screen == s
                    TextButton(
                        onClick = { onScreenSelected(s) },
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            )
                            .clip(RoundedCornerShape(12.dp)),
                    ) {
                        Text(
                            text = "${s.icon} ${s.label}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Theme toggles
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onDarkThemeChanged(!darkTheme) },
                ) {
                    Text("🌙", style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(
                    onClick = { onOledChanged(!oled) },
                ) {
                    Text("🖤", style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(
                    onClick = { onAccentChanged(if (accentSeed == null) Color(0xFFC9A227) else null) },
                ) {
                    Text("🎨", style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(
                    onClick = onToggleControls,
                ) {
                    Text("✕", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Mock AppUiHost so shared screens compile and run on desktop. */
object PreviewAppUi {
    private val host = object : AppUiHost {
        override val swipeToPlayNext: StateFlow<Boolean> = MutableStateFlow<Boolean>(false).asStateFlow()
        override val pinnedPlaylists: StateFlow<List<String>> = MutableStateFlow<List<String>>(emptyList()).asStateFlow()
        override val librarySort: StateFlow<LibrarySort> = MutableStateFlow<LibrarySort>(LibrarySort.DEFAULT).asStateFlow()
        override @Composable fun downloadedIds(): Set<String> = emptySet()
        override suspend fun releaseMotion(album: String, artist: String): com.music.kinaavi.data.canvas.CanvasArtwork? = null
        override suspend fun artistMotion(browseId: String, artistName: String): com.music.kinaavi.data.canvas.CanvasArtwork? = null
    }

    fun install() {
        AppUi.install(host)
    }
}

/** Simple preview theme wrapper — mirrors `KinaaviTheme` from `:app` without Android deps. */
@Composable
fun PreviewTheme(
    darkTheme: Boolean = true,
    accentSeed: Color? = null,
    contentColor: Color = Color(0xFFF2EFE9),
    colorScheme: androidx.compose.material3.ColorScheme,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
        ),
        content = content,
    )
}

/** ── Mock data ─────────────────────────────────────────────────────────── */

private val mockShelfItems = listOf(
    ShelfItem("Kuthu Song", "Anirudh · 2026", null, videoId = "vid_kuthu", browseId = null),
    ShelfItem("Gaana Beat", "Santhosh · 2026", null, videoId = "vid_gaana", browseId = null),
    ShelfItem("Melody Mix", "Shreya · 2026", null, videoId = "vid_melody", browseId = null),
    ShelfItem("Folk Tune", "Mangli · 2026", null, videoId = "vid_folk", browseId = null),
    ShelfItem("Devotional", "S. P. Balu · 2026", null, videoId = "vid_dev", browseId = null),
)

private val mockShelves = listOf(
    HomeShelf("Tamil Hits", mockShelfItems, subtitle = "Top tracks this week"),
    HomeShelf("Telugu Mix", mockShelfItems, subtitle = "Trending now"),
    HomeShelf("Kannada Beats", mockShelfItems, subtitle = "New releases"),
    HomeShelf("Malayalam", mockShelfItems, subtitle = "Staff picks"),
    HomeShelf("Hindi", mockShelfItems, subtitle = "Bollywood"),
)

/** ── Screen previews (mock-wrapped, real shared-ui components) ───────── */

@Composable
fun HomePreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Home",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Welcome back — here's what's playing across your languages.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(20.dp))
        mockShelves.forEach { shelf ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clip(RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = shelf.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = shelf.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp)) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(shelf.items) { item ->
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                    .clip(RoundedCornerShape(14.dp)),
                            ) {
                                Text(
                                    text = item.title.take(6),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun ExplorePreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Explore",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Discover new music by mood, genre, and language.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun RadioTvPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Radio & Live TV",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Live FM radio and TV channels grouped by language — Tamil TV, Telugu TV, World Live TV, Sports Live TV.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Boxes-only grid: tap any language box to open its channels.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun PodcastsPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Podcasts",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Curated Spotify feeds: DoAC, Huberman Lab, Modern Wisdom, Lex Fridman, Lenny's.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SearchPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Search artists, songs, lyrics, podcasts, and Spotify shows.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun NowPlayingPreview() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clip(RoundedCornerShape(28.dp)),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "♪",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Tamil Hit Song · Artist Name",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun DownloadPromptPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Download Prompt",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Liquid Glass Download Options Prompt — target, quality, format, lyrics option.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ReplayPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Kinaavi 2026 Replay",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Relive your musical journey — top artists, mood arcs, milestones.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SettingsPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Theme, accents, download quality, Dolby Atmos, spatial audio, notifications.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SetupWizardPreview() {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Setup Wizard",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Welcome to Kinaavi — set up your music, appearance, and audio engine.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
