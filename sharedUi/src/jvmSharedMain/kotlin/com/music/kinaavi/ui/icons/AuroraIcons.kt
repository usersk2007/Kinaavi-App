package com.music.kinaavi.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The Aurora icon family (0.10.1): Kinaavi's own in-app glyphs, drawn from
 * scratch as a 1.9-weight round-cap stroke set with filled-dot accents.
 * Deliberately unlike the two sets the app inherited — the filled SF Symbols
 * retraced in `SfIcons` (which is why Settings read as a fork of the app this
 * one grew out of) and the stock Material Rounded icons in the player chrome.
 * Navigation, settings rows, menus and transport all speak this one language;
 * the launcher icon is not part of it and stays exactly as shipped.
 */
object AuroraIcons {

    private val ink = SolidColor(Color.Black)
    private const val SW = 1.9f

    private fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                path(stroke = ink, strokeLineWidth = SW, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { block() }
            }.build()

    private fun fillIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply { path(fill = ink) { block() } }.build()

    private fun mixedIcon(name: String, strokeBlock: PathBuilder.() -> Unit, fillBlock: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                path(stroke = ink, strokeLineWidth = SW, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { strokeBlock() }
                path(fill = ink) { fillBlock() }
            }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcToRelative(r, r, 0f, true, true, 2 * r, 0f)
        arcToRelative(r, r, 0f, true, true, -2 * r, 0f)
        close()
    }

    private fun PathBuilder.rrect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        moveTo(x + r, y)
        lineTo(x + w - r, y)
        quadTo(x + w, y, x + w, y + r)
        lineTo(x + w, y + h - r)
        quadTo(x + w, y + h, x + w - r, y + h)
        lineTo(x + r, y + h)
        quadTo(x, y + h, x, y + h - r)
        lineTo(x, y + r)
        quadTo(x, y, x + r, y)
        close()
    }

    // ---- Navigation ----

    val Home: ImageVector by lazy {
        mixedIcon("aurora_home",
            strokeBlock = {
                moveTo(12f, 3.6f)
                lineTo(20.2f, 10.6f)
                quadTo(20.6f, 11f, 20.2f, 11.4f)
                lineTo(19f, 12.2f)
                lineTo(19f, 19.4f)
                quadTo(19f, 20.4f, 18f, 20.4f)
                lineTo(6f, 20.4f)
                quadTo(5f, 20.4f, 5f, 19.4f)
                lineTo(5f, 12.2f)
                lineTo(3.8f, 11.4f)
                quadTo(3.4f, 11f, 3.8f, 10.6f)
                close()
                circle(12f, 15.8f, 2.1f)
            },
            fillBlock = { circle(12f, 15.8f, 1.05f) })
    }

    val Compass: ImageVector by lazy {
        mixedIcon("aurora_compass",
            strokeBlock = {
                moveTo(12f, 3.4f)
                lineTo(20.6f, 12f)
                lineTo(12f, 20.6f)
                lineTo(3.4f, 12f)
                close()
                moveTo(9.2f, 14.8f)
                lineTo(14.8f, 9.2f)
            },
            fillBlock = { circle(12f, 12f, 1.15f) })
    }

    val RadioTower: ImageVector by lazy {
        mixedIcon("aurora_radio",
            strokeBlock = {
                // Tower trapezoid with a crossbar.
                moveTo(9.8f, 20.6f)
                lineTo(11.1f, 11f)
                lineTo(12.9f, 11f)
                lineTo(14.2f, 20.6f)
                moveTo(10.6f, 16f)
                lineTo(13.4f, 16f)
                // Left wave, drawn as a sideways bracket.
                moveTo(6.2f, 5.6f)
                quadTo(3.8f, 8.4f, 6.2f, 11.2f)
                // Right wave.
                moveTo(17.8f, 5.6f)
                quadTo(20.2f, 8.4f, 17.8f, 11.2f)
            },
            fillBlock = { circle(12f, 8.4f, 1.5f) })
    }

    val PodcastMic: ImageVector by lazy {
        strokeIcon("aurora_podcast") {
            rrect(9.3f, 3.2f, 5.4f, 9f, 2.7f)
            moveTo(6.2f, 11f)
            quadTo(6.2f, 16.8f, 12f, 16.8f)
            quadTo(17.8f, 16.8f, 17.8f, 11f)
            moveTo(12f, 16.8f)
            lineTo(12f, 20.4f)
            moveTo(8.4f, 20.4f)
            lineTo(15.6f, 20.4f)
            // Side ticks that say "on air" rather than dictaphone.
            moveTo(4.6f, 8f)
            lineTo(6.4f, 8f)
            moveTo(17.6f, 8f)
            lineTo(19.4f, 8f)
        }
    }

    val TvMonitor: ImageVector by lazy {
        mixedIcon("aurora_tv",
            strokeBlock = {
                rrect(3.4f, 4.8f, 17.2f, 11.4f, 2f)
                moveTo(10.2f, 16.2f)
                lineTo(13.8f, 16.2f)
                lineTo(15f, 19.8f)
                lineTo(9f, 19.8f)
                close()
            },
            fillBlock = {
                moveTo(10.9f, 8.6f)
                lineTo(14.4f, 10.5f)
                lineTo(10.9f, 12.4f)
                close()
            })
    }

    val LibraryLayers: ImageVector by lazy {
        strokeIcon("aurora_library") {
            moveTo(12f, 3.6f)
            lineTo(20.4f, 8f)
            lineTo(12f, 12.4f)
            lineTo(3.6f, 8f)
            close()
            moveTo(4.2f, 12.2f)
            lineTo(12f, 16.3f)
            lineTo(19.8f, 12.2f)
            moveTo(4.2f, 16.3f)
            lineTo(12f, 20.4f)
            lineTo(19.8f, 16.3f)
        }
    }

    val Search: ImageVector by lazy {
        mixedIcon("aurora_search",
            strokeBlock = {
                circle(10.4f, 10.6f, 6.3f)
                moveTo(15.1f, 15.3f)
                lineTo(20.4f, 20.6f)
            },
            fillBlock = { circle(10.4f, 10.6f, 1.35f) })
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("aurora_back") {
            moveTo(14.6f, 4.4f)
            lineTo(7.4f, 12f)
            lineTo(14.6f, 19.6f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("aurora_chevron_right") {
            moveTo(9.4f, 4.4f)
            lineTo(16.6f, 12f)
            lineTo(9.4f, 19.6f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("aurora_chevron_down") {
            moveTo(4.4f, 9.4f)
            lineTo(12f, 16.6f)
            lineTo(19.6f, 9.4f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("aurora_close") {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("aurora_check") {
            moveTo(4.8f, 12.6f)
            lineTo(9.8f, 17.6f)
            lineTo(19.2f, 6.4f)
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("aurora_plus") {
            moveTo(12f, 5f)
            lineTo(12f, 19f)
            moveTo(5f, 12f)
            lineTo(19f, 12f)
        }
    }

    val MoreDots: ImageVector by lazy {
        fillIcon("aurora_more") {
            circle(5.4f, 12f, 1.7f)
            circle(12f, 12f, 1.7f)
            circle(18.6f, 12f, 1.7f)
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("aurora_sliders") {
            moveTo(3.4f, 7f)
            lineTo(20.6f, 7f)
            moveTo(3.4f, 12f)
            lineTo(20.6f, 12f)
            moveTo(3.4f, 17f)
            lineTo(20.6f, 17f)
            circle(15.2f, 7f, 2.3f)
            circle(8.2f, 12f, 2.3f)
            circle(12.8f, 17f, 2.3f)
        }
    }

    // ---- Transport (filled) ----

    val PlayFill: ImageVector by lazy {
        fillIcon("aurora_play") {
            moveTo(8.6f, 4.6f)
            lineTo(19.4f, 12f)
            lineTo(8.6f, 19.4f)
            close()
        }
    }

    val PauseFill: ImageVector by lazy {
        fillIcon("aurora_pause") {
            rrect(7f, 5f, 3.4f, 14f, 1.5f)
            rrect(13.6f, 5f, 3.4f, 14f, 1.5f)
        }
    }

    val NextFill: ImageVector by lazy {
        fillIcon("aurora_next") {
            moveTo(5.8f, 5.4f)
            lineTo(15.6f, 12f)
            lineTo(5.8f, 18.6f)
            close()
            rrect(16.8f, 5.2f, 2.8f, 13.6f, 1.2f)
        }
    }

    val PrevFill: ImageVector by lazy {
        fillIcon("aurora_prev") {
            moveTo(18.2f, 5.4f)
            lineTo(8.4f, 12f)
            lineTo(18.2f, 18.6f)
            close()
            rrect(4.4f, 5.2f, 2.8f, 13.6f, 1.2f)
        }
    }

    // ---- Player chrome ----

    val Shuffle: ImageVector by lazy {
        strokeIcon("aurora_shuffle") {
            moveTo(3f, 6.4f)
            lineTo(8.2f, 6.4f)
            lineTo(16.4f, 15.6f)
            lineTo(20.6f, 15.6f)
            moveTo(17.4f, 12.4f)
            lineTo(20.6f, 15.6f)
            lineTo(17.4f, 18.8f)
            moveTo(3f, 17.6f)
            lineTo(8.2f, 17.6f)
            lineTo(11f, 14.5f)
            moveTo(13.2f, 9.5f)
            lineTo(16.4f, 6.4f)
            lineTo(20.6f, 6.4f)
            moveTo(17.4f, 3.2f)
            lineTo(20.6f, 6.4f)
            lineTo(17.4f, 9.6f)
        }
    }

    val Repeat: ImageVector by lazy {
        strokeIcon("aurora_repeat") {
            moveTo(4.6f, 8.6f)
            lineTo(16.8f, 8.6f)
            moveTo(13.8f, 5.4f)
            lineTo(17f, 8.6f)
            lineTo(13.8f, 11.8f)
            moveTo(19.4f, 15.4f)
            lineTo(7.2f, 15.4f)
            moveTo(10.2f, 12.2f)
            lineTo(7f, 15.4f)
            lineTo(10.2f, 18.6f)
        }
    }

    val Infinity: ImageVector by lazy {
        strokeIcon("aurora_infinity") {
            moveTo(12f, 12f)
            quadTo(9.4f, 5.8f, 5.8f, 8f)
            quadTo(3.4f, 10.4f, 5.8f, 15.4f)
            quadTo(9.4f, 18.2f, 12f, 12f)
            quadTo(14.6f, 5.8f, 18.2f, 8f)
            quadTo(20.6f, 10.4f, 18.2f, 15.4f)
            quadTo(14.6f, 18.2f, 12f, 12f)
        }
    }

    val QueueList: ImageVector by lazy {
        mixedIcon("aurora_queue",
            strokeBlock = {
                moveTo(9f, 6.2f)
                lineTo(20.4f, 6.2f)
                moveTo(9f, 12f)
                lineTo(20.4f, 12f)
                moveTo(9f, 17.8f)
                lineTo(20.4f, 17.8f)
            },
            fillBlock = {
                circle(5.4f, 6.2f, 1.35f)
                circle(5.4f, 12f, 1.35f)
                circle(5.4f, 17.8f, 1.35f)
            })
    }

    val LyricsLines: ImageVector by lazy {
        mixedIcon("aurora_lyrics",
            strokeBlock = {
                moveTo(4f, 6.8f)
                lineTo(20f, 6.8f)
                moveTo(4f, 11.4f)
                lineTo(16.6f, 11.4f)
                moveTo(4f, 16f)
                lineTo(13.4f, 16f)
            },
            fillBlock = { circle(17.8f, 17.6f, 1.7f) })
    }

    val Star: ImageVector by lazy {
        strokeIcon("aurora_star") {
            moveTo(12f, 3.8f)
            lineTo(14.2f, 9.3f)
            lineTo(20.1f, 9.5f)
            lineTo(15.7f, 13.3f)
            lineTo(17.1f, 19f)
            lineTo(12f, 15.8f)
            lineTo(6.9f, 19f)
            lineTo(8.3f, 13.3f)
            lineTo(3.9f, 9.5f)
            lineTo(9.8f, 9.3f)
            close()
        }
    }

    val StarFill: ImageVector by lazy {
        fillIcon("aurora_star_fill") {
            moveTo(12f, 3.8f)
            lineTo(14.2f, 9.3f)
            lineTo(20.1f, 9.5f)
            lineTo(15.7f, 13.3f)
            lineTo(17.1f, 19f)
            lineTo(12f, 15.8f)
            lineTo(6.9f, 19f)
            lineTo(8.3f, 13.3f)
            lineTo(3.9f, 9.5f)
            lineTo(9.8f, 9.3f)
            close()
        }
    }

    val Heart: ImageVector by lazy {
        strokeIcon("aurora_heart") {
            moveTo(12f, 20.1f)
            quadTo(4.2f, 14.8f, 4.2f, 9.8f)
            quadTo(4.2f, 5.6f, 7.9f, 5.6f)
            quadTo(10.4f, 5.6f, 12f, 8.2f)
            quadTo(13.6f, 5.6f, 16.1f, 5.6f)
            quadTo(19.8f, 5.6f, 19.8f, 9.8f)
            quadTo(19.8f, 14.8f, 12f, 20.1f)
            close()
        }
    }

    val HeartFill: ImageVector by lazy {
        fillIcon("aurora_heart_fill") {
            moveTo(12f, 20.1f)
            quadTo(4.2f, 14.8f, 4.2f, 9.8f)
            quadTo(4.2f, 5.6f, 7.9f, 5.6f)
            quadTo(10.4f, 5.6f, 12f, 8.2f)
            quadTo(13.6f, 5.6f, 16.1f, 5.6f)
            quadTo(19.8f, 5.6f, 19.8f, 9.8f)
            quadTo(19.8f, 14.8f, 12f, 20.1f)
            close()
        }
    }

    val DownloadTray: ImageVector by lazy {
        strokeIcon("aurora_download") {
            moveTo(12f, 4f)
            lineTo(12f, 14.2f)
            moveTo(8.2f, 11f)
            lineTo(12f, 14.8f)
            lineTo(15.8f, 11f)
            moveTo(4.4f, 15.2f)
            quadTo(4.4f, 20.2f, 9.4f, 20.2f)
            lineTo(14.6f, 20.2f)
            quadTo(19.6f, 20.2f, 19.6f, 15.2f)
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("aurora_clock") {
            circle(12f, 12f, 8.4f)
            moveTo(12f, 7.6f)
            lineTo(12f, 12f)
            lineTo(15.4f, 13.8f)
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("aurora_history") {
            moveTo(4.6f, 12f)
            quadTo(4.6f, 5.6f, 11.2f, 4.4f)
            quadTo(17.4f, 3.8f, 19.4f, 9.6f)
            quadTo(20.6f, 15.6f, 15.2f, 18.8f)
            quadTo(10.4f, 20.4f, 6.8f, 17f)
            moveTo(4.6f, 8.2f)
            lineTo(4.6f, 12f)
            lineTo(8.4f, 12f)
            moveTo(12f, 8.4f)
            lineTo(12f, 12.2f)
            lineTo(14.8f, 13.6f)
        }
    }

    val MusicNote: ImageVector by lazy {
        mixedIcon("aurora_note",
            strokeBlock = {
                moveTo(11.6f, 17.2f)
                lineTo(11.6f, 4.6f)
                quadTo(15.6f, 5.2f, 18.4f, 7.6f)
                quadTo(18f, 11f, 11.6f, 9.6f)
            },
            fillBlock = {
                moveTo(5.2f, 17.4f)
                arcToRelative(3.3f, 2.5f, 0f, true, true, 6.6f, 0f)
                arcToRelative(3.3f, 2.5f, 0f, true, true, -6.6f, 0f)
                close()
            })
    }

    val MusicOff: ImageVector by lazy {
        mixedIcon("aurora_note_off",
            strokeBlock = {
                moveTo(11.6f, 17.2f)
                lineTo(11.6f, 4.6f)
                quadTo(15.6f, 5.2f, 18.4f, 7.6f)
                quadTo(18f, 11f, 11.6f, 9.6f)
                moveTo(4f, 20f)
                lineTo(20f, 4f)
            },
            fillBlock = {
                moveTo(5.2f, 17.4f)
                arcToRelative(3.3f, 2.5f, 0f, true, true, 6.6f, 0f)
                arcToRelative(3.3f, 2.5f, 0f, true, true, -6.6f, 0f)
                close()
            })
    }

    val Cast: ImageVector by lazy {
        strokeIcon("aurora_cast") {
            rrect(3.4f, 5f, 17.2f, 14f, 2f)
            moveTo(6.4f, 10.6f)
            quadTo(6.4f, 14.4f, 10.2f, 14.4f)
            moveTo(6.4f, 7.6f)
            quadTo(6.4f, 17.4f, 16.2f, 17.4f)
        }
    }

    val Volume: ImageVector by lazy {
        strokeIcon("aurora_volume") {
            moveTo(4f, 9.4f)
            lineTo(8f, 9.4f)
            lineTo(13f, 5f)
            lineTo(13f, 19f)
            lineTo(8f, 14.6f)
            lineTo(4f, 14.6f)
            close()
            moveTo(16f, 9.6f)
            quadTo(18.2f, 12f, 16f, 14.4f)
            moveTo(18.4f, 7.4f)
            quadTo(21f, 12f, 18.4f, 16.6f)
        }
    }

    val VolumeOff: ImageVector by lazy {
        mixedIcon("aurora_volume_off",
            strokeBlock = {
                moveTo(4f, 9.4f)
                lineTo(8f, 9.4f)
                lineTo(13f, 5f)
                lineTo(13f, 19f)
                lineTo(8f, 14.6f)
                lineTo(4f, 14.6f)
                close()
            },
            fillBlock = {
                // The slash as a filled diagonal lozenge, so it reads at 18dp.
                moveTo(15.6f, 15.8f)
                lineTo(20.4f, 8.2f)
                lineTo(21.6f, 9f)
                lineTo(16.8f, 16.6f)
                close()
            })
    }

    // ---- Settings & menus ----

    val Puzzle: ImageVector by lazy {
        strokeIcon("aurora_puzzle") {
            rrect(4.4f, 9.4f, 9.4f, 9.4f, 1.8f)
            rrect(10.2f, 4.6f, 9.4f, 9.4f, 1.8f)
        }
    }

    val Person: ImageVector by lazy {
        strokeIcon("aurora_person") {
            circle(12f, 8.2f, 3.7f)
            moveTo(5.2f, 20f)
            quadTo(12f, 14.6f, 18.8f, 20f)
        }
    }

    val AccountCircle: ImageVector by lazy {
        mixedIcon("aurora_account",
            strokeBlock = {
                circle(12f, 12f, 8.6f)
                moveTo(8.4f, 16.9f)
                quadTo(12f, 13.7f, 15.6f, 16.9f)
            },
            fillBlock = { circle(12f, 9.6f, 1.9f) })
    }

    val GroupPeople: ImageVector by lazy {
        strokeIcon("aurora_group") {
            circle(9.4f, 9.4f, 3.3f)
            moveTo(3.2f, 19.8f)
            quadTo(9.4f, 14.8f, 15.6f, 19.8f)
            circle(17.4f, 10.4f, 2.5f)
            moveTo(16.4f, 15.4f)
            quadTo(19.2f, 16.2f, 20.8f, 19.4f)
        }
    }

    val Wifi: ImageVector by lazy {
        mixedIcon("aurora_wifi",
            strokeBlock = {
                moveTo(7.8f, 13.6f)
                quadTo(12f, 10.2f, 16.2f, 13.6f)
                moveTo(5.2f, 10.6f)
                quadTo(12f, 5.4f, 18.8f, 10.6f)
                moveTo(2.8f, 7.6f)
                quadTo(12f, 0.8f, 21.2f, 7.6f)
            },
            fillBlock = { circle(12f, 17.3f, 1.4f) })
    }

    val SignalBars: ImageVector by lazy {
        fillIcon("aurora_signal") {
            rrect(4.2f, 15.4f, 2.6f, 4.2f, 0.9f)
            rrect(8.8f, 12.2f, 2.6f, 7.4f, 0.9f)
            rrect(13.4f, 9f, 2.6f, 10.6f, 0.9f)
            rrect(18f, 5.8f, 2.6f, 13.8f, 0.9f)
        }
    }

    val HalfCircle: ImageVector by lazy {
        mixedIcon("aurora_appearance",
            strokeBlock = { circle(12f, 12f, 8.4f) },
            fillBlock = {
                moveTo(12f, 3.6f)
                arcToRelative(8.4f, 8.4f, 0f, true, true, 0f, 16.8f)
                close()
            })
    }

    val Gauge: ImageVector by lazy {
        mixedIcon("aurora_gauge",
            strokeBlock = {
                moveTo(4f, 16.4f)
                arcToRelative(8f, 8f, 0f, true, true, 16f, 0f)
                moveTo(12f, 16.4f)
                lineTo(16.4f, 9.8f)
            },
            fillBlock = { circle(12f, 16.4f, 1.35f) })
    }

    val LibraryMusic: ImageVector by lazy {
        mixedIcon("aurora_library_music",
            strokeBlock = {
                moveTo(11f, 3.8f)
                lineTo(18.6f, 7.8f)
                lineTo(11f, 11.8f)
                lineTo(3.4f, 7.8f)
                close()
                moveTo(4f, 12.4f)
                lineTo(11f, 16.1f)
                lineTo(18f, 12.6f)
                moveTo(4f, 16.6f)
                lineTo(11f, 20.3f)
                lineTo(18f, 16.8f)
            },
            fillBlock = { circle(17.8f, 17.4f, 1.5f) })
    }

    val Database: ImageVector by lazy {
        strokeIcon("aurora_database") {
            moveTo(4.6f, 6f)
            quadTo(12f, 9.2f, 19.4f, 6f)
            lineTo(19.4f, 17.6f)
            quadTo(12f, 20.8f, 4.6f, 17.6f)
            close()
            moveTo(4.6f, 11.8f)
            quadTo(12f, 15f, 19.4f, 11.8f)
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("aurora_shield") {
            moveTo(12f, 3.4f)
            lineTo(19f, 5.8f)
            lineTo(19f, 11f)
            quadTo(19f, 17.4f, 12f, 20.6f)
            quadTo(5f, 17.4f, 5f, 11f)
            lineTo(5f, 5.8f)
            close()
            moveTo(9f, 11.8f)
            lineTo(11.2f, 14f)
            lineTo(15.2f, 9.6f)
        }
    }

    val GridDots: ImageVector by lazy {
        fillIcon("aurora_grid") {
            rrect(4.6f, 4.6f, 5f, 5f, 1.4f)
            rrect(14.4f, 4.6f, 5f, 5f, 1.4f)
            rrect(4.6f, 14.4f, 5f, 5f, 1.4f)
            rrect(14.4f, 14.4f, 5f, 5f, 1.4f)
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("aurora_globe") {
            circle(12f, 12f, 8.4f)
            moveTo(3.6f, 12f)
            lineTo(20.4f, 12f)
            moveTo(12f, 3.6f)
            quadTo(15.4f, 12f, 12f, 20.4f)
            quadTo(8.6f, 12f, 12f, 3.6f)
        }
    }

    val TypeAa: ImageVector by lazy {
        strokeIcon("aurora_font") {
            moveTo(5.6f, 19.4f)
            lineTo(9.8f, 5.6f)
            lineTo(14f, 19.4f)
            moveTo(7.4f, 14.2f)
            lineTo(12.2f, 14.2f)
            circle(17.2f, 15.6f, 2.7f)
            moveTo(19.9f, 12.9f)
            lineTo(19.9f, 18.3f)
        }
    }

    val ImageMountains: ImageVector by lazy {
        mixedIcon("aurora_image",
            strokeBlock = {
                rrect(3.4f, 5f, 17.2f, 14.4f, 2f)
                moveTo(4.2f, 18.4f)
                lineTo(9.2f, 11.8f)
                lineTo(13f, 15.2f)
                lineTo(15.8f, 12.4f)
                lineTo(19.8f, 18.4f)
            },
            fillBlock = { circle(8.1f, 9f, 1.5f) })
    }

    val Droplet: ImageVector by lazy {
        mixedIcon("aurora_droplet",
            strokeBlock = {
                moveTo(12f, 3.6f)
                quadTo(18.6f, 11.4f, 18.6f, 14.6f)
                quadTo(18.6f, 20.2f, 12f, 20.2f)
                quadTo(5.4f, 20.2f, 5.4f, 14.6f)
                quadTo(5.4f, 11.4f, 12f, 3.6f)
                close()
            },
            fillBlock = { circle(9.6f, 15.4f, 1.3f) })
    }

    val DropletHalf: ImageVector by lazy {
        mixedIcon("aurora_droplet_half",
            strokeBlock = {
                moveTo(12f, 3.6f)
                quadTo(18.6f, 11.4f, 18.6f, 14.6f)
                quadTo(18.6f, 20.2f, 12f, 20.2f)
                quadTo(5.4f, 20.2f, 5.4f, 14.6f)
                quadTo(5.4f, 11.4f, 12f, 3.6f)
                close()
            },
            fillBlock = {
                moveTo(12f, 3.6f)
                quadTo(18.6f, 11.4f, 18.6f, 14.6f)
                quadTo(18.6f, 20.2f, 12f, 20.2f)
                close()
            })
    }

    val PlayCircle: ImageVector by lazy {
        mixedIcon("aurora_play_circle",
            strokeBlock = { circle(12f, 12f, 8.4f) },
            fillBlock = {
                moveTo(10.4f, 8.8f)
                lineTo(15.8f, 12f)
                lineTo(10.4f, 15.2f)
                close()
            })
    }

    val Sun: ImageVector by lazy {
        strokeIcon("aurora_sun") {
            circle(12f, 12f, 3.9f)
            moveTo(12f, 2.8f)
            lineTo(12f, 5.2f)
            moveTo(12f, 18.8f)
            lineTo(12f, 21.2f)
            moveTo(2.8f, 12f)
            lineTo(5.2f, 12f)
            moveTo(18.8f, 12f)
            lineTo(21.2f, 12f)
            moveTo(5.5f, 5.5f)
            lineTo(7.2f, 7.2f)
            moveTo(16.8f, 16.8f)
            lineTo(18.5f, 18.5f)
            moveTo(18.5f, 5.5f)
            lineTo(16.8f, 7.2f)
            moveTo(7.2f, 16.8f)
            lineTo(5.5f, 18.5f)
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("aurora_moon") {
            moveTo(19.2f, 15.2f)
            quadTo(12.4f, 20.4f, 6.8f, 14.6f)
            quadTo(3.2f, 9.2f, 7.4f, 4.8f)
            quadTo(13.2f, 2.6f, 16.8f, 5.4f)
            quadTo(11.4f, 8.4f, 12.6f, 12.6f)
            quadTo(13.6f, 16.8f, 19.2f, 15.2f)
            close()
        }
    }

    val Folder: ImageVector by lazy {
        strokeIcon("aurora_folder") {
            moveTo(3.6f, 7.2f)
            lineTo(9.6f, 7.2f)
            lineTo(11.8f, 9.8f)
            lineTo(20.4f, 9.8f)
            quadTo(20.6f, 9.8f, 20.6f, 10.8f)
            lineTo(20.6f, 18.6f)
            quadTo(20.6f, 20.2f, 19f, 20.2f)
            lineTo(5f, 20.2f)
            quadTo(3.6f, 20.2f, 3.6f, 18.8f)
            close()
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("aurora_trash") {
            moveTo(4f, 6.6f)
            lineTo(20f, 6.6f)
            moveTo(9.4f, 6.6f)
            lineTo(10.2f, 4.2f)
            lineTo(13.8f, 4.2f)
            lineTo(14.6f, 6.6f)
            moveTo(6.2f, 6.6f)
            lineTo(17.8f, 6.6f)
            lineTo(17.1f, 19.2f)
            quadTo(17.1f, 20.2f, 16.1f, 20.2f)
            lineTo(7.9f, 20.2f)
            quadTo(6.9f, 20.2f, 6.9f, 19.2f)
            close()
            moveTo(9.9f, 10.6f)
            lineTo(10.2f, 16.8f)
            moveTo(14.1f, 10.6f)
            lineTo(13.8f, 16.8f)
        }
    }

    val Waves: ImageVector by lazy {
        strokeIcon("aurora_waves") {
            moveTo(2.8f, 9.2f)
            quadTo(7.4f, 5.2f, 12f, 9.2f)
            quadTo(16.6f, 13.2f, 21.2f, 9.2f)
            moveTo(2.8f, 15.2f)
            quadTo(7.4f, 11.2f, 12f, 15.2f)
            quadTo(16.6f, 19.2f, 21.2f, 15.2f)
        }
    }

    val Waveform: ImageVector by lazy {
        fillIcon("aurora_waveform") {
            rrect(3.4f, 10f, 2.4f, 4.6f, 1.2f)
            rrect(7.4f, 7f, 2.4f, 10.6f, 1.2f)
            rrect(11.4f, 4.6f, 2.4f, 15f, 1.2f)
            rrect(15.4f, 8.2f, 2.4f, 8.2f, 1.2f)
            rrect(19.4f, 10.8f, 2.4f, 3f, 1.2f)
        }
    }

    val Mic: ImageVector by lazy {
        strokeIcon("aurora_mic") {
            rrect(9.4f, 3.4f, 5.2f, 8.8f, 2.6f)
            moveTo(6.4f, 10.8f)
            quadTo(6.4f, 16.6f, 12f, 16.6f)
            quadTo(17.6f, 16.6f, 17.6f, 10.8f)
            moveTo(12f, 16.6f)
            lineTo(12f, 19.4f)
            moveTo(8.6f, 19.4f)
            lineTo(15.4f, 19.4f)
        }
    }

    val VideoCamera: ImageVector by lazy {
        strokeIcon("aurora_video") {
            rrect(3f, 7.6f, 11.2f, 8.8f, 1.8f)
            moveTo(14.2f, 10.2f)
            lineTo(20.6f, 6.6f)
            lineTo(20.6f, 17.4f)
            lineTo(14.2f, 13.8f)
        }
    }

    val PlaylistList: ImageVector by lazy {
        mixedIcon("aurora_playlist",
            strokeBlock = {
                moveTo(11f, 6.4f)
                lineTo(20.4f, 6.4f)
                moveTo(11f, 12f)
                lineTo(20.4f, 12f)
                moveTo(11f, 17.6f)
                lineTo(20.4f, 17.6f)
            },
            fillBlock = {
                moveTo(4.2f, 4.4f)
                arcToRelative(2.6f, 2f, 0f, true, true, 5.2f, 0f)
                arcToRelative(2.6f, 2f, 0f, true, true, -5.2f, 0f)
                close()
                moveTo(9f, 17.6f)
                lineTo(9f, 10.4f)
                quadTo(12.2f, 10.8f, 14.2f, 12.4f)
                quadTo(13.8f, 15f, 9f, 14.2f)
                close()
                circle(6.8f, 17.6f, 1.5f)
            })
    }

    val Sparkle: ImageVector by lazy {
        fillIcon("aurora_sparkle") {
            moveTo(11.4f, 3.4f)
            quadTo(12.7f, 9.3f, 18.6f, 10.6f)
            quadTo(12.7f, 11.9f, 11.4f, 17.8f)
            quadTo(10.1f, 11.9f, 4.2f, 10.6f)
            quadTo(10.1f, 9.3f, 11.4f, 3.4f)
            close()
            circle(18.2f, 16.8f, 1.5f)
        }
    }

    val ChartBars: ImageVector by lazy {
        fillIcon("aurora_bars") {
            rrect(4.8f, 13.2f, 3.2f, 6.4f, 1.2f)
            rrect(10.4f, 9.2f, 3.2f, 10.4f, 1.2f)
            rrect(16f, 5.2f, 3.2f, 14.4f, 1.2f)
        }
    }

    val ChartLine: ImageVector by lazy {
        strokeIcon("aurora_chart_line") {
            moveTo(3.8f, 17.4f)
            lineTo(9f, 12.2f)
            lineTo(13f, 14.6f)
            lineTo(20.2f, 6.6f)
            moveTo(16.4f, 6.4f)
            lineTo(20.2f, 6.6f)
            lineTo(19.9f, 10.4f)
        }
    }

    val Lock: ImageVector by lazy {
        mixedIcon("aurora_lock",
            strokeBlock = {
                rrect(5.4f, 10.6f, 13.2f, 9.4f, 1.8f)
                moveTo(8.6f, 10.6f)
                lineTo(8.6f, 8f)
                quadTo(8.6f, 4f, 12f, 4f)
                quadTo(15.4f, 4f, 15.4f, 8f)
                lineTo(15.4f, 10.6f)
            },
            fillBlock = { circle(12f, 15.3f, 1.5f) })
    }

    val Key: ImageVector by lazy {
        strokeIcon("aurora_key") {
            circle(8f, 15.6f, 4.6f)
            moveTo(11.3f, 12.3f)
            lineTo(19.2f, 4.4f)
            moveTo(15f, 8.6f)
            lineTo(17.6f, 11.2f)
            moveTo(12.8f, 10.8f)
            lineTo(14.8f, 12.8f)
        }
    }

    val Tag: ImageVector by lazy {
        mixedIcon("aurora_tag",
            strokeBlock = {
                moveTo(4.2f, 4.2f)
                lineTo(11.6f, 4.2f)
                lineTo(19.8f, 12.4f)
                lineTo(12.4f, 19.8f)
                lineTo(4.2f, 11.6f)
                close()
            },
            fillBlock = { circle(8.2f, 8.2f, 1.35f) })
    }

    val Cloud: ImageVector by lazy {
        strokeIcon("aurora_cloud") {
            moveTo(6.6f, 18.6f)
            quadTo(3.4f, 18.6f, 3.4f, 15.2f)
            quadTo(3.4f, 12.4f, 6.2f, 11.6f)
            quadTo(7.4f, 7.4f, 12f, 7.4f)
            quadTo(16.6f, 7.4f, 17.8f, 11.4f)
            quadTo(20.6f, 12f, 20.6f, 15.2f)
            quadTo(20.6f, 18.6f, 17.4f, 18.6f)
            close()
        }
    }

    val CloudUpload: ImageVector by lazy {
        strokeIcon("aurora_cloud_upload") {
            moveTo(6.6f, 18.8f)
            quadTo(3.4f, 18.8f, 3.4f, 15.4f)
            quadTo(3.4f, 12.6f, 6.2f, 11.8f)
            quadTo(7.4f, 7.6f, 12f, 7.6f)
            quadTo(16.6f, 7.6f, 17.8f, 11.6f)
            quadTo(20.6f, 12.2f, 20.6f, 15.4f)
            quadTo(20.6f, 16.6f, 19.6f, 17.6f)
            moveTo(12f, 18.8f)
            lineTo(12f, 12.4f)
            moveTo(9.6f, 14.6f)
            lineTo(12f, 12.2f)
            lineTo(14.4f, 14.6f)
        }
    }

    val CloudOff: ImageVector by lazy {
        strokeIcon("aurora_cloud_off") {
            moveTo(8.2f, 7.8f)
            quadTo(9.8f, 6.4f, 12f, 6.4f)
            quadTo(16.6f, 6.4f, 17.8f, 10.4f)
            quadTo(20.6f, 11f, 20.6f, 14.2f)
            quadTo(20.6f, 17.6f, 17.4f, 17.6f)
            lineTo(11f, 17.6f)
            moveTo(4.6f, 17.6f)
            quadTo(3.6f, 17.6f, 3.6f, 16f)
            quadTo(3.6f, 13.4f, 6f, 12.4f)
            moveTo(4f, 4f)
            lineTo(20f, 20f)
        }
    }

    val FileArrow: ImageVector by lazy {
        strokeIcon("aurora_file_arrow") {
            moveTo(7f, 3.6f)
            lineTo(15.4f, 3.6f)
            lineTo(19f, 7.2f)
            lineTo(19f, 19.2f)
            quadTo(19f, 20.4f, 17.8f, 20.4f)
            lineTo(7f, 20.4f)
            quadTo(5.8f, 20.4f, 5.8f, 19.2f)
            lineTo(5.8f, 4.8f)
            quadTo(5.8f, 3.6f, 7f, 3.6f)
            close()
            moveTo(12f, 8.4f)
            lineTo(12f, 15.6f)
            moveTo(9.4f, 13.2f)
            lineTo(12f, 15.8f)
            lineTo(14.6f, 13.2f)
        }
    }

    val FileUp: ImageVector by lazy {
        strokeIcon("aurora_file_up") {
            moveTo(7f, 3.6f)
            lineTo(15.4f, 3.6f)
            lineTo(19f, 7.2f)
            lineTo(19f, 19.2f)
            quadTo(19f, 20.4f, 17.8f, 20.4f)
            lineTo(7f, 20.4f)
            quadTo(5.8f, 20.4f, 5.8f, 19.2f)
            lineTo(5.8f, 4.8f)
            quadTo(5.8f, 3.6f, 7f, 3.6f)
            close()
            moveTo(12f, 15.6f)
            lineTo(12f, 8.4f)
            moveTo(9.4f, 10.8f)
            lineTo(12f, 8.2f)
            lineTo(14.6f, 10.8f)
        }
    }

    val DocCopy: ImageVector by lazy {
        strokeIcon("aurora_doc_copy") {
            rrect(8.6f, 8.6f, 10.8f, 11.8f, 1.8f)
            moveTo(15.4f, 8.6f)
            lineTo(15.4f, 5.4f)
            quadTo(15.4f, 3.6f, 13.6f, 3.6f)
            lineTo(6.4f, 3.6f)
            quadTo(4.6f, 3.6f, 4.6f, 5.4f)
            lineTo(4.6f, 18.6f)
            quadTo(4.6f, 20.4f, 6.4f, 20.4f)
            lineTo(8.6f, 20.4f)
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("aurora_refresh") {
            moveTo(19.4f, 12f)
            quadTo(19.4f, 5.6f, 13f, 4.6f)
            quadTo(7.4f, 4f, 5f, 9.2f)
            moveTo(5f, 4.6f)
            lineTo(5.2f, 9.4f)
            lineTo(10f, 9.2f)
            moveTo(4.6f, 12f)
            quadTo(4.6f, 18.4f, 11f, 19.4f)
            quadTo(16.6f, 20f, 19f, 14.8f)
            moveTo(19f, 19.4f)
            lineTo(18.8f, 14.6f)
            lineTo(14f, 14.8f)
        }
    }

    val Warning: ImageVector by lazy {
        mixedIcon("aurora_warning",
            strokeBlock = {
                moveTo(12f, 4f)
                lineTo(20.6f, 19.4f)
                quadTo(20.8f, 20.4f, 19.8f, 20.4f)
                lineTo(4.2f, 20.4f)
                quadTo(3.2f, 20.4f, 3.4f, 19.4f)
                close()
            },
            fillBlock = { circle(12f, 17.2f, 1.15f) })
    }

    val Info: ImageVector by lazy {
        mixedIcon("aurora_info",
            strokeBlock = {
                circle(12f, 12f, 8.6f)
                moveTo(12f, 11f)
                lineTo(12f, 16.4f)
            },
            fillBlock = { circle(12f, 8.2f, 1.3f) })
    }

    val ErrorCircle: ImageVector by lazy {
        mixedIcon("aurora_error",
            strokeBlock = {
                circle(12f, 12f, 8.6f)
                moveTo(12f, 7.4f)
                lineTo(12f, 12.8f)
            },
            fillBlock = { circle(12f, 15.9f, 1.3f) })
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("aurora_eye_off") {
            moveTo(3f, 12f)
            quadTo(12f, 4.4f, 21f, 12f)
            quadTo(12f, 19.6f, 3f, 12f)
            close()
            moveTo(5f, 5f)
            lineTo(19f, 19f)
        }
    }

    val Headphones: ImageVector by lazy {
        strokeIcon("aurora_headphones") {
            moveTo(5.2f, 17.6f)
            lineTo(5.2f, 11.6f)
            quadTo(5.2f, 4.4f, 12f, 4.4f)
            quadTo(18.8f, 4.4f, 18.8f, 11.6f)
            lineTo(18.8f, 17.6f)
            rrect(3.6f, 12.8f, 3.6f, 5.6f, 1.6f)
            rrect(16.8f, 12.8f, 3.6f, 5.6f, 1.6f)
        }
    }

    val BatteryBolt: ImageVector by lazy {
        mixedIcon("aurora_battery",
            strokeBlock = {
                rrect(2.6f, 8.2f, 16.8f, 7.6f, 2f)
                moveTo(21.4f, 10.4f)
                lineTo(21.4f, 13.6f)
            },
            fillBlock = {
                moveTo(12.4f, 9.6f)
                lineTo(9.8f, 12.6f)
                lineTo(11.6f, 12.6f)
                lineTo(10.8f, 14.8f)
                lineTo(13.6f, 11.6f)
                lineTo(11.7f, 11.6f)
                close()
            })
    }

    val Pencil: ImageVector by lazy {
        strokeIcon("aurora_pencil") {
            moveTo(4.6f, 19.6f)
            lineTo(5.8f, 14.4f)
            lineTo(15.6f, 4.6f)
            quadTo(16.2f, 4f, 16.9f, 4.6f)
            lineTo(19.4f, 7.2f)
            quadTo(19.9f, 7.8f, 19.3f, 8.4f)
            lineTo(9.6f, 18.2f)
            close()
            moveTo(5.8f, 14.4f)
            lineTo(9.6f, 18.2f)
        }
    }

    val ShareNodes: ImageVector by lazy {
        strokeIcon("aurora_share") {
            circle(6.2f, 12f, 2.7f)
            circle(17.8f, 5.8f, 2.7f)
            circle(17.8f, 18.2f, 2.7f)
            moveTo(8.6f, 10.8f)
            lineTo(15.4f, 7.2f)
            moveTo(8.6f, 13.2f)
            lineTo(15.4f, 16.8f)
        }
    }

    val LoginArrow: ImageVector by lazy {
        strokeIcon("aurora_login") {
            circle(12f, 12f, 8.4f)
            moveTo(7f, 12f)
            lineTo(16f, 12f)
            moveTo(12.6f, 8.6f)
            lineTo(16f, 12f)
            lineTo(12.6f, 15.4f)
        }
    }

    val LogoutDoor: ImageVector by lazy {
        strokeIcon("aurora_logout") {
            moveTo(4f, 5.2f)
            quadTo(4f, 4f, 5.2f, 4f)
            lineTo(10.6f, 4f)
            moveTo(4f, 19f)
            quadTo(4f, 20.2f, 5.2f, 20.2f)
            lineTo(10.6f, 20.2f)
            moveTo(20.4f, 12f)
            lineTo(10.6f, 12f)
            moveTo(14f, 8.4f)
            lineTo(20.4f, 12f)
            lineTo(14f, 15.6f)
        }
    }

    val Pin: ImageVector by lazy {
        mixedIcon("aurora_pin",
            strokeBlock = {
                moveTo(12f, 20.8f)
                quadTo(5.8f, 13.4f, 5.8f, 9.4f)
                quadTo(5.8f, 3.6f, 12f, 3.6f)
                quadTo(18.2f, 3.6f, 18.2f, 9.4f)
                quadTo(18.2f, 13.4f, 12f, 20.8f)
                close()
            },
            fillBlock = { circle(12f, 9.6f, 2.1f) })
    }

    val Bug: ImageVector by lazy {
        strokeIcon("aurora_bug") {
            circle(12f, 13.8f, 6f)
            moveTo(9.4f, 8.6f)
            quadTo(12f, 6.2f, 14.6f, 8.6f)
            moveTo(12f, 7.8f)
            lineTo(12f, 19.8f)
            moveTo(6.4f, 11f)
            lineTo(3.8f, 9.4f)
            moveTo(6.2f, 15.4f)
            lineTo(3.6f, 15.8f)
            moveTo(17.6f, 11f)
            lineTo(20.2f, 9.4f)
            moveTo(17.8f, 15.4f)
            lineTo(20.4f, 15.8f)
            moveTo(10f, 7.2f)
            lineTo(8.4f, 4.6f)
            moveTo(14f, 7.2f)
            lineTo(15.6f, 4.6f)
        }
    }

    val SleepMoon: ImageVector by lazy {
        mixedIcon("aurora_sleep",
            strokeBlock = {
                moveTo(15.8f, 14.6f)
                quadTo(9.4f, 18.8f, 5.6f, 12.8f)
                quadTo(3.6f, 8.6f, 7.4f, 5f)
                quadTo(11.4f, 3.6f, 13.8f, 5.6f)
                quadTo(9.8f, 8.2f, 10.6f, 11.8f)
                quadTo(11.4f, 15.2f, 15.8f, 14.6f)
                close()
            },
            fillBlock = {
                circle(17.4f, 5.4f, 1.1f)
                circle(19.6f, 8f, 0.85f)
            })
    }

    val Stopwatch: ImageVector by lazy {
        strokeIcon("aurora_stopwatch") {
            rrect(9.4f, 2.6f, 5.2f, 2.6f, 1f)
            moveTo(12f, 5.2f)
            lineTo(12f, 7.4f)
            circle(12f, 14.4f, 6.8f)
            moveTo(12f, 10.8f)
            lineTo(12f, 14.4f)
            lineTo(14.6f, 15.8f)
        }
    }

    val Fullscreen: ImageVector by lazy {
        strokeIcon("aurora_fullscreen") {
            moveTo(4f, 9.6f)
            lineTo(4f, 4.6f)
            quadTo(4f, 4f, 4.6f, 4f)
            lineTo(9.6f, 4f)
            moveTo(14.4f, 4f)
            lineTo(19.4f, 4f)
            quadTo(20f, 4f, 20f, 4.6f)
            lineTo(20f, 9.6f)
            moveTo(20f, 14.4f)
            lineTo(20f, 19.4f)
            quadTo(20f, 20f, 19.4f, 20f)
            lineTo(14.4f, 20f)
            moveTo(9.6f, 20f)
            lineTo(4.6f, 20f)
            quadTo(4f, 20f, 4f, 19.4f)
            lineTo(4f, 14.4f)
        }
    }

    val DragHandle: ImageVector by lazy {
        mixedIcon("aurora_drag",
            strokeBlock = {
                moveTo(5.4f, 9.4f)
                lineTo(18.6f, 9.4f)
                moveTo(5.4f, 14.6f)
                lineTo(18.6f, 14.6f)
            },
            fillBlock = {
                circle(5.4f, 9.4f, 1.15f)
                circle(18.6f, 9.4f, 1.15f)
                circle(5.4f, 14.6f, 1.15f)
                circle(18.6f, 14.6f, 1.15f)
            })
    }

    val AppsGrid: ImageVector by lazy {
        strokeIcon("aurora_apps") {
            rrect(4.4f, 4.4f, 6.6f, 6.6f, 1.6f)
            rrect(13f, 4.4f, 6.6f, 6.6f, 1.6f)
            rrect(4.4f, 13f, 6.6f, 6.6f, 1.6f)
            rrect(13f, 13f, 6.6f, 6.6f, 1.6f)
        }
    }

    val Phone: ImageVector by lazy {
        strokeIcon("aurora_phone") {
            rrect(7f, 3.4f, 10f, 17.2f, 2.2f)
            moveTo(10.6f, 17.6f)
            lineTo(13.4f, 17.6f)
        }
    }

    val Watch: ImageVector by lazy {
        strokeIcon("aurora_watch") {
            rrect(8f, 6.8f, 8f, 10.4f, 2.6f)
            moveTo(10f, 6.8f)
            lineTo(10f, 3.4f)
            lineTo(14f, 3.4f)
            lineTo(14f, 6.8f)
            moveTo(10f, 17.2f)
            lineTo(10f, 20.6f)
            lineTo(14f, 20.6f)
            lineTo(14f, 17.2f)
        }
    }

    val UsbCable: ImageVector by lazy {
        strokeIcon("aurora_usb") {
            rrect(9.2f, 3.2f, 5.6f, 4.8f, 1.4f)
            moveTo(12f, 8f)
            lineTo(12f, 12.6f)
            quadTo(12f, 16.4f, 15.8f, 16.4f)
            lineTo(19.4f, 16.4f)
            lineTo(19.4f, 18.8f)
            lineTo(21.2f, 18.8f)
        }
    }

    val DnsServer: ImageVector by lazy {
        mixedIcon("aurora_dns",
            strokeBlock = {
                rrect(3.6f, 4.4f, 16.8f, 6.2f, 1.8f)
                rrect(3.6f, 13.4f, 16.8f, 6.2f, 1.8f)
            },
            fillBlock = {
                circle(6.8f, 7.5f, 1.1f)
                circle(6.8f, 16.5f, 1.1f)
            })
    }

    val Filter: ImageVector by lazy {
        strokeIcon("aurora_filter") {
            moveTo(3.8f, 5f)
            lineTo(20.2f, 5f)
            lineTo(14.2f, 12.2f)
            lineTo(14.2f, 19f)
            lineTo(9.8f, 19f)
            lineTo(9.8f, 12.2f)
            close()
        }
    }

    val HandTap: ImageVector by lazy {
        mixedIcon("aurora_tap",
            strokeBlock = { circle(12f, 12f, 4.6f) },
            fillBlock = { circle(12f, 12f, 1.6f) })
    }

    val AlbumStack: ImageVector by lazy {
        strokeIcon("aurora_album") {
            rrect(5.4f, 5.4f, 12.6f, 12.6f, 1.8f)
            moveTo(8.4f, 5.4f)
            lineTo(8.4f, 3.8f)
            quadTo(8.4f, 3.4f, 8.8f, 3.4f)
            lineTo(18.4f, 3.4f)
            quadTo(20.6f, 3.4f, 20.6f, 5.6f)
            lineTo(20.6f, 17.4f)
            quadTo(20.6f, 19.6f, 18.4f, 19.6f)
            lineTo(18f, 19.6f)
        }
    }

    val RecordDot: ImageVector by lazy {
        mixedIcon("aurora_record",
            strokeBlock = { circle(12f, 12f, 8.4f) },
            fillBlock = { circle(12f, 12f, 3.2f) })
    }

    val TextLines: ImageVector by lazy {
        mixedIcon("aurora_text_lines",
            strokeBlock = {
                moveTo(9f, 6.4f)
                lineTo(20.2f, 6.4f)
                moveTo(9f, 12f)
                lineTo(20.2f, 12f)
                moveTo(9f, 17.6f)
                lineTo(17f, 17.6f)
            },
            fillBlock = {
                circle(5.4f, 6.4f, 1.35f)
                circle(5.4f, 12f, 1.35f)
                circle(5.4f, 17.6f, 1.35f)
            })
    }

    val ReorderArrows: ImageVector by lazy {
        strokeIcon("aurora_reorder") {
            moveTo(8.4f, 4.6f)
            lineTo(4.6f, 8.4f)
            lineTo(8.4f, 12.2f)
            moveTo(4.8f, 8.4f)
            lineTo(19.4f, 8.4f)
            moveTo(15.6f, 11.8f)
            lineTo(19.4f, 15.6f)
            lineTo(15.6f, 19.4f)
            moveTo(19.2f, 15.6f)
            lineTo(4.6f, 15.6f)
        }
    }

    val UndoArrow: ImageVector by lazy {
        strokeIcon("aurora_undo") {
            moveTo(9.4f, 5.4f)
            lineTo(5f, 9.8f)
            lineTo(9.4f, 14.2f)
            moveTo(5.2f, 9.8f)
            lineTo(16.4f, 9.8f)
            quadTo(20.4f, 9.8f, 20.4f, 13.8f)
            quadTo(20.4f, 17.8f, 16.4f, 17.8f)
            lineTo(11f, 17.8f)
        }
    }

    val UploadTray: ImageVector by lazy {
        strokeIcon("aurora_upload") {
            moveTo(12f, 20f)
            lineTo(12f, 9.8f)
            moveTo(8.2f, 13f)
            lineTo(12f, 9.2f)
            lineTo(15.8f, 13f)
            moveTo(4.4f, 15.2f)
            quadTo(4.4f, 20.2f, 9.4f, 20.2f)
            lineTo(14.6f, 20.2f)
            quadTo(19.6f, 20.2f, 19.6f, 15.2f)
        }
    }

    val DownloadedCheck: ImageVector by lazy {
        mixedIcon("aurora_downloaded",
            strokeBlock = { circle(12f, 12f, 8.4f) },
            fillBlock = {
                moveTo(8.4f, 12.2f)
                lineTo(11f, 14.8f)
                lineTo(15.8f, 9.6f)
                close()
            })
    }

    val PlayNextTick: ImageVector by lazy {
        strokeIcon("aurora_play_next") {
            moveTo(4f, 6.4f)
            lineTo(14.4f, 6.4f)
            moveTo(4f, 12f)
            lineTo(11f, 12f)
            moveTo(10.6f, 15.2f)
            lineTo(14f, 18.6f)
            lineTo(20.4f, 12f)
            moveTo(17.6f, 12f)
            lineTo(20.4f, 12f)
        }
    }

    val PlayLastTick: ImageVector by lazy {
        strokeIcon("aurora_play_last") {
            moveTo(4f, 6.4f)
            lineTo(14.4f, 6.4f)
            moveTo(4f, 12f)
            lineTo(11f, 12f)
            moveTo(17.6f, 12f)
            lineTo(20.4f, 12f)
            moveTo(10.6f, 8.8f)
            lineTo(14f, 12f)
            lineTo(10.6f, 15.2f)
        }
    }

    val RadioWaves: ImageVector by lazy {
        mixedIcon("aurora_radio_waves",
            strokeBlock = {
                moveTo(5.6f, 8.8f)
                quadTo(3.2f, 12f, 5.6f, 15.2f)
                moveTo(18.4f, 8.8f)
                quadTo(20.8f, 12f, 18.4f, 15.2f)
            },
            fillBlock = { circle(12f, 12f, 2.1f) })
    }
}
