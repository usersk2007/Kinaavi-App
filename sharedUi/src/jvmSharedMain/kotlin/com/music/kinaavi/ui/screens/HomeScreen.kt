package com.music.kinaavi.ui.screens

import com.music.kinaavi.ui.components.ArtworkFallback
import com.music.kinaavi.ui.components.trackArtSize
import com.music.kinaavi.ui.components.contextClick
import com.music.kinaavi.ui.AppUi
import com.music.kinaavi.sharedui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.music.kinaavi.ui.components.longPressMenuClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.lazy.LazyListState
import com.music.kinaavi.ui.components.ShelfRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Storage
import com.music.kinaavi.ui.icons.KinaaviIcons
import coil3.compose.AsyncImage
import com.music.kinaavi.data.model.CARD_ART_PX
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ROW_ART_PX
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.ShelfLayout
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.model.TopPick
import com.music.kinaavi.data.model.TopPickMood
import com.music.kinaavi.data.model.UiState
import java.util.Locale
import com.music.kinaavi.data.model.artworkAt
import com.music.kinaavi.data.AppleArtistPhotos
import com.music.kinaavi.ui.components.ArtworkImage
import com.music.kinaavi.ui.components.MessageState
import com.music.kinaavi.ui.components.PAGE_GUTTER
import com.music.kinaavi.ui.theme.excludeSystemBackGesture
import com.music.kinaavi.ui.components.RowMoreButton
import com.music.kinaavi.ui.components.HomeHeroStack
import com.music.kinaavi.ui.components.PullToRefresh
import com.music.kinaavi.ui.components.SHELF_CARD_WIDTH
import com.music.kinaavi.ui.components.VideoThumbnails
import com.music.kinaavi.ui.components.SearchPlayingBars
import com.music.kinaavi.ui.components.SignInBanner
import com.music.kinaavi.ui.components.feedMoreSkeleton
import com.music.kinaavi.ui.components.feedSkeleton
import com.music.kinaavi.ui.components.recentlyPlayedSkeleton
import com.music.kinaavi.ui.components.thumbnailBorder
import com.music.kinaavi.ui.components.trackColumnWidth
import com.music.kinaavi.ui.player.MeshGradientBackground
import com.music.kinaavi.ui.player.MeshPalette

/** How far the Listen now heading and feed sit above the shared top inset. */
private val HOME_TITLE_LIFT = 28.dp

private const val RECENTS_TITLE = "Recents"
private const val RECENT_TRACKS_PER_COLUMN = 4

private fun List<ShelfItem>.playingItemMatcher(song: Song?): (ShelfItem) -> Boolean {
    song ?: return { false }
    // The card that was played, when the shelf holds it, and only that one —
    // see [com.music.kinaavi.data.model.playingRowMatcher], which rows use.
    if (any { it.videoId == song.videoId }) return { it.videoId == song.videoId }
    val byName = firstOrNull { it.videoId != null && it.title == song.title && it.subtitle == song.artist }
        ?: return { false }
    return { it == byName }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    /** The tapped item and the recommendation shelf it came from. */
    onItemClick: (ShelfItem, String) -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /** The page's heading, or null for none — the desktop's pages carry no heading. */
    title: String?,
    signedIn: Boolean = true,
    onSignIn: (() -> Unit)? = null,
    /**
     * Holding a card rather than tapping it. Every card on the feed answers,
     * whichever kind it is: the caller reads the item the same way it does for
     * a tap, so a track card opens the track menu and a card that points at a
     * collection opens the album / playlist one.
     */
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    // Explore doesn't page — only Home has a continuation worth following.
    onLoadMore: (() -> Unit)? = null,
    loadingMore: Boolean = false,
    recentlyPlayedLoading: Boolean = false,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    /**
     * The "Top Picks for You" row above Recents. Null while it has not been
     * built yet, empty when there is nothing to pick from. The row is only
     * drawn by a caller that can act on it, i.e. passes [onTopPickClick].
     */
    topPicks: List<TopPick>? = null,
    topPicksLoading: Boolean = false,
    /** The signed-in account's name, for the personal station's "Name's Station". */
    listenerName: String? = null,
    onTopPickClick: ((TopPick, String) -> Unit)? = null,
    onTopPickLongPress: ((TopPick) -> Unit)? = null,
    /** A Find Your Mood tile, and its name. The shelf is only drawn when this is set. */
    onMoodClick: ((TopPickMood, String) -> Unit)? = null,
    /** Find Your Mood's Show all: every mood and activity. */
    onMoodsShowAll: () -> Unit = {},
    /** Whether the Top Picks and mood artwork may animate — see [LocalArtworkMotion]. */
    artworkMotion: Boolean = true,
    /** Spotify playlists as home shelf items (mixed-metadata home, owner). */
    spotifyShelfItems: List<ShelfItem> = emptyList(),
    /** The Replay year story's button beside the wordmark, or null for none. See [ReplayYearButton]. */
    replayYear: ReplayYearBadge? = null,
    /** Seasonal month-end Monthly Replay card beside Top Picks, or null outside month-end. */
    onOpenMonthlyReplay: (() -> Unit)? = null,
    /** Opens the home appearance controls (accent, font, text size), or null for none. */
    onOpenAppearance: (() -> Unit)? = null,
    /** Opens Search from the header's search button, or null for none. */
    onOpenSearch: (() -> Unit)? = null,
) {
    // Top Picks' pictures and motion wait for the feed — see LocalArtworkImages.
    val feedReady = state !is UiState.Loading
    CompositionLocalProvider(
        LocalArtworkMotion provides (artworkMotion && feedReady),
        LocalArtworkImages provides feedReady,
    ) {
    // The loops also hold still while the feed is being scrolled — see
    // LocalArtworkScrolling for why that is asked rather than provided.
    PausedWhileScrolling(listState) {

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // The heading sits higher than the other tabs' first row: pull the
            // whole feed up by [HOME_TITLE_LIFT] with it.
            contentPadding = if (title != null) {
                PaddingValues(
                    top = (contentPadding.calculateTopPadding() - HOME_TITLE_LIFT).coerceAtLeast(0.dp),
                    bottom = contentPadding.calculateBottomPadding(),
                )
            } else {
                contentPadding
            },
        ) {
            if (title != null) {
                item { HomeTitle(title, replayYear, onOpenAppearance = onOpenAppearance, onOpenSearch = onOpenSearch) }
            }
            if (!signedIn && onSignIn != null) {
                item {
                    // Read in this item, so a scroll starting or ending
                    // recomposes the banner alone.
                    SignInBanner(
                        onSignIn = onSignIn,
                        modifier = Modifier.padding(bottom = 8.dp),
                        motion = LocalArtworkMotion.current && !listState.isScrollInProgress,
                    )
                }
            }
            when (state) {
                is UiState.Loading -> {
                    if (recentlyPlayedLoading) {
                        recentlyPlayedSkeleton()
                    }
                    feedSkeleton()
                }
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    if (recentlyPlayedLoading) {
                        recentlyPlayedSkeleton()
                    }
                    if (!topPicks.isNullOrEmpty()) {
                        onTopPickClick?.let { handler ->
                            item(key = "kinaavi_top_picks_for_you") {
                                TopPicksForYouRow(
                                    topPicks = topPicks.orEmpty(),
                                    onClick = handler,
                                    onLongPress = onTopPickLongPress,
                                )
                            }
                        }
                    }
                    // Hero carousel: long rows so each group keeps going on a
                    // swipe — up to 10 featured ARTISTS (channel items, with a
                    // real artist photo loaded below — never a random song
                    // cover), 12 new releases, and 10 deep cuts drawn across the
                    // whole feed rather than only its last shelf.
                    val allHeroItems = state.data.flatMap { it.items }
                    val heroArtists = allHeroItems
                        .filter { it.thumbnailUrl != null && it.browseId?.startsWith("UC") == true }
                        .distinctBy { it.browseId }
                        .take(10)
                    val heroNewReleases = (state.data.firstOrNull {
                        it.title.contains("new", ignoreCase = true)
                    }?.items ?: state.data.getOrNull(1)?.items.orEmpty())
                        .filter { it.thumbnailUrl != null && !it.isVideo }
                        .distinctBy { it.browseId ?: it.videoId ?: it.title }
                        .take(12)
                    val heroDeepCuts = state.data.asReversed().flatMap { it.items }
                        .filter { it.thumbnailUrl != null && !it.isVideo && it !in heroArtists && it !in heroNewReleases }
                        .distinctBy { it.browseId ?: it.videoId ?: it.title }
                        .take(10)
                    // Artist photo state/effect lives inside the hero item below
                    // (this LazyListScope block is not a composable context).
                    if (heroArtists.isNotEmpty() || heroNewReleases.isNotEmpty() || heroDeepCuts.isNotEmpty()) {
                        item(key = "kinaavi_home_heroes") {
                            // Deep cuts are computed with the other hero lists above.
                            val tasteDetail = currentSong?.artist?.takeIf { it.isNotBlank() }
                                ?: state.data.firstOrNull { it.items.isNotEmpty() }?.items?.firstOrNull()?.subtitle.orEmpty()
                            HomeHeroStack(
                                spotlights = heroArtists,
                                newReleases = heroNewReleases,
                                deepCuts = heroDeepCuts,
                                tastePulseDetail = tasteDetail,
                                replayArtwork = heroArtists.firstOrNull()?.thumbnailUrl,
                                // Theme A: Replay is a separate seasonal card, only
                                // inside its window (the callback is null outside it).
                                showReplayWeek = onOpenMonthlyReplay != null,
                                onItemClick = { heroItem -> onItemClick(heroItem, "") },
                                onOpenReplay = { onOpenMonthlyReplay?.invoke() },
                                modifier = Modifier.padding(bottom = 18.dp),
                            )
                        }
                    }
                    item {
                        FeaturedArtistsRow(
                            shelves = state.data,
                            topPicks = topPicks.orEmpty(),
                            onItemClick = onItemClick,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    if (spotifyShelfItems.isNotEmpty()) {
                        item(key = "home_spotify_shelf") {
                            Shelf(
                                shelf = HomeShelf(title = "From Spotify", items = spotifyShelfItems),
                                onItemClick = { onItemClick(it, "From Spotify") },
                                onItemLongPress = onItemLongPress,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                            )
                        }
                    }
                    // New feed-card style: one long row of compact editorial
                    // cards drawn round-robin from every shelf, so the feed
                    // keeps producing fresh cards instead of ending at a shelf.
                    item(key = "kinaavi_more_to_explore") {
                        ExploreFeedRow(
                            shelves = state.data,
                            onItemClick = onItemClick,
                            onItemLongPress = onItemLongPress,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    itemsIndexedShelves(
                        shelves = state.data,
                        onMoodClick = onMoodClick,
                        onMoodsShowAll = onMoodsShowAll,
                        onItemClick = onItemClick,
                        onItemLongPress = onItemLongPress,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                    )
                    if (loadingMore) feedMoreSkeleton()
                }
            }
        }
    }

    }
    }

    if (onLoadMore != null && state is UiState.Success) {
        val loadMore by rememberUpdatedState(onLoadMore)
        // Re-checked on every layout change, rather than on the rising edge of
        // "the tail is in view". A page that appends only a shelf or two leaves
        // the list still near its end, so an edge-triggered effect would never
        // fire a second time: the feed dead-ended at the bottom with no
        // skeleton and no request in flight to explain it. Restarting on
        // [loadingMore] re-checks the moment a page settles, so the next one is
        // asked for while the tail is still on screen to show it loading.
        LaunchedEffect(listState, loadingMore) {
            snapshotFlow {
                val layout = listState.layoutInfo
                (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) to layout.totalItemsCount
            }.collect { (lastVisible, total) ->
                if (!loadingMore && total > 0 && lastVisible >= total - 3) loadMore()
            }
        }
    }
}

/** Recents mirrors the artist page's top-tracks pager; other shelves use square cards. */
private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedShelves(
    shelves: List<HomeShelf>,
    onItemClick: (ShelfItem, String) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    currentSong: Song?,
    isPlaying: Boolean,
    onMoodClick: ((TopPickMood, String) -> Unit)? = null,
    onMoodsShowAll: () -> Unit = {},
) {
    shelves.forEachIndexed { index, shelf ->
        item(key = shelf.title + index) {
            val openItem: (ShelfItem) -> Unit = { item -> onItemClick(item, shelf.title) }
            // Apple Music layout: every shelf — Recents, Quick picks, Listen
            // again and LIST shelves included — is the same left-to-right row
            // of cards. The old four-tracks-per-column pager ([RecentShelf]) is
            // retained below for any caller that still wants it, but Home no
            // longer pages top-to-bottom.
            Shelf(
                shelf = shelf,
                onItemClick = openItem,
                onItemLongPress = onItemLongPress,
                currentSong = currentSong,
                isPlaying = isPlaying,
            )
        }
    }
}

/** The same four-rows-per-page treatment used by an artist's Top songs. */
@Composable
private fun RecentShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    currentSong: Song?,
    isPlaying: Boolean,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        RecentSectionHeader(title = localizeShelfTitle(shelf.title), subtitle = localizeShelfSubtitle(shelf.subtitle))
        val isCurrentItem = shelf.items.playingItemMatcher(currentSong)
        BoxWithConstraints {
            val columnWidth = trackColumnWidth(maxWidth)
            ShelfRow(
                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(shelf.items.chunked(RECENT_TRACKS_PER_COLUMN)) { column ->
                    Column(Modifier.width(columnWidth)) {
                        column.forEach { item ->
                            RecentTrackRow(
                                item = item,
                                onClick = { onItemClick(item) },
                                onLongPress = onItemLongPress?.let { { it(item) } },
                                isCurrent = isCurrentItem(item),
                                isPlaying = isCurrentItem(item) && isPlaying,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSectionHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp)
            .fillMaxWidth(),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecentTrackRow(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    isCurrent: Boolean,
    isPlaying: Boolean,
) {
    val capsuleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 8.dp,
        bottomStart = 8.dp,
        bottomEnd = 18.dp,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(capsuleShape)
            .background(
                if (isCurrent) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
                },
            )
            .border(
                width = 0.7.dp,
                color = if (isCurrent) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    Color.White.copy(alpha = 0.10f)
                },
                shape = capsuleShape,
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        CompactTrackRow(
            title = item.title,
            subtitle = item.subtitle,
            thumbnailUrl = item.thumbnailUrl,
            onClick = onClick,
            onLongPress = onLongPress,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            isVideo = item.isVideo,
        )
    }
}

/**
 * One row of Recents' four-to-a-column pager. Public so the desktop artist page
 * can list its top songs the same way.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactTrackRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    /** A music video: its thumbnail at 16:9 rather than squared off. */
    isVideo: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(48.dp, isVideo)) {
            ArtworkFallback(
                title = title,
                iconSize = 22.dp,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(7.dp)),
            )
            AsyncImage(
                model = thumbnailUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .thumbnailBorder(RoundedCornerShape(7.dp)),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onLongPress != null) {
            RowMoreButton(onClick = onLongPress)
        }
    }
}

/**
 * Listen now's large heading, with the wordmark stacked above it.
 *
 * Only the home tab carries it — the top bar no longer shows the logo, so this
 * is where the app's mark lives. Its height is taken from the heading's own
 * font size rather than a fixed dp, so the two keep their proportion under the
 * system font scale.
 */
@Composable
internal fun HomeTitle(
    title: String,
    replayYear: ReplayYearBadge? = null,
    modifier: Modifier = Modifier,
    onOpenAppearance: (() -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(Res.drawable.ic_logo),
            contentDescription = "Kinaavi",
            modifier = Modifier
                .size(38.dp)
                .padding(end = 10.dp),
        )
        Text(
            text = title.ifBlank { "Kinaavi" },
            style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        // iOS-style header actions: Search first, then Settings, each a rich
        // filled circle so both read clearly at a glance.
        if (onOpenSearch != null) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), CircleShape)
                    .clickable { onOpenSearch() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // No standalone settings gear here (owner): the profile button in the
        // top bar opens Settings directly, signed in or not.
        if (replayYear != null) {
            Spacer(Modifier.width(10.dp))
            ReplayYearButton(replayYear, height = 34.dp)
        }
    }
}

/** The wordmark's height against the heading's font size. */
private const val LOGO_TO_FONT = 0.9f

/** ic_logo's viewport, 730 x 484. */
private const val LOGO_ASPECT = 730f / 484f

/**
 * Shared by the home feed, Explore and Library so headings line up across tabs.
 *
 * [onShowAll] is only ever set on Library, whose rows stop at five cards
 * rather than running the shelf's whole length — see [LibraryGridShelf].
 * Home and Explore never pass it, so their heading is unchanged.
 */
@Composable
internal fun SectionHeader(title: String, subtitle: String = "", onShowAll: (() -> Unit)? = null) {
    val displayTitle = localizeShelfTitle(title)
    val displaySubtitle = localizeShelfSubtitle(subtitle)
    Row(
        modifier = Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(18.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary,
                        ),
                    ),
                ),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (displaySubtitle.isNotBlank()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onShowAll != null) {
            Text(
                text = stringResource(Res.string.show_all),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(onClick = onShowAll)
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

/**
 * "Top Picks for You" editorial row (Apple Listen Now treatment): full-bleed
 * SQUARE artwork cards with a bottom scrim carrying the title/artist, fed by
 * the listener's own [TopPick]s. Square boxes match the square artwork source
 * exactly — nothing is cut off at the sides. Cards without artwork use a
 * neutral surface tile. The old "Kinaavi Music" eyebrow has been removed.
 */
@Composable
private fun TopPicksForYouRow(
    topPicks: List<TopPick>,
    onClick: (TopPick, String) -> Unit,
    onLongPress: ((TopPick) -> Unit)? = null,
) {
    val picks = topPicks
        .distinctBy { it.browseId ?: it.title }
        .take(30)
    Column(modifier = Modifier.padding(bottom = 6.dp)) {
        SectionHeader(title = "Top Picks for You")
        LazyRow(
            modifier = Modifier.excludeSystemBackGesture(),
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(picks.size, key = { i -> "tpfy-" + i + "-" + (picks[i].browseId ?: picks[i].title) }) { i ->
                val pick = picks[i]
                val imageUrl = pick.images.firstOrNull()
                val hasImage = imageUrl != null
                val longPress: (() -> Unit)? = onLongPress?.let { callback -> { callback(pick) } }
                Box(
                    modifier = Modifier
                        .width(210.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .longPressMenuClickable(
                            onClick = { onClick(pick, "Top Picks for You") },
                            onLongClick = longPress,
                        )
                        .contextClick(longPress),
                ) {
                    if (hasImage) {
                        com.music.kinaavi.ui.components.ArtworkImage(
                            model = imageUrl.artworkAt(660),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Bottom readability scrim for the overlaid text.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0f),
                                            Color.Black.copy(alpha = 0.12f),
                                            Color.Black.copy(alpha = 0.74f),
                                        ),
                                    ),
                                ),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(52.dp),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Text(
                            text = pick.title.ifBlank { pick.subtitle },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (hasImage) Color.White else MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val line2 = listOfNotNull(
                            pick.artistName?.takeIf { it.isNotBlank() },
                            pick.subtitle.takeIf { it.isNotBlank() && it != pick.title },
                        ).joinToString(" · ")
                        if (line2.isNotBlank()) {
                            Text(
                                text = line2,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (hasImage) {
                                    Color.White.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * "More to Explore": a new card style for the Home feed — compact editorial
 * panels (a small square cover tucked beside two lines of text) instead of
 * the tall cover-above-title cards. Drawn round-robin from every shelf, so the
 * row mixes albums, playlists, artists and songs and runs on for a long swipe.
 */
@Composable
private fun ExploreFeedRow(
    shelves: List<HomeShelf>,
    onItemClick: (ShelfItem, String) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val exploreItems = remember(shelves) { buildExploreFeed(shelves) }
    if (exploreItems.isEmpty()) return
    Column(modifier = modifier) {
        SectionHeader(title = "More to Explore", subtitle = "A fresh mix from across your feed")
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                exploreItems.size,
                key = { i ->
                    "explore_feed_" + i + "_" +
                        (exploreItems[i].browseId ?: exploreItems[i].videoId ?: exploreItems[i].title)
                },
            ) { i ->
                val item = exploreItems[i]
                FeedExploreCard(
                    item = item,
                    onClick = { onItemClick(item, "More to Explore") },
                    onLongPress = onItemLongPress?.let { callback -> { callback(item) } },
                )
            }
        }
    }
}

/** Round-robin, de-duplicated feed items for [ExploreFeedRow], capped so the row stays light. */
private fun buildExploreFeed(shelves: List<HomeShelf>): List<ShelfItem> {
    val pools = shelves
        .map { shelf -> shelf.items.filter { !it.isVideo && !it.thumbnailUrl.isNullOrBlank() } }
        .filter { it.isNotEmpty() }
    if (pools.isEmpty()) return emptyList()
    val out = ArrayList<ShelfItem>()
    val seen = HashSet<String>()
    var index = 0
    var progressed = true
    while (progressed && out.size < 60) {
        progressed = false
        for (pool in pools) {
            if (out.size >= 60) break
            val item = pool.getOrNull(index) ?: continue
            val id = item.browseId ?: item.videoId ?: item.title
            if (seen.add(id)) {
                out += item
                progressed = true
            }
        }
        index++
    }
    return out
}

/** One compact editorial card: exact square cover inset in a rounded panel with its text. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedExploreCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(22.dp)
    val artShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .width(264.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .border(0.8.dp, Color.White.copy(alpha = 0.10f), shape)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            ArtworkFallback(
                title = item.title,
                iconSize = 24.dp,
                modifier = Modifier.matchParentSize(),
            )
            ArtworkImage(
                model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = localizeCardSubtitle(item.subtitle)
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A long horizontal carousel of artist cards pulled from the feed's artist
 * shelves, extended with the artists behind Top Picks so the row keeps going.
 */
@Composable
private fun FeaturedArtistsRow(
    shelves: List<HomeShelf>,
    topPicks: List<TopPick>,
    onItemClick: (ShelfItem, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shelfArtists = shelves.flatMap { it.items }
        .filter { it.browseId?.startsWith("UC") == true || it.title.contains("artist", ignoreCase = true) }
    val pickArtists = topPicks.mapNotNull { pick ->
        val name = pick.artistName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val browseId = pick.artistBrowseId?.takeIf { it.startsWith("UC") } ?: return@mapNotNull null
        ShelfItem(
            title = name,
            subtitle = "Artist",
            thumbnailUrl = pick.images.firstOrNull(),
            videoId = null,
            browseId = browseId,
        )
    }
    val artists = (shelfArtists + pickArtists)
        .distinctBy { it.browseId ?: it.title }
        .take(40)
    if (artists.isEmpty()) return
    Column(modifier = modifier) {
        SectionHeader(title = "Featured Artists")
        // One lazy row, gutter supplied as content padding (no double gutter
        // from leading/trailing spacers), with stable unique keys.
        LazyRow(
            modifier = Modifier.excludeSystemBackGesture(),
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(
                artists.size,
                key = { i ->
                    "featured_artist_" + i + "_" + (artists[i].browseId ?: artists[i].videoId ?: artists[i].title)
                },
            ) { i ->
                val item = artists[i]
                FeaturedArtistCard(
                    item = item,
                    onClick = { onItemClick(item, "Featured Artists") },
                    modifier = Modifier.width(168.dp),
                )
            }
        }
    }
}

/**
 * Featured-artist card — Apple Music style: the artist's real photo fills a
 * SQUARE rounded card edge to edge at the exact aspect of the square artwork
 * source, so no side of the picture is cut off, with the name in Apple's type
 * treatment over a light bottom gradient. Anything extra (badge, border,
 * heavy scrim) dulled the full-bleed photo and made the card read as a framed
 * tile instead of the artist themselves.
 */
@Composable
private fun FeaturedArtistCard(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    // Apple's real portrait for this artist (same source the artist page and
    // hero cards use), falling back to the feed art only if Apple has none.
    var artistPhoto by remember(item.browseId, item.title) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.browseId, item.title) {
        artistPhoto = runCatching { AppleArtistPhotos.directPhotoFor(item.title) }.getOrNull()
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        ArtworkFallback(
            title = item.title,
            iconSize = 56.dp,
            modifier = Modifier.matchParentSize(),
        )
        ArtworkImage(
            model = (artistPhoto ?: item.thumbnailUrl).artworkAt(720),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Light bottom gradient: legible name, photo left clear.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.06f),
                            1f to Color.Black.copy(alpha = 0.68f),
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = item.subtitle?.takeIf { it.isNotBlank() && it != item.title }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** A horizontal row of language catalog tiles for browsing content by language. */
@Composable
private fun LanguageTilesRow(modifier: Modifier = Modifier) {
    val languages = listOf(
        "All" to "IN", "Tamil" to "IN", "English" to "US", "Hindi" to "IN",
        "Telugu" to "IN", "Malayalam" to "IN", "Kannada" to "IN", "Bengali" to "IN",
        "Punjabi" to "IN", "Marathi" to "IN", "Gujarati" to "IN", "Urdu" to "PK",
        "Chinese" to "CN", "Japanese" to "JP", "Korean" to "KR", "Spanish" to "ES",
        "French" to "FR", "German" to "DE", "Arabic" to "AE",
    )
    Column(modifier = modifier) {
        SectionHeader(title = "Browse by Language")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = PAGE_GUTTER),
        ) {
            Spacer(Modifier.width(PAGE_GUTTER))
            languages.forEachIndexed { index, (lang, country) ->
                val selected = remember { mutableStateOf(index == 0) }
                Box(
                    modifier = Modifier
                        .clickable { selected.value = !selected.value }
                        .padding(vertical = 4.dp)
                        .background(
                            if (selected.value) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
                            },
                        )
                        .border(
                            width = 0.7.dp,
                            color = if (selected.value) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            } else {
                                Color.White.copy(alpha = 0.10f)
                            },
                        )
                        .clip(RoundedCornerShape(20.dp)),
                ) {
                    Text(
                        text = lang,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.width(PAGE_GUTTER))
        }
    }
}

@Composable
internal fun localizeShelfTitle(title: String): String {
    val trimmed = title.trim()
    return when {
        trimmed.equals("Recents", ignoreCase = true) ||
            trimmed.equals("Recently played", ignoreCase = true) ||
            trimmed.equals("Gần đây", ignoreCase = true) ||
            trimmed.equals("最近", ignoreCase = true) ->
            stringResource(Res.string.shelf_recents)
        trimmed.equals("Playlists", ignoreCase = true) ||
            trimmed.equals("Danh sách phát", ignoreCase = true) ||
            trimmed.equals("再生リスト", ignoreCase = true) ->
            stringResource(Res.string.playlists)
        trimmed.equals("Albums", ignoreCase = true) ||
            trimmed.equals("Album", ignoreCase = true) ||
            trimmed.equals("アルバム", ignoreCase = true) ->
            stringResource(Res.string.albums)
        trimmed.equals("Artists", ignoreCase = true) ||
            trimmed.equals("Nghệ sĩ", ignoreCase = true) ||
            trimmed.equals("アーティスト", ignoreCase = true) ->
            stringResource(Res.string.artists)
        trimmed.equals("Subscriptions", ignoreCase = true) ||
            trimmed.equals("Đã đăng ký", ignoreCase = true) ||
            trimmed.equals("登録チャンネル", ignoreCase = true) ->
            stringResource(Res.string.subscriptions)
        trimmed.equals("Trending community playlists", ignoreCase = true) ||
            trimmed.equals("Danh sách phát cộng đồng thịnh hành", ignoreCase = true) ||
            trimmed.equals("Danh sách phát thịnh hành trong cộng đồng người dùng", ignoreCase = true) ||
            trimmed.equals("急上昇のコミュニティ再生リスト", ignoreCase = true) ->
            stringResource(Res.string.shelf_trending_community_playlists)
        trimmed.equals("Featured playlists for you", ignoreCase = true) ||
            trimmed.equals("Danh sách phát đề xuất cho bạn", ignoreCase = true) ||
            trimmed.equals("Danh sách phát nổi bật dành cho bạn", ignoreCase = true) ||
            trimmed.equals("おすすめの再生リスト", ignoreCase = true) ->
            stringResource(Res.string.shelf_featured_playlists_for_you)
        trimmed.equals("Quick picks", ignoreCase = true) ||
            trimmed.equals("Lựa chọn nhanh", ignoreCase = true) ||
            trimmed.equals("Chọn nhanh đài phát", ignoreCase = true) ||
            trimmed.equals("クイック ミックス", ignoreCase = true) ->
            stringResource(Res.string.shelf_quick_picks)
        trimmed.equals("Listen again", ignoreCase = true) ||
            trimmed.equals("Nghe lại", ignoreCase = true) ||
            trimmed.equals("もう一度聴く", ignoreCase = true) ->
            stringResource(Res.string.shelf_listen_again)
        trimmed.equals("Mixed for you", ignoreCase = true) ||
            trimmed.equals("Dành riêng cho bạn", ignoreCase = true) ||
            trimmed.equals("ミックス", ignoreCase = true) ->
            stringResource(Res.string.shelf_mixed_for_you)
        trimmed.startsWith("Similar to", ignoreCase = true) -> {
            val rest = trimmed.substring(10).trim()
            stringResource(Res.string.shelf_similar_to, rest)
        }
        trimmed.startsWith("Tương tự như", ignoreCase = true) -> {
            val rest = trimmed.substring(12).trim()
            stringResource(Res.string.shelf_similar_to, rest)
        }
        trimmed.equals("Forgotten favorites", ignoreCase = true) ||
            trimmed.equals("Giai điệu quen thuộc", ignoreCase = true) ||
            trimmed.equals("よく聴いたお気に入りの曲", ignoreCase = true) ->
            stringResource(Res.string.shelf_forgotten_favorites)
        trimmed.equals("Recommended music videos", ignoreCase = true) ||
            trimmed.equals("Video âm nhạc đề xuất", ignoreCase = true) ||
            trimmed.equals("おすすめのミュージック ビデオ", ignoreCase = true) ->
            stringResource(Res.string.shelf_recommended_music_videos)
        trimmed.equals("From your library", ignoreCase = true) ||
            trimmed.equals("Từ thư viện của bạn", ignoreCase = true) ||
            trimmed.equals("ライブラリから", ignoreCase = true) ->
            stringResource(Res.string.shelf_from_your_library)
        trimmed.equals("Charts", ignoreCase = true) ||
            trimmed.equals("Bảng xếp hạng", ignoreCase = true) ||
            trimmed.equals("チャート", ignoreCase = true) ->
            stringResource(Res.string.shelf_charts)
        trimmed.equals("New releases", ignoreCase = true) ||
            trimmed.equals("Bản phát hành mới", ignoreCase = true) ||
            trimmed.equals("最新リリース", ignoreCase = true) ->
            stringResource(Res.string.shelf_new_releases)
        trimmed.equals("Top music videos", ignoreCase = true) ||
            trimmed.equals("Video âm nhạc hàng đầu", ignoreCase = true) ||
            trimmed.equals("人気のミュージック ビデオ", ignoreCase = true) ->
            stringResource(Res.string.shelf_top_music_videos)
        trimmed.equals("For you", ignoreCase = true) ||
            trimmed.equals("Dành cho bạn", ignoreCase = true) ||
            trimmed.equals("あなたへのおすすめ", ignoreCase = true) ->
            stringResource(Res.string.shelf_for_you)
        trimmed.equals("Hits today", ignoreCase = true) ||
            trimmed.equals("Today's Hits", ignoreCase = true) ||
            trimmed.equals("Bản hit hôm nay", ignoreCase = true) ||
            trimmed.equals("今日のヒット曲", ignoreCase = true) ->
            stringResource(Res.string.shelf_hits_today)
        trimmed.equals("Artists on the rise", ignoreCase = true) ||
            trimmed.equals("Nghệ sĩ đang lên", ignoreCase = true) ->
            stringResource(Res.string.shelf_artists_on_the_rise)
        trimmed.equals("Concerts", ignoreCase = true) ||
            trimmed.equals("Buổi hòa nhạc", ignoreCase = true) ||
            trimmed.equals("コンサート", ignoreCase = true) ->
            stringResource(Res.string.shelf_concerts)
        trimmed.startsWith("Shorts", ignoreCase = true) ||
            trimmed.equals("Shorts nổi bật", ignoreCase = true) ||
            trimmed.equals("ショート", ignoreCase = true) ->
            stringResource(Res.string.shelf_shorts)
        trimmed.equals("Trending", ignoreCase = true) ||
            trimmed.equals("Thịnh hành", ignoreCase = true) ||
            trimmed.equals("急上昇", ignoreCase = true) ->
            stringResource(Res.string.shelf_trending)
        else -> title
    }
}
@Composable
internal fun localizeShelfSubtitle(subtitle: String): String {
    val trimmed = subtitle.trim()
    return when {
        trimmed.equals("TOP TUNES RIGHT NOW", ignoreCase = true) ||
            trimmed.equals("Top tunes right now", ignoreCase = true) ||
            trimmed.equals("Giai điệu hàng đầu hiện nay", ignoreCase = true) ||
            trimmed.equals("注目の曲", ignoreCase = true) ->
            stringResource(Res.string.shelf_top_tunes_right_now)
        trimmed.equals("From the community", ignoreCase = true) ||
            trimmed.equals("Từ cộng đồng", ignoreCase = true) ||
            trimmed.equals("コミュニティより", ignoreCase = true) ->
            stringResource(Res.string.shelf_from_the_community)
        trimmed.equals("YouTube Charts", ignoreCase = true) ||
            trimmed.equals("Bảng xếp hạng YouTube", ignoreCase = true) ||
            trimmed.equals("YouTube チャート", ignoreCase = true) ->
            stringResource(Res.string.shelf_youtube_charts)
        else -> subtitle
    }
}

@Composable
internal fun localizeCardSubtitle(subtitle: String): String {
    if (subtitle.isBlank()) return subtitle
    val delimiter = " • "
    val parts = subtitle.split(delimiter)
    val songLabel = stringResource(Res.string.shelf_song_item)
    val singleLabel = stringResource(Res.string.shelf_single)
    val chartLabel = stringResource(Res.string.shelf_chart)
    val playlistLabel = stringResource(Res.string.playlist)
    val localizedParts = parts.map { part ->
        val trimmed = part.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        when {
            trimmed.equals("Song", ignoreCase = true) || trimmed.equals("Titre", ignoreCase = true) ||
                trimmed.equals("Bài hát", ignoreCase = true) || trimmed.equals("曲", ignoreCase = true) -> songLabel
            trimmed.equals("Single", ignoreCase = true) || trimmed.equals("Đĩa đơn", ignoreCase = true) ||
                trimmed.equals("シングル", ignoreCase = true) -> singleLabel
            trimmed.equals("Chart", ignoreCase = true) || trimmed.equals("Bảng xếp hạng", ignoreCase = true) ||
                trimmed.equals("チャート", ignoreCase = true) -> chartLabel
            trimmed.equals("Playlist", ignoreCase = true) || trimmed.equals("Danh sách phát", ignoreCase = true) ||
                trimmed.equals("再生リスト", ignoreCase = true) -> playlistLabel
            lower.endsWith(" views") || lower.endsWith(" view") || lower.endsWith(" lượt xem") ||
                lower.endsWith(" 回視聴") || lower.endsWith("回視聴") -> {
                val count = trimmed.substringBeforeLast(' ', "").trim()
                if (count.any { it.isDigit() }) stringResource(Res.string.card_views_format, count) else part
            }
            lower.endsWith(" plays") || lower.endsWith(" play") || lower.endsWith(" lượt phát") ||
                lower.endsWith(" 回再生") || lower.endsWith("回再生") -> {
                val count = trimmed.substringBeforeLast(' ', "").trim()
                if (count.any { it.isDigit() }) stringResource(Res.string.card_plays_format, count) else part
            }
            lower.endsWith(" songs") || lower.endsWith(" song") || lower.endsWith(" bài hát") ||
                lower.endsWith(" 曲") || lower.endsWith("曲") -> {
                val count = trimmed.substringBeforeLast(' ', "").trim()
                if (count.any { it.isDigit() }) stringResource(Res.string.card_songs_format, count) else part
            }
            else -> part
        }
    }
    return localizedParts.joinToString(delimiter)
}

/**
 * [leadingCard] rides at the head of the row, ahead of the content — the
 * Library tab's "New playlist" tile, which belongs among the playlists rather
 * than in a bar somewhere above them. [onItemLongPress] opens the album /
 * playlist menu, and is null only where a card points at something with no
 * track list behind it to act on.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Shelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    leadingCard: (@Composable () -> Unit)? = null,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(shelf.title, shelf.subtitle)
        val isCurrentItem = shelf.items.playingItemMatcher(currentSong)
        val isArtistShelf = shelf.title.contains("artist", ignoreCase = true) ||
            (shelf.items.isNotEmpty() && shelf.items.all { it.browseId?.startsWith("UC") == true && it.videoId == null })
        // Duplicate-safe stable keys (a shelf can list one item twice, or two
        // keyless items can share a title) — see shelfCardKeys.
        val cardKeys = shelfCardKeys(shelf.items)
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(shelf.items.size, key = { index -> cardKeys[index] }) { index ->
                val item = shelf.items[index]
                if (shelf.layout == ShelfLayout.VIDEO) {
                    VideoShelfCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = onItemLongPress?.let { { it(item) } },
                        isCurrent = isCurrentItem(item),
                        isPlaying = isCurrentItem(item) && isPlaying,
                    )
                } else if (isArtistShelf) {
                    ArtistPodCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = onItemLongPress?.let { { it(item) } },
                    )
                } else {
                    ShelfCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = onItemLongPress?.let { { it(item) } },
                        isCurrent = isCurrentItem(item),
                        isPlaying = isCurrentItem(item) && isPlaying,
                    )
                }
            }
        }
    }
}

/**
 * Artist shelf card — Apple Music treatment: a square 150dp rounded,
 * full-bleed photo with a bottom scrim and the name over it. The square box
 * matches the square channel/artist artwork exactly, so the sides are never
 * cropped. Click and long-press are kept.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistPodCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .width(150.dp)
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        ArtworkFallback(
            title = item.title,
            iconSize = 40.dp,
            modifier = Modifier.matchParentSize(),
        )
        ArtworkImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Bottom readability scrim.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0f),
                            Color.Black.copy(alpha = 0.10f),
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = localizeCardSubtitle(item.subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A music video, as the web player lays one out: the thumbnail at its own
 * 16:9 rather than cropped into a square, the title and credit under it. About
 * as tall as the square cards, so a video shelf sits in the feed's rhythm.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoShelfCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier.width(VIDEO_CARD_WIDTH),
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    // Apple Music: the 16:9 thumbnail is the card itself — rounded directly,
    // cropped to fill, with no outer panel/padding and no inner hairline frame.
    val videoShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(videoShape)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(VIDEO_ASPECT)
                .clip(videoShape)
                .background(placeholderColor),
        ) {
            ArtworkFallback(
                title = item.title,
                iconSize = 30.dp,
                modifier = Modifier.matchParentSize(),
            )
            ArtworkImage(
                model = item.thumbnailUrl.artworkAt(720),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "MV",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = Color.White,
                )
            }
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = localizeCardSubtitle(item.subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A music video's frame, or a square one when the listener asked for that — see [VideoThumbnails]. */
val VIDEO_ASPECT: Float get() = if (VideoThumbnails.square) 1f else 16f / 9f

/** Wide enough that a 16:9 card stands about as tall as a square [SHELF_CARD_WIDTH] one. */
val VIDEO_CARD_WIDTH: Dp get() = if (VideoThumbnails.square) SHELF_CARD_WIDTH else 248.dp

/**
 * A card that isn't a thing yet — the dashed "New playlist" tile at the head
 * of the Library's playlist row, sized to sit in line with the covers beside
 * it rather than as a button bolted above them.
 */
@Composable
internal fun NewShelfCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    /** A full-colour mark drawn in place of [icon], for a card that stands for a brand. */
    logo: DrawableResource? = null,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (logo != null) {
                // The mark is a disc with the bars cut out, so tinting it
                // leaves the bars clear: white on dark, black on light.
                Icon(
                    painter = painterResource(logo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(44.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A device-folder card: mesh gradient in the folder's colours with its glyph
 * on top. One composable for local music, WebDAV and SMB rather than three
 * copies of the same box.
 */
@Composable
private fun ServiceCard(colors: List<Color>, trackKey: String, icon: ImageVector) {
    val brush = remember(colors) {
        val stops = if (colors.size >= 2) colors else listOf(Color(0xFF1E3C72), Color(0xFF2A5298))
        androidx.compose.ui.graphics.Brush.linearGradient(stops)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(brush),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(40.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    /** Set on a Library playlist card that's in [AppSettings.pinnedPlaylists][com.music.kinaavi.data.settings.AppSettings.pinnedPlaylists]. */
    isPinned: Boolean = false,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    /**
     * Apple Music full-bleed card (default): no outer panel/background/hairline
     * frame and no inner image border — the cover is a rounded square cropped
     * to fill, with title/subtitle beneath it in theme colours. `false` keeps
     * the older framed panel with the cover fitted inside.
     */
    appleStyle: Boolean = true,
) {
    val frameShape = RoundedCornerShape(20.dp)
    val artShape = RoundedCornerShape(if (appleStyle) 18.dp else 14.dp)
    // Music videos carry a 16:9 thumbnail; every other cover is square. The
    // box follows the source's own aspect so a video thumbnail is never
    // cropped at its sides inside a square card.
    val artAspect = if (item.isVideo) VIDEO_ASPECT else 1f
    Column(
        modifier = modifier
            .then(
                if (appleStyle) {
                    // Only the cover is rounded — clipping the whole column
                    // trimmed the title/subtitle corners with it.
                    Modifier
                } else {
                    Modifier
                        .clip(frameShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.12f), frameShape)
                        .padding(7.dp)
                },
            )
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        // Device/local sources keep their own tile. Apple style gives them a
        // neutral surface rounded square with the existing glyph; the classic
        // framed style keeps the per-source gradient [ServiceCard].
        val localIcon: ImageVector? = when (item.browseId) {
            "local:downloads" -> KinaaviIcons.Download
            "local:all" -> Icons.Rounded.LibraryMusic
            "local:cache" -> Icons.Rounded.Cached
            "local:webdav" -> Icons.Rounded.Folder
            "local:smb" -> Icons.Rounded.Storage
            else -> null
        }
        if (localIcon != null) {
            if (appleStyle) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(artShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = localIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                }
            } else {
                val localColors = when (item.browseId) {
                    "local:downloads" -> listOf(Color(0xFF1E3C72), Color(0xFF2A5298))
                    "local:all" -> listOf(Color(0xFF134E5E), Color(0xFF71B280))
                    "local:cache" -> listOf(Color(0xFF42275A), Color(0xFF734B6D))
                    "local:webdav" -> listOf(Color(0xFF3A1C71), Color(0xFFD76D77))
                    else -> listOf(Color(0xFF0F2027), Color(0xFF2C5364))
                }
                ServiceCard(
                    colors = localColors,
                    trackKey = item.browseId.orEmpty(),
                    icon = localIcon,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(artAspect)
                    .clip(artShape)
                    .then(
                        if (appleStyle) {
                            Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                        } else {
                            Modifier
                                .border(
                                    width = 0.85.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.22f),
                                            Color.White.copy(alpha = 0.04f),
                                        ),
                                    ),
                                    shape = artShape,
                                )
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        },
                    ),
            ) {
                ArtworkFallback(
                    title = item.title,
                    iconSize = 34.dp,
                    modifier = Modifier.matchParentSize(),
                )
                com.music.kinaavi.ui.components.ArtworkImage(
                    model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
                    contentDescription = null,
                    // Apple style crops to fill the rounded square; the classic
                    // framed card fits the whole cover inside its bordered box.
                    contentScale = if (appleStyle) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isPinned) {
                Icon(
                    imageVector = KinaaviIcons.Pin,
                    contentDescription = stringResource(Res.string.pinned),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        val displaySubtitle = localizeCardSubtitle(item.subtitle)
        Text(
            text = displaySubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
