package com.music.kinaavi.ui.theme

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier

actual fun Modifier.excludeSystemBackGesture(): Modifier = systemGestureExclusion()
