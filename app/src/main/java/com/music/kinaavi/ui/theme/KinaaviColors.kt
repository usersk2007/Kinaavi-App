package com.music.kinaavi.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Kinaavi — Liquid Glass design system.
 *
 * A single, grand, unified visual identity covering:
 *   • Deep true-black / OLED surfaces
 *   • Rich, vibrant accent colors (cyan, emerald, violet, amber)
 *   • Cover-art-driven dynamic theming (the playing track's cover color bleeds into chrome)
 *   • Glass panels, frosted bars, 3D-depth shadows, animated gradients
 *   • Smooth 300ms transitions, spring physics, no jank
 */

// ── Core surface colors (true black, OLED-safe) ─────────────────────────────

val KinaaviBackgroundDark = Color(0xFF05070A)   // near-true black, never pure #000
val KinaaviBackgroundLight = Color(0xFFF9FAFB)  // off-white paper
val KinaaviSurfaceDark = Color(0xFF0F1218)      // card surface
val KinaaviSurfaceLight = Color(0xFFFFFFFF)     // card surface

// ── Accent palette (rich, jewel-tone) ───────────────────────────────────────

val KinaaviAccentCyan = Color(0xFF22D3EE)      // liquid cyan
val KinaaviAccentEmerald = Color(0xFF10B981)   // hi-res emerald
val KinaaviAccentViolet = Color(0xFF8B5CF6)    // dolby violet
val KinaaviAccentAmber = Color(0xFFF59E0B)     // live radio amber
val KinaaviAccentRose = Color(0xFFF43F5E)      // apple rose

// ── Text ────────────────────────────────────────────────────────────────────

val KinaaviTextOnDark = Color(0xFFFFFFFF)
val KinaaviTextMutedDark = Color(0xFF94A3B8)
val KinaaviTextDimDark = Color(0xFF475569)
val KinaaviTextOnLight = Color(0xFF0F172A)
val KinaaviTextMutedLight = Color(0xFF64748B)

// ── Glass ───────────────────────────────────────────────────────────────────

val KinaaviGlassSurfaceDark = Color(0xFF161B22).copy(alpha = 0.45f)
val KinaaviGlassSurfaceLight = Color(0xFFFFFFFF).copy(alpha = 0.55f)
val KinaaviGlassBorderDark = Color(0xFFFFFFFF).copy(alpha = 0.08f)
val KinaaviGlassBorderLight = Color(0xFF000000).copy(alpha = 0.06f)

/** Returns an accent color based on cover-art dominant hue, falling back to cyan. */
fun coverArtAccent(dominantColor: Color?): Color = dominantColor ?: KinaaviAccentCyan
