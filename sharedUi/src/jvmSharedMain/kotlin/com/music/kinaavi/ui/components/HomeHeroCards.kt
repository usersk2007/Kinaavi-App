package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.kinaavi.data.AppleArtistPhotos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.artworkAt
import com.music.kinaavi.ui.icons.KinaaviIcons
import com.music.kinaavi.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Artwork image with a thumbnail fallback chain: when a high-size YouTube
 * rendition 404s (old/low-res uploads lack sd/maxres), retry once with
 * `hqdefault`, which every video has — instead of leaving a blank box.
 */
@Composable
fun ArtworkImage(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Crop,
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null,
) {
    var url by remember(model) { mutableStateOf(model) }
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        contentScale = contentScale,
        colorFilter = colorFilter,
        modifier = modifier,
        onError = {
            val current = url
            if (current != null && ("maxresdefault" in current || "sddefault" in current)) {
                url = current
                    .replace("maxresdefault", "hqdefault")
                    .replace("sddefault", "hqdefault")
            }
        },
    )
}

/**
 * New Releases card (Apple Music style): a square, full-bleed rounded cover
 * with the title and artist BELOW it in theme colours. Shown in the horizontal
 * New Releases row (see [HomeHeroStack]).
 */
@Composable
fun HomeNewReleaseCard(
    item: ShelfItem,
    eyebrow: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            ArtworkImage(
                model = item.thumbnailUrl.artworkAt(512),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = KinaaviIcons.Play,
                    contentDescription = stringResource(Res.string.hero_play),
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = eyebrow.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Jan 1–7 Replay card: vertical full-height card, cover art at top, 7-day chips below. */
@Composable
fun HomeReplayWeekCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(210.dp),
        ) {
            artworkUrl?.let {
                AsyncImage(
                    model = it.artworkAt(900),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } ?: Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.30f),
                                Color.Black.copy(alpha = 0.82f),
                            ),
                        ),
                    ),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF8B5CF6)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = KinaaviIcons.Play,
                    contentDescription = stringResource(Res.string.hero_play),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..7).map { day ->
                    Box(
                        Modifier
                            .weight(1f)
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = day.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeHeroStack(
    spotlights: List<ShelfItem> = emptyList(),
    newReleases: List<ShelfItem> = emptyList(),
    deepCuts: List<ShelfItem> = emptyList(),
    tastePulseDetail: String,
    replayArtwork: String?,
    onItemClick: (ShelfItem) -> Unit,
    onOpenReplay: () -> Unit,
    modifier: Modifier = Modifier,
    /** Seasonal only: the Jan 1–7 Replay card is a separate card shown in its
     *  window (via the caller's month-end/year-end gate), never a permanent tile. */
    showReplayWeek: Boolean = false,
) {
    // Apple Music "Listen Now" layout: every hero group is its own
    // left-to-right row of tall, full-bleed portrait cards. Nothing is stacked
    // as a full-width banner column.
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (spotlights.isNotEmpty()) {
            HeroPortraitRow(
                heroes = spotlights,
                eyebrow = stringResource(Res.string.hero_artist_spotlight),
                keyPrefix = "hero_spotlight_",
                onItemClick = onItemClick,
            )
        }
        if (newReleases.isNotEmpty()) {
            com.music.kinaavi.ui.screens.SectionHeader(
                title = stringResource(Res.string.hero_new_releases),
            )
            val releases = newReleases.distinctBy { it.videoId ?: it.browseId ?: it.title }
            LazyRow(
                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(releases, key = { "hero_new_release_" + (it.videoId ?: it.browseId ?: it.title) }) { release ->
                    HomeNewReleaseCard(
                        item = release,
                        eyebrow = stringResource(Res.string.hero_new_releases),
                        onClick = { onItemClick(release) },
                        modifier = Modifier.width(170.dp),
                    )
                }
            }
        }
        if (deepCuts.isNotEmpty()) {
            HeroPortraitRow(
                heroes = deepCuts,
                eyebrow = stringResource(Res.string.hero_deep_cuts),
                keyPrefix = "hero_deep_cut_",
                onItemClick = onItemClick,
            )
        }
        if (showReplayWeek) {
            HomeReplayWeekCard(
                title = stringResource(Res.string.replay_2026_week),
                subtitle = stringResource(Res.string.replay_2026_week_subtitle),
                artworkUrl = replayArtwork,
                onClick = onOpenReplay,
                modifier = Modifier
                    .padding(horizontal = PAGE_GUTTER)
                    .fillMaxWidth(),
            )
        }
    }
}

/**
 * A left-to-right row of tall (220×300dp) full-bleed hero cards. Artist
 * spotlights and deep cuts share it; keys are stable and duplicates collapsed
 * so a repeated shelf entry cannot crash the lazy row.
 */
@Composable
private fun HeroPortraitRow(
    heroes: List<ShelfItem>,
    eyebrow: String,
    keyPrefix: String,
    onItemClick: (ShelfItem) -> Unit,
) {
    val unique = heroes.distinctBy { it.browseId ?: it.videoId ?: it.title }
    LazyRow(
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(unique, key = { keyPrefix + (it.browseId ?: it.videoId ?: it.title) }) { hero ->
            HomeSpotlightHero(
                item = hero,
                eyebrow = eyebrow,
                onClick = { onItemClick(hero) },
                modifier = Modifier
                    .width(220.dp)
                    .height(300.dp),
            )
        }
    }
}

// ── legacy cards kept for other callers ──────────────────────────────────────

@Composable
fun HomeSpotlightHero(
    item: ShelfItem,
    eyebrow: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    // Real artist photo (owner: Sai Abhyankkar's face, not his song cover):
    // loaded per card by artist name, falling back to the feed artwork.
    var artistPhoto by remember(item.browseId, item.title) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.browseId, item.title) {
        artistPhoto = runCatching { AppleArtistPhotos.directPhotoFor(item.title) }.getOrNull()
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Portrait card in the horizontal hero carousel; the caller sets
            // width+height (270×400dp). Was a horizontal 16:10 banner, then a
            // full-width vertical stack card (owner: Apple-like arrangement).
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        ArtworkImage(
            model = (artistPhoto ?: item.thumbnailUrl).artworkAt(660),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.28f),
                            Color.Black.copy(alpha = 0.82f),
                        ),
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = KinaaviIcons.Play,
                        contentDescription = stringResource(Res.string.hero_play),
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(
                    text = stringResource(Res.string.hero_play),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun HomeTastePulseCard(
    headline: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = KinaaviIcons.PrismSparkle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = headline,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
