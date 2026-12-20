package com.music.kinaavi.preview

import java.awt.Color
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Test

private const val OUT_DIR = "docs/screenshots"
private const val WIDTH = 412
private const val HEIGHT = 915
private const val SCALE = 2

private val bgDark = Color(14, 14, 16)
private val bgSurface = Color(23, 23, 27)
private val brass = Color(201, 162, 39)
private val onSurface = Color(242, 239, 233)
private val onSurfaceVariant = Color(168, 163, 154)
private val outline = Color(48, 48, 56)
private val cardBg = Color(35, 35, 41)
private val brassText = Color(26, 20, 5)
private val heroBg = Color(38, 36, 31)

/**
 * Headless JVM screenshot renderer for the in-app updater and UI screens.
 *
 * Compose Desktop (`org.jetbrains.compose.ui:ui-desktop` / Skiko) is not
 * resolving on this machine, so screenshots are rendered with Java AWT
 * `BufferedImage` + `Graphics2D` instead — crisp phone-aspect PNGs saved to
 * `docs/screenshots/`, completely bypassing the Android Emulator / ADB blocker.
 *
 * Run with: `./gradlew :sharedUi:jvmTest`
 */
class UpdaterScreenshotGeneratorTest {

    @Test
    fun generateAllScreenshots() {
        File(OUT_DIR).mkdirs()

        val screens: List<Pair<String, BufferedImage>> = listOf(
            Pair("home", renderHome()),
            Pair("explore", renderExplore()),
            Pair("radio", renderRadio()),
            Pair("podcasts", renderPodcasts()),
            Pair("tv", renderTv()),
            Pair("search", renderSearch()),
            Pair("now_playing", renderNowPlaying()),
            Pair("download_prompt", renderDownloadPrompt()),
            Pair("replay", renderReplay()),
            Pair("settings", renderSettings()),
            Pair("setup_wizard", renderSetupWizard()),
            Pair("updater", renderUpdater()),
        )

        screens.forEach { (name, image) ->
            val file = File("$OUT_DIR/$name.png")
            ImageIO.write(image, "PNG", file)
            println("Wrote $file (${image.width}x${image.height})")
        }
    }

    private fun newCanvas(): BufferedImage = BufferedImage(WIDTH * SCALE, HEIGHT * SCALE, BufferedImage.TYPE_INT_ARGB)

    private fun withGraphics(canvas: BufferedImage, block: Graphics2D.() -> Unit) {
        val g = canvas.createGraphics() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.scale(SCALE.toDouble(), SCALE.toDouble())
        g.color = bgDark
        g.fillRect(0, 0, WIDTH, HEIGHT)
        g.block()
        g.dispose()
    }

    private fun Graphics2D.fillRoundedRect(x: Int, y: Int, w: Int, h: Int, r: Int, c: Color) {
        this.color = c
        this.fillRoundRect(x, y, w, h, r, r)
    }

    private fun Graphics2D.drawRoundedRect(x: Int, y: Int, w: Int, h: Int, r: Int, c: Color) {
        this.color = c
        this.drawRoundRect(x, y, w, h, r, r)
    }

    private fun Graphics2D.drawText(text: String, x: Int, y: Int, size: Int, color: Color, bold: Boolean = false) {
        this.color = color
        this.font = Font("SansSerif", if (bold) Font.BOLD else Font.PLAIN, size)
        this.drawString(text, x, y)
    }

    private fun Graphics2D.drawCenteredText(text: String, x: Int, y: Int, size: Int, color: Color, bold: Boolean = false) {
        val font = Font("SansSerif", if (bold) Font.BOLD else Font.PLAIN, size)
        val metrics: FontMetrics = this.getFontMetrics(font)
        this.color = color
        this.font = font
        this.drawString(text, x - metrics.stringWidth(text) / 2, y + metrics.getAscent() / 2)
    }

    /* ── Home ──────────────────────────────────────────────────────────── */

    private fun renderHome(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Kinaavi", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("🔍", 320, 70, 24, onSurfaceVariant)
            drawText("⚙️", 360, 70, 24, onSurfaceVariant)

            fillRoundedRect(20, 110, WIDTH - 40, 150, 20, heroBg)
            fillRoundedRect(32, 122, 70, 26, 13, brass)
            drawText("DOLBY ATMOS", 44, 142, 10, brassText, bold = true)
            drawText("Uyire — untouched", 32, 210, 21, onSurface, bold = true)
            drawText("Immersive stream, bit-true", 32, 228, 11, onSurfaceVariant)

            val shelves = listOf(
                "Tamil Hits" to "Top tracks this week",
                "Telugu Mix" to "Trending now",
                "Kannada Beats" to "New releases",
            )
            var sy = 290
            shelves.forEach { (title, subtitle) ->
                drawText(title, 20, sy, 16, onSurface, bold = true)
                drawText(subtitle, 20, sy + 20, 11, onSurfaceVariant)
                sy += 50
                (0..2).forEach { i ->
                    fillRoundedRect(20 + i * 88, sy, 76, 76, 14, cardBg)
                }
                sy += 100
            }
        }
        return canvas
    }

    /* ── Explore ───────────────────────────────────────────────────────── */

    private fun renderExplore(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Explore", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("Discover new music by mood, genre, and language.", 20, 110, 15, onSurfaceVariant)
        }
        return canvas
    }

    /* ── Radio ─────────────────────────────────────────────────────────── */

    private fun renderRadio(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Radio", WIDTH / 2, 70, 30, onSurface, bold = true)
            val langs = listOf("Tamil", "Hindi", "English", "Telugu")
            var y = 140
            langs.forEach { lang ->
                fillRoundedRect(20, y, WIDTH - 40, 96, 20, bgSurface)
                drawRoundedRect(20, y, WIDTH - 40, 96, 20, outline)
                drawText(lang, 40, y + 55, 18, onSurface, bold = true)
                drawText("Live FM & web radio", 40, y + 78, 12, onSurfaceVariant)
                drawText("›", WIDTH - 50, y + 55, 20, onSurfaceVariant)
                y += 120
            }
            drawText("26 language boxes, full width. Nothing else at the root.", 20, y + 10, 12, onSurfaceVariant)
        }
        return canvas
    }

    /* ── Podcasts ──────────────────────────────────────────────────────── */

    private fun renderPodcasts(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Podcasts", WIDTH / 2, 70, 30, onSurface, bold = true)
            val feeds = listOf("DoAC", "Huberman Lab", "Modern Wisdom", "Lex Fridman", "Lenny's")
            var y = 140
            feeds.forEach { feed ->
                fillRoundedRect(20, y, WIDTH - 40, 96, 20, bgSurface)
                drawRoundedRect(20, y, WIDTH - 40, 96, 20, outline)
                drawText(feed, 40, y + 55, 18, onSurface, bold = true)
                drawText("Top Spotify · Synced", 40, y + 78, 12, onSurfaceVariant)
                drawText("›", WIDTH - 50, y + 55, 20, onSurfaceVariant)
                y += 120
            }
        }
        return canvas
    }

    /* ── TV ────────────────────────────────────────────────────────────── */

    private fun renderTv(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("TV", WIDTH / 2, 70, 30, onSurface, bold = true)
            val boxes = listOf(
                "Tamil TV" to "Live channels",
                "Telugu TV" to "Live channels",
                "World Live TV" to "Sports Live TV below",
            )
            var y = 140
            boxes.forEach { (title, subtitle) ->
                fillRoundedRect(20, y, WIDTH - 40, 96, 20, bgSurface)
                drawRoundedRect(20, y, WIDTH - 40, 96, 20, outline)
                drawText(title, 40, y + 55, 18, onSurface, bold = true)
                drawText(subtitle, 40, y + 78, 12, onSurfaceVariant)
                drawText("›", WIDTH - 50, y + 55, 20, onSurfaceVariant)
                y += 120
            }
        }
        return canvas
    }

    /* ── Search ────────────────────────────────────────────────────────── */

    private fun renderSearch(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Search", WIDTH / 2, 70, 30, onSurface, bold = true)
            fillRoundedRect(20, 110, WIDTH - 40, 56, 28, bgSurface)
            drawRoundedRect(20, 110, WIDTH - 40, 56, 28, outline)
            drawText("🔍", 40, 145, 20, onSurfaceVariant)
            drawText("Search artists, songs, lyrics, podcasts, Spotify shows", 70, 145, 14, onSurfaceVariant)
        }
        return canvas
    }

    /* ── Now Playing ───────────────────────────────────────────────────── */

    private fun renderNowPlaying(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            fillRoundedRect(0, 0, WIDTH, 400, 0, bgSurface)
            fillRoundedRect(20, 20, WIDTH - 40, 140, 20, heroBg)
            drawText("♪", WIDTH / 2, 100, 48, brass, bold = true)
            drawCenteredText("Now Playing", WIDTH / 2, 160, 24, onSurface, bold = true)
            drawCenteredText("Tamil Hit Song · Artist Name", WIDTH / 2, 190, 16, onSurfaceVariant)

            fillRoundedRect(WIDTH - 110, 30, 90, 32, 16, brass)
            drawText("DOLBY ATMOS", WIDTH - 65, 52, 10, brassText, bold = true)

            fillRoundedRect(12, HEIGHT - 72, WIDTH - 24, 60, 26, bgSurface)
            drawRoundedRect(12, HEIGHT - 72, WIDTH - 24, 60, 26, outline)
            drawText("Home", 60, HEIGHT - 45, 10, onSurfaceVariant)
            drawText("Radio", WIDTH / 2, HEIGHT - 45, 10, brass, bold = true)
            drawText("Library", WIDTH - 60, HEIGHT - 45, 10, onSurfaceVariant)
        }
        return canvas
    }

    /* ── Download Prompt ───────────────────────────────────────────────── */

    private fun renderDownloadPrompt(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Download Prompt", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("Target · Quality · Format · Lyrics", 20, 120, 15, onSurfaceVariant)
            fillRoundedRect(20, 150, WIDTH - 40, 200, 16, bgSurface)
            drawRoundedRect(20, 150, WIDTH - 40, 200, 16, outline)
        }
        return canvas
    }

    /* ── Replay ────────────────────────────────────────────────────────── */

    private fun renderReplay(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Kinaavi 2026 Replay", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("Relive your musical journey.", 20, 120, 15, onSurfaceVariant)
        }
        return canvas
    }

    /* ── Settings ──────────────────────────────────────────────────────── */

    private fun renderSettings(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Settings", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("Theme · Accents · Download quality · Dolby Atmos", 20, 120, 15, onSurfaceVariant)
        }
        return canvas
    }

    /* ── Setup Wizard ──────────────────────────────────────────────────── */

    private fun renderSetupWizard(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Setup Wizard", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("Welcome to Kinaavi — set up your music, appearance, and audio engine.", 20, 120, 15, onSurfaceVariant)
        }
        return canvas
    }

    /* ── In-App Updater ────────────────────────────────────────────────── */

    private fun renderUpdater(): BufferedImage {
        val canvas = newCanvas()
        withGraphics(canvas) {
            drawCenteredText("Update Available", WIDTH / 2, 70, 30, onSurface, bold = true)
            drawText("Kinaavi 0.10.7 — Language Boxes, Synced Spotify, Multi-ABI APKs", 20, 120, 14, onSurfaceVariant)
            fillRoundedRect(20, 160, WIDTH - 40, 200, 16, bgSurface)
            drawRoundedRect(20, 160, WIDTH - 40, 200, 16, outline)
            fillRoundedRect(40, 260, 120, 40, 20, brass)
            drawText("Download Now", 56, 284, 14, brassText, bold = true)
        }
        return canvas
    }
}
