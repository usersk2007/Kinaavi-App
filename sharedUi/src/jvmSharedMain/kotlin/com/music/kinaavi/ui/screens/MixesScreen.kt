package com.music.kinaavi.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.LaunchedEffect
import com.music.kinaavi.data.model.CARD_ART_PX
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.music.kinaavi.data.model.HEADER_ART_PX
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.KeyedMix
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.UiState
import com.music.kinaavi.data.model.artworkAt
import com.music.kinaavi.sharedui.resources.Res
import com.music.kinaavi.sharedui.resources.ic_logo
import com.music.kinaavi.sharedui.resources.mixes_none
import com.music.kinaavi.sharedui.resources.mixes_yours
import com.music.kinaavi.sharedui.resources.retry
import com.music.kinaavi.ui.components.ArtworkFallback
import com.music.kinaavi.ui.components.MessageState
import com.music.kinaavi.ui.components.PAGE_GUTTER
import com.music.kinaavi.ui.components.PullToRefresh
import com.music.kinaavi.ui.components.ShelfRow
import com.music.kinaavi.ui.components.SignInBanner
import com.music.kinaavi.ui.components.contextClick
import com.music.kinaavi.ui.components.feedSkeleton
import com.music.kinaavi.ui.components.longPressMenuClickable
import com.music.kinaavi.ui.components.thumbnailBorder
import com.music.kinaavi.ui.icons.AuroraIcons
import com.music.kinaavi.ui.theme.rememberArtworkPalette
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * YouTube Music's "Mixed for you" cards, laid out the way Apple Music lays out
 * its stations rather than as the web player's one undivided grid.
 *
 * The page is a single flat list of mixes, and it sorts itself into three kinds
 * by name (see [groupMixes]): the handful of named mixes everyone gets, the
 * My Mixes made from this listener's taste, and the mood mixes. Each kind gets
 * the shape that suits how many there are and how personal they are â€” tiles,
 * a feature carousel, and a shelf per mood.
 */
private val RADIO_BOX_NAMES = listOf(
    "Tamil", "Hindi", "English", "Telugu", "Malayalam", "Kannada",
    "Punjabi", "Bengali", "Marathi", "Gujarati", "Odia", "Urdu",
    "Spanish", "Arabic", "French", "German", "Japanese", "Korean",
    "Chinese", "Russian", "Thai", "Vietnamese", "Portuguese", "All Radio",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixesScreen(
    /** The large heading, drawn where Explore and Library draw theirs; null for none. */
    title: String?,
    state: UiState<List<KeyedMix>>,
    signedIn: Boolean,
    listState: LazyListState,
    onItemClick: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** Holding a card: the playlist menu, as on Home. */
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    /** Live FM radio & podcast shelves displayed cleanly above personalized mixes. */
    radioShelves: List<HomeShelf> = emptyList(),
    /** When set ("Radio", "Podcasts", or "Live TV"), locks this screen to that dedicated Explore-style grid. */
    fixedSection: String? = null,
    spotifyConnected: Boolean = false,
    onConnectSpotify: (() -> Unit)? = null,
) {
    val sections = remember(state) { (state as? UiState.Success)?.data?.let(::groupMixes) }
    var selectedSection by rememberSaveable(fixedSection) { mutableStateOf(fixedSection ?: "Radio") }
    var activeBoxTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var boxShelves by remember(selectedSection, activeBoxTitle) { mutableStateOf<List<HomeShelf>>(emptyList()) }
    var boxLoading by remember(selectedSection, activeBoxTitle) { mutableStateOf(false) }
    var searchOrM3uInput by rememberSaveable(selectedSection) { mutableStateOf("") }
    var searchResults by remember(selectedSection) { mutableStateOf<List<ShelfItem>>(emptyList()) }
    var searchLoading by remember(selectedSection) { mutableStateOf(false) }
    var customM3uUrlToLoad by remember(selectedSection) { mutableStateOf<String?>(null) }
    var spotifySyncedShelves by remember(selectedSection, spotifyConnected) { mutableStateOf<List<HomeShelf>>(emptyList()) }
    var podcastArtworkShelves by remember(selectedSection) { mutableStateOf<List<HomeShelf>>(emptyList()) }

    LaunchedEffect(selectedSection, spotifyConnected) {
        if (selectedSection == "Podcasts") {
            // Always load "All" so language boxes get cover art; the synced
            // (Spotify-titled) shelves themselves only display when connected.
            val all = runCatching {
                com.music.kinaavi.data.radio.PodcastClient.loadPodcastsByLanguage("All")
            }.getOrDefault(emptyList())
            podcastArtworkShelves = all
            spotifySyncedShelves = if (spotifyConnected) {
                all.filter { it.title.contains("Spotify", ignoreCase = true) }
            } else {
                emptyList()
            }
        } else {
            spotifySyncedShelves = emptyList()
            podcastArtworkShelves = emptyList()
        }
    }

    LaunchedEffect(selectedSection, searchOrM3uInput, customM3uUrlToLoad) {
        val q = searchOrM3uInput.trim()
        if (selectedSection == "Podcasts") {
            if (!customM3uUrlToLoad.isNullOrBlank()) {
                searchLoading = true
                searchResults = com.music.kinaavi.data.radio.PodcastClient.searchPodcasts(customM3uUrlToLoad!!)
                searchLoading = false
                customM3uUrlToLoad = null
            } else if (q.length >= 2) {
                kotlinx.coroutines.delay(250)
                searchLoading = true
                val rssResults = com.music.kinaavi.data.radio.PodcastClient.searchPodcasts(q)
                val spotifyResults = runCatching {
                    com.music.kinaavi.data.radio.PodcastClient.searchSpotifyShows(q)
                }.getOrDefault(emptyList())
                searchResults = (spotifyResults + rssResults).distinctBy { it.title.lowercase() }
                searchLoading = false
            } else {
                searchResults = emptyList()
                searchLoading = false
            }
        } else if (selectedSection == "Live TV") {
            if (!customM3uUrlToLoad.isNullOrBlank()) {
                boxLoading = true
                boxShelves = com.music.kinaavi.data.radio.IptvClient.loadCustomIptvUrl(customM3uUrlToLoad!!)
                boxLoading = false
                customM3uUrlToLoad = null
            } else if (q.length >= 2 && !q.startsWith("http")) {
                kotlinx.coroutines.delay(250)
                searchLoading = true
                searchResults = com.music.kinaavi.data.radio.IptvClient.searchIptv(q)
                searchLoading = false
            } else {
                searchResults = emptyList()
                searchLoading = false
            }
        }
    }

    val platformContext = LocalPlatformContext.current
    LaunchedEffect(boxShelves, searchResults, spotifySyncedShelves) {
        val urls = (boxShelves.flatMap { it.items } + searchResults + spotifySyncedShelves.flatMap { it.items })
            .mapNotNull { it.thumbnailUrl }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
            .take(36)
        val loader = SingletonImageLoader.get(platformContext)
        urls.forEach { url ->
            loader.enqueue(ImageRequest.Builder(platformContext).data(url).build())
        }
    }

    LaunchedEffect(selectedSection, activeBoxTitle, radioShelves) {
        val box = activeBoxTitle
        if (box == null) {
            if (customM3uUrlToLoad.isNullOrBlank()) boxShelves = emptyList()
            boxLoading = false
            return@LaunchedEffect
        }
        boxLoading = true
        boxShelves = when (selectedSection) {
            "Radio" -> {
                val curated = radioShelves.filter { shelf ->
                    val lower = shelf.title.lowercase()
                    "podcast" !in lower && "tv" !in lower && "iptv" !in lower &&
                        com.music.kinaavi.data.radio.RadioBrowserClient.matchesRegion(shelf.title, box)
                }
                if (box.equals("All Radio", ignoreCase = true)) {
                    curated
                } else {
                    // Language-first: dedicated bylanguage shelf on top, then
                    // the curated/regional FM shelves that match the language.
                    val languageShelves = runCatching {
                        com.music.kinaavi.data.radio.RadioBrowserClient.loadLanguageRadioShelves(box)
                    }.getOrDefault(emptyList())
                    val curatedTitles = curated.map { it.title.lowercase() }.toHashSet()
                    languageShelves + curated.filter { it.title.lowercase() !in curatedTitles }
                }
            }
            "Podcasts" -> com.music.kinaavi.data.radio.PodcastClient.loadPodcastsByLanguage(box)
            "Live TV" -> {
                val url = com.music.kinaavi.data.radio.IptvClient.IPTV_CATEGORIES
                    .firstOrNull { it.first == box }?.second
                if (url != null) com.music.kinaavi.data.radio.IptvClient.loadIptvCategory(box, url) else emptyList()
            }
            else -> emptyList()
        }
        boxLoading = false
    }
    val savedSectionShelves = remember(selectedSection, boxShelves, searchResults, activeBoxTitle) {
        if (activeBoxTitle != null || searchResults.isNotEmpty()) emptyList()
        else when (selectedSection) {
            "Podcasts" -> listOfNotNull(com.music.kinaavi.data.radio.PodcastClient.getSavedPodcastShelf())
            "Live TV" -> com.music.kinaavi.data.radio.IptvClient.getSavedIptvShelves()
            else -> emptyList()
        }
    }

    val boxArtwork = remember(selectedSection, radioShelves, savedSectionShelves, spotifySyncedShelves) {
        val byBox = mutableMapOf<String, String>()
        fun firstArt(items: List<ShelfItem>): String? =
            items.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
        when (selectedSection) {
            "Radio" -> radioShelves
                .filter { shelf ->
                    val lower = shelf.title.lowercase()
                    "podcast" !in lower && "tv" !in lower && "iptv" !in lower
                }
                .forEach { shelf ->
                    RADIO_BOX_NAMES.forEach { name ->
                        if (name !in byBox &&
                            com.music.kinaavi.data.radio.RadioBrowserClient.matchesRegion(shelf.title, name)
                        ) {
                            firstArt(shelf.items)?.let { byBox[name] = it }
                        }
                    }
                }
            "Podcasts" -> (savedSectionShelves + spotifySyncedShelves + podcastArtworkShelves).forEach { shelf ->
                com.music.kinaavi.data.radio.PodcastClient.WORLD_LANGUAGES.forEach { (lang, _) ->
                    if (lang !in byBox && shelf.title.contains(lang, ignoreCase = true)) {
                        firstArt(shelf.items)?.let { byBox[lang] = it }
                    }
                }
            }
            "Live TV" -> savedSectionShelves.forEach { shelf ->
                com.music.kinaavi.data.radio.IptvClient.IPTV_CATEGORIES.forEach { (name, _, _) ->
                    if (name !in byBox && shelf.title.contains(name.substringBefore(" TV"), ignoreCase = true)) {
                        firstArt(shelf.items)?.let { byBox[name] = it }
                    }
                }
            }
        }
        byBox
    }

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            if (fixedSection != null) {
                item(key = "kinaavi_brand") {
                    HomeTitle(title = "Kinaavi")
                }
            }
            if (title != null) {
                item(key = "title") {
                    Text(
                        text = title,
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
            }
            if (fixedSection == null) {
                item(key = "live_hub_tabs") {
                    val hubTabs = listOf(
                        Triple("Radio", "Radio", Color(0xFF7A8B99)),
                        Triple("Podcasts", "Podcasts", Color(0xFFC9A227)),
                        Triple("Live TV", "Live TV", Color(0xFFB0764F)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PAGE_GUTTER)
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        hubTabs.forEach { (key, label, accent) ->
                            val active = selectedSection == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (active) accent.copy(alpha = 0.24f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                                    )
                                    .border(
                                        width = if (active) 1.2.dp else 0.75.dp,
                                        color = if (active) accent else Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable {
                                        selectedSection = key
                                        activeBoxTitle = null
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (selectedSection == "Podcasts" || selectedSection == "Live TV") {
                item(key = "section_bar_$selectedSection") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PAGE_GUTTER)
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = searchOrM3uInput,
                            onValueChange = { searchOrM3uInput = it },
                            placeholder = {
                                Text(
                                    if (selectedSection == "Podcasts") "Search podcasts, audiobooks, Spotify/RSS URL..."
                                    else "Search world TV channels or paste M3U link...",
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(
                            onClick = {
                                val clean = searchOrM3uInput.trim()
                                if (clean.isNotBlank()) {
                                    customM3uUrlToLoad = clean
                                    if (selectedSection == "Live TV" && clean.startsWith("http", ignoreCase = true)) {
                                        activeBoxTitle = "Custom IPTV"
                                    }
                                }
                            },
                        ) { Text(if (selectedSection == "Podcasts") "Load / Save" else "Load") }
                    }
                }
            }
            if (selectedSection == "Podcasts" && onConnectSpotify != null && !spotifyConnected) {
                item(key = "spotify_sync_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PAGE_GUTTER)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (spotifyConnected) 0.16f else 0.24f))
                            .border(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .clickable(onClick = onConnectSpotify)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (spotifyConnected) "Spotify Connected Â· Podcasts Synced" else "Connect Spotify Account",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (spotifyConnected) "Tap to re-sync or switch Spotify account" else "Sign in to sync your Spotify shows, history & search",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (spotifyConnected) "Sync" else "Sign In",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            // Spotify-synced podcasts sit at the top of the Podcasts section —
            // in the dedicated Podcast tab as well as the hub. (Previously gated
            // to the hub only, so the Podcast tab never showed them at all.)
            if (selectedSection == "Podcasts" && activeBoxTitle == null && spotifySyncedShelves.isNotEmpty()) {
                spotifySyncedShelves.forEachIndexed { idx, spShelf ->
                    item(key = "sp_synced_hdr_$idx") {
                        Text(
                            text = spShelf.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                        )
                    }
                    spShelf.items.chunked(3).forEachIndexed { rIdx, rowItems ->
                        item(key = "sp_synced_grid_${idx}_$rIdx") {
                            ThreeColumnGridRow(
                                items = rowItems,
                                onItemClick = onItemClick,
                                onItemLongPress = onItemLongPress,
                                fallbackIcon = AuroraIcons.PodcastMic,
                            )
                        }
                    }
                }
            }
            if ((selectedSection == "Podcasts" || selectedSection == "Live TV") && searchLoading) {
                item(key = "section_search_loading_$selectedSection") {
                    Box(modifier = Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
            }
            if ((selectedSection == "Podcasts" || selectedSection == "Live TV") && searchResults.isNotEmpty()) {
                item(key = "section_search_results_hdr_$selectedSection") {
                    Text(
                        text = if (selectedSection == "Podcasts") "Podcast & Spotify Results (${searchResults.size})" else "Live TV Search Results (${searchResults.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                    )
                }
                searchResults.chunked(3).forEachIndexed { rowIdx, rowItems ->
                    item(key = "search_grid_${selectedSection}_$rowIdx") {
                        ThreeColumnGridRow(
                            items = rowItems,
                            onItemClick = onItemClick,
                            onItemLongPress = onItemLongPress,
                            fallbackIcon = when (selectedSection) {
                                "Live TV" -> AuroraIcons.TvMonitor
                                "Radio" -> AuroraIcons.RadioTower
                                else -> AuroraIcons.PodcastMic
                            },
                        )
                    }
                }
            }

            if (savedSectionShelves.isNotEmpty() && (fixedSection == null || fixedSection == selectedSection)) {
                savedSectionShelves.forEachIndexed { idx, sShelf ->
                    item(key = "saved_hdr_${selectedSection}_$idx") {
                        Text(
                            text = sShelf.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                        )
                    }
                    sShelf.items.take(9).chunked(3).forEachIndexed { rIdx, rowItems ->
                        item(key = "saved_grid_${selectedSection}_${idx}_$rIdx") {
                            ThreeColumnGridRow(
                                items = rowItems,
                                onItemClick = onItemClick,
                                onItemLongPress = onItemLongPress,
                                fallbackIcon = when (selectedSection) {
                                    "Live TV" -> AuroraIcons.TvMonitor
                                    "Radio" -> AuroraIcons.RadioTower
                                    else -> AuroraIcons.PodcastMic
                                },
                            )
                        }
                    }
                }
            }

            if (activeBoxTitle == null) {
                val boxes: List<Pair<String, Color>> = when (selectedSection) {
                    "Radio" -> RADIO_BOX_NAMES.mapIndexed { idx, name ->
                        val palette = listOf(
                            Color(0xFF7D8C6F), Color(0xFFC9A227), Color(0xFF7A8B99),
                            Color(0xFFA9714B), Color(0xFF8B7D6B), Color(0xFF87748F),
                        )
                        name to palette[idx % palette.size]
                    }
                    "Podcasts" -> com.music.kinaavi.data.radio.PodcastClient.WORLD_LANGUAGES.mapIndexed { idx, (lang, _) ->
                        val palette = listOf(Color(0xFF7D8C6F), Color(0xFF7A8B99), Color(0xFFC9A227), Color(0xFFA9714B), Color(0xFF87748F))
                        lang to palette[idx % palette.size]
                    }
                    "Live TV" -> com.music.kinaavi.data.radio.IptvClient.TV_LANGUAGE_BOXES.map { (name, _, hex) ->
                        val parsed = runCatching { Color(hex.removePrefix("#").toLong(16) or 0xFF000000L) }.getOrDefault(Color(0xFF38BDF8))
                        name to parsed
                    }
                    else -> emptyList()
                }
                // Three-column vertical language boxes, Explore-style: grid of
                // boxes — these are all the tab shows first.
                boxes.chunked(3).forEachIndexed { rowIdx, rowBoxes ->
                    item(key = "boxes_row_${selectedSection}_$rowIdx") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PAGE_GUTTER)
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowBoxes.forEach { (boxName, boxAccent) ->
                                val artworkUrl = boxArtwork[boxName]
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { activeBoxTitle = boxName },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(
                                                        boxAccent.copy(alpha = 0.34f),
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                                    ),
                                                ),
                                            )
                                            .border(0.9.dp, boxAccent.copy(alpha = 0.55f), RoundedCornerShape(20.dp)),
                                        contentAlignment = Alignment.BottomStart,
                                    ) {
                                        if (artworkUrl != null) {
                                            AsyncImage(
                                                model = artworkUrl,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.62f),
                                                            ),
                                                        ),
                                                    ),
                                            )
                                        }
                                        // Owner: no forced symbol on art-less boxes —
                                        // plain gradient + label only.
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = boxName,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (artworkUrl != null) Color.White else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = when (selectedSection) {
                                                    "Radio" -> "Live FM & web radio"
                                                    "Podcasts" -> "Shows & episodes"
                                                    else -> "Live channels"
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                                color = if (artworkUrl != null) Color.White.copy(alpha = 0.85f)
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                        Icon(
                                            AuroraIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = if (artworkUrl != null) Color.White.copy(alpha = 0.9f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 10.dp)
                                                .size(18.dp),
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowBoxes.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                item(key = "boxes_end_spacer") { Spacer(Modifier.height(8.dp)) }
            } else {
                item(key = "box_back_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { activeBoxTitle = null }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text("â† All $selectedSection", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(
                            text = activeBoxTitle.orEmpty(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (boxLoading) {
                    item(key = "box_loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    }
                } else if (boxShelves.isEmpty()) {
                    item(key = "box_empty") {
                        MessageState(
                            "No playable streams loaded for $activeBoxTitle",
                            actionLabel = "Back",
                            onAction = { activeBoxTitle = null },
                        )
                    }
                } else {
                    boxShelves.forEachIndexed { index, radioShelf ->
                        item(key = "box_hdr_${selectedSection}_${activeBoxTitle}_${radioShelf.title}_$index") {
                            Text(
                                text = radioShelf.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                            )
                        }
                        radioShelf.items.chunked(3).forEachIndexed { rowIdx, rowItems ->
                            item(key = "box_grid_${selectedSection}_${activeBoxTitle}_${index}_$rowIdx") {
                                ThreeColumnGridRow(
                                    items = rowItems,
                                    onItemClick = onItemClick,
                                    onItemLongPress = onItemLongPress,
                                    fallbackIcon = when (selectedSection) {
                                        "Live TV" -> AuroraIcons.TvMonitor
                                        "Radio" -> AuroraIcons.RadioTower
                                        else -> AuroraIcons.PodcastMic
                                    },
                                )
                            }
                        }
                    }
                }
            }
            if (fixedSection == null || fixedSection == "Mixes") {
                // Personalized YouTube Music mixes require account authentication.
                if (!signedIn) {
                    item(key = "sign-in") { SignInBanner(onSignIn = onSignIn) }
                } else {
                    when (state) {
                        is UiState.Loading -> feedSkeleton()
                        is UiState.Error -> item(key = "error") {
                            MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                        }
                        is UiState.Success -> {
                            if (sections == null || sections.isEmpty) {
                                item(key = "empty") { MessageState(stringResource(Res.string.mixes_none)) }
                            } else {
                                if (sections.stations.isNotEmpty()) {
                                    item(key = "stations") {
                                        StationGrid(sections.stations, onItemClick, onItemLongPress)
                                    }
                                }
                                if (sections.yours.isNotEmpty()) {
                                    item(key = "yours") {
                                        FeatureCarousel(
                                            title = stringResource(Res.string.mixes_yours),
                                            items = sections.yours,
                                            onItemClick = onItemClick,
                                            onItemLongPress = onItemLongPress,
                                        )
                                    }
                                }
                                // A shelf per mood, its Supermix first â€” Home's own shelf,
                                // so these rows read exactly like the feed's.
                                sections.moods.forEach { mood ->
                                    item(key = "mood:${mood.key}") {
                                        Shelf(
                                            shelf = HomeShelf(title = mood.name, items = mood.items),
                                            onItemClick = onItemClick,
                                            onItemLongPress = onItemLongPress,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThreeColumnGridRow(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    fallbackIcon: ImageVector = AuroraIcons.MusicNote,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { item ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .longPressMenuClickable(
                        onClick = { onItemClick(item) },
                        onLongClick = onItemLongPress?.let { { it(item) } },
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .thumbnailBorder(RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtworkFallback(
                        title = item.title,
                        icon = fallbackIcon,
                        iconSize = 34.dp,
                        modifier = Modifier.matchParentSize(),
                    )
                    // Fit, not Crop: a TV channel logo or a wide podcast cover
                    // letterboxes whole over the generated wash instead of
                    // being centre-cropped into an unreadable slice.
                    AsyncImage(
                        model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        repeat(3 - items.size) {
            Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * The named mixes as square tiles, three across (six on a wide screen), the
 * way Apple Music opens with its stations.
 */
@Composable
private fun StationGrid(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER)
            .padding(bottom = 26.dp),
    ) {
        val columns = if (maxWidth >= WIDE_GRID_WIDTH) 6 else 3
        Column(verticalArrangement = Arrangement.spacedBy(TILE_SPACING)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(TILE_SPACING)) {
                    row.forEach { item ->
                        StationTile(
                            item = item,
                            onClick = { onItemClick(item) },
                            onLongPress = onItemLongPress?.let { { it(item) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // Keeps a short last row's tiles the same size as the rest.
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * One named mix, as a station: its artwork blurred down to colour alone, the
 * Kinaavi mark in the middle, and its name along the foot.
 *
 * The blur is had twice over. The artwork is loaded tiny, so stretching it to
 * the tile already loses every edge â€” which is the whole effect on Android
 * below 12, where [blur] draws nothing. On 12 and up the blur on top smooths
 * the stretched pixels into a wash. It is scaled past the tile so the blur's
 * soft rim falls outside the clip.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StationTile(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(TILE_CORNER)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .thumbnailBorder(shape)
            .background(Color.Black)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        ArtworkFallback(
            title = item.title,
            iconSize = 36.dp,
            modifier = Modifier.matchParentSize(),
        )
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(38.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
        )
    }
}

/**
 * Cards a size up from Home's, each with its caption on a band tinted from its
 * own artwork â€” Apple Music's On Air Now, at a fixed width so a tablet shows
 * more of them rather than the same few blown up.
 */
@Composable
private fun FeatureCarousel(
    title: String,
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(title)
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(items, key = { it.browseId ?: it.title }) { item ->
                FeatureCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = onItemLongPress?.let { { it(item) } },
                    modifier = Modifier.width(FEATURE_CARD_WIDTH),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeatureCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = rememberArtworkPalette(item.thumbnailUrl, artPx = HEADER_ART_PX)
    val shape = RoundedCornerShape(FEATURE_CORNER)
    Column(
        modifier = modifier
            .clip(shape)
            .thumbnailBorder(shape)
            .background(palette.wash)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            ArtworkFallback(
                title = item.title,
                iconSize = 44.dp,
                modifier = Modifier.matchParentSize(),
            )
            AsyncImage(
                model = item.thumbnailUrl.artworkAt(HEADER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = localizeCardSubtitle(item.subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                // Two lines held even when the credit is short, so every card
                // in the row stands the same height.
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One mood's mixes: its Supermix first, then the numbered ones in order.
 *
 * @property key the mood's English name, lower-case â€” stable across languages.
 * @property name the heading, in the language the mixes are shown in.
 */
internal data class MoodMixes(val key: String, val name: String, val items: List<ShelfItem>)

/** The mixes sorted into the page's three kinds; see [groupMixes]. */
internal class MixSections(
    val stations: List<ShelfItem>,
    val yours: List<ShelfItem>,
    val moods: List<MoodMixes>,
) {
    val isEmpty: Boolean get() = stations.isEmpty() && yours.isEmpty() && moods.isEmpty()
}

/**
 * Sorts the "Mixed for you" cards by name, since the page itself lists them in
 * one undivided run.
 *
 * Sorted by each card's English title, which says what kind of mix it is in
 * every language the app is shown in; the cards keep their own titles to show.
 *
 * - The named mixes ([SIGNATURE_MIXES]) become the tiles, in a fixed order.
 * - A mood's mixes â€” "Feel Good Supermix", "Feel Good Mix 1", "Feel Good Mix
 *   2" â€” are gathered under the name in front of them, in the order the page
 *   first names each mood; the heading is worked out from the shown titles
 *   (see [moodHeading]).
 * - Everything else is the listener's own: the My Mixes, which YouTube titles
 *   by what they sound like ("Modern Punjabi Beats") rather than by number.
 */
internal fun groupMixes(mixes: List<KeyedMix>): MixSections {
    val unique = mixes.distinctBy { it.item.browseId ?: it.item.title }
    val stations = mutableListOf<Pair<Int, ShelfItem>>()
    val yours = mutableListOf<ShelfItem>()
    // Keyed by the lower-cased English name; the value keeps the English
    // name as the page first spelled it. A Supermix sorts ahead of the
    // numbered mixes, as number zero.
    val moods = LinkedHashMap<String, Pair<String, MutableList<Pair<Int, ShelfItem>>>>()
    fun addMood(name: String, order: Int, item: ShelfItem) {
        moods.getOrPut(name.lowercase()) { name to mutableListOf() }.second += order to item
    }
    unique.forEach { mix ->
        val key = mix.englishTitle.trim()
        val rank = SIGNATURE_MIXES.indexOf(key.lowercase())
        val supermix = MOOD_SUPERMIX.matchEntire(key)
        val numbered = NUMBERED_MIX.matchEntire(key)
        when {
            rank >= 0 -> stations += rank to mix.item
            supermix != null -> addMood(supermix.groupValues[1], 0, mix.item)
            numbered != null && !numbered.groupValues[1].equals("My", ignoreCase = true) ->
                addMood(numbered.groupValues[1], numbered.groupValues[2].toInt(), mix.item)
            else -> yours += mix.item
        }
    }
    val englishByItem = unique.associate { it.item to it.englishTitle.trim() }
    return MixSections(
        stations = stations.sortedBy { it.first }.map { it.second },
        yours = yours,
        moods = moods.map { (key, entry) ->
            val (englishName, members) = entry
            val sorted = members.sortedBy { it.first }
            MoodMixes(
                key = key,
                name = moodHeading(englishName, sorted, englishByItem),
                items = sorted.map { it.second },
            )
        },
    )
}

/**
 * A mood row's heading, in the language its mixes are shown in.
 *
 * Shown in English, it is the mood's own name ("Feel Good"). In any other
 * language there is no word list to look the mood up in, so it is read off
 * the mixes themselves: what their shown titles have in common up to the
 * number â€” "Chill-Mix 1" and "Chill-Mix 2" give "Chill-Mix", "Mix DÃ©tente 1"
 * and "Mix DÃ©tente 2" give "Mix DÃ©tente". Wherever the language puts the
 * mood's name, the numbered mixes all carry it and differ only in the number.
 * With one numbered mix, its title loses the number; with none, the
 * Supermix's title is the heading as it stands.
 */
private fun moodHeading(
    englishName: String,
    members: List<Pair<Int, ShelfItem>>,
    englishByItem: Map<ShelfItem, String>,
): String {
    val shownInEnglish = members.all { (_, item) -> item.title.trim() == englishByItem[item] }
    if (shownInEnglish) return englishName
    val numbered = members.filter { it.first > 0 }.map { it.second.title.trim() }
    val heading = when {
        numbered.size >= 2 -> numbered.reduce { acc, title -> acc.commonPrefixWith(title) }
        numbered.size == 1 -> numbered.single()
        else -> members.firstOrNull()?.second?.title?.trim().orEmpty()
    }.trimEnd { !it.isLetter() }
    // Too little left to name anything â€” titles that differ before the
    // number does. The first mix's own title still says which mood it is.
    return heading.takeIf { it.length >= 2 }
        ?: members.firstOrNull()?.second?.title?.trim()
        ?: englishName
}

/** The named mixes' English titles, lower-case, in the order the tiles show them. */
private val SIGNATURE_MIXES = listOf(
    "my supermix", "discover mix", "new release mix", "replay mix", "archive mix", "liked music",
)

/** "Feel Good Supermix" â†’ "Feel Good". "My Supermix" is a tile, matched before this. */
private val MOOD_SUPERMIX = Regex("""^(.+?)\s+supermix$""", RegexOption.IGNORE_CASE)

/** "Feel Good Mix 2" â†’ "Feel Good", 2. */
private val NUMBERED_MIX = Regex("""^(.+?)\s+mix\s*(\d+)$""", RegexOption.IGNORE_CASE)

private val TILE_SPACING = 12.dp
private val TILE_CORNER = 18.dp
private val WIDE_GRID_WIDTH = 600.dp

/** Small enough that stretching it to a tile leaves only colour. */
private const val TILE_BLUR_ART_PX = 48
private val TILE_BLUR_RADIUS = 24.dp

/** How far past the tile the blurred art is drawn, so its soft rim is clipped off. */
private const val TILE_BLUR_OVERSCAN = 1.5f
private const val TILE_VEIL_ALPHA = 0.18f

/** The mark's width against the tile's. */
private const val TILE_LOGO_FRACTION = 0.42f

/** ic_logo's viewport, 730 x 484 â€” see HomeTitle. */
private const val LOGO_ASPECT = 730f / 484f

/** One fixed width on every screen; about one and a half Home cards. */
private val FEATURE_CARD_WIDTH = 248.dp
private val FEATURE_CORNER = 20.dp
