package com.music.kinaavi.ui.theme

import androidx.compose.ui.Modifier

/**
 * Keeps a horizontal swipe area (a card row) from being treated as Android's
 * edge Back gesture. Swiping a Home row through to its end starts near the
 * right edge, and the system used to take that for Back and leave the app.
 * A no-op on desktop.
 */
expect fun Modifier.excludeSystemBackGesture(): Modifier
