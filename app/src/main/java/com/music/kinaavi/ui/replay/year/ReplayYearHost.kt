package com.music.kinaavi.ui.replay.year

import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * The year story and its share/export sheets, as the app mounts them over
 * everything.
 *
 * A function of its own rather than more of the app's body, which is already
 * as large as one JVM method is allowed to be. Back unwinds them in the order
 * they opened: the sheet first, then the story.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayYearHost(year: ReplayYear?, open: Boolean, onClose: () -> Unit) {
    var sharing by rememberSaveable { mutableStateOf<YearSlide?>(null) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val sheetOpen = sharing != null || exporting
    val close: () -> Unit = {
        sharing = null
        exporting = false
        onClose()
    }

    // Register the handlers before the null-year return: an open request with
    // no data yet must still consume Back and close, never fall through to
    // global navigation underneath an invisible host.
    BackHandler(enabled = open && !sheetOpen, onBack = close)
    BackHandler(enabled = sharing != null) { sharing = null }
    BackHandler(enabled = exporting) { exporting = false }

    year ?: return

    if (open) {
        ReplayYearStories(
            year = year,
            onClose = close,
            onShare = { slide -> sharing = slide },
            onSaveVideo = { exporting = true },
            paused = sheetOpen,
        )
    }
    // Its own sheet: a card of the year story is shared as that card, as it
    // stood when it finished, not as one of the ordinary Replay's posters.
    sharing?.let { slide ->
        ModalBottomSheet(
            onDismissRequest = { sharing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            ReplayYearShareSheet(year = year, slide = slide, onDismiss = { sharing = null })
        }
    }
    if (exporting) {
        ModalBottomSheet(
            onDismissRequest = { exporting = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            ReplayYearExportSheet(year = year, onDismiss = { exporting = false })
        }
    }
}
