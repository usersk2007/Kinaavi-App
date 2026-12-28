package com.music.kinaavi.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.ui.components.PAGE_GUTTER

/**
 * The Videos tab (Theme A nav: Home · Explore · Videos · Radio · Podcast · TV · Library).
 *
 * Music-video shelves from the Home feed (`ShelfLayout.VIDEO`, incl. the regional
 * "Music Videos" shelf), laid out with the same [Shelf] rows as Home so a video
 * card is a video card everywhere. Tapping a card plays it as a video.
 */
@Composable
fun VideosScreen(
    shelves: List<HomeShelf>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onItemClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isLoadingMore: Boolean = false,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "kinaavi_brand") {
            HomeTitle(title = "Kinaavi")
        }
        item(key = "videos_title") {
            Text(
                text = "Videos",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(
                    start = PAGE_GUTTER,
                    end = PAGE_GUTTER,
                    top = 8.dp,
                    bottom = 12.dp,
                ),
            )
        }
        if (shelves.isEmpty()) {
            item(key = "videos_empty") {
                Text(
                    text = if (isLoading) "Loading videos…" else "No music videos yet. Pull to refresh.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 24.dp),
                )
            }
        }
        items(shelves, key = { "videos:${it.title}" }) { shelf ->
            Shelf(shelf = shelf, onItemClick = onItemClick)
        }
        if (isLoadingMore) {
            item(key = "videos_loading_more") {
                Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
