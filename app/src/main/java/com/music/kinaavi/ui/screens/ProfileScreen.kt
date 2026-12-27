package com.music.kinaavi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import com.music.kinaavi.auth.GoogleAccountSession
import com.music.kinaavi.auth.YouTubeProfile
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.stats.RankedEntry
import com.music.kinaavi.data.stats.RankedSong
import com.music.kinaavi.data.stats.ReplaySummary
import com.music.kinaavi.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import com.music.kinaavi.ui.components.optimizedHazeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.kinaavi.data.settings.AppSettings

/**
 * The dedicated profile page: identity, connected accounts (Google + Spotify PKCE),
 * local library size, favorite languages, and the Replay story deck.
 *
 * Data is passed in by the caller (MainActivity/ViewModel) so this stays a pure
 * composable shell; nothing here reaches the network or the filesystem.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun ProfileScreen(
    userName: String,
    userAvatar: String?,
    onBack: () -> Unit,
    googleAccounts: List<GoogleAccountSession> = emptyList(),
    activeAccountId: String? = null,
    activeProfileId: String? = null,
    onSelectProfile: (GoogleAccountSession, YouTubeProfile) -> Unit = { _, _ -> },
    onAddAccount: () -> Unit = {},
    onRemoveAccount: (GoogleAccountSession) -> Unit = {},
    onSwitchAccount: () -> Unit = {},
    spotifyConnected: Boolean,
    onConnectSpotify: () -> Unit = {},
    libraryCount: Long = 0,
    favoriteLanguages: List<String> = emptyList(),
    replaySummary: ReplaySummary? = null,
    onShareReplay: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsState()
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    val material = HazeMaterials.thin(surface)
    val style = remember(material, dark) {
        HazeStyle(
            backgroundColor = material.backgroundColor,
            tints = material.tints + HazeTint(
                if (dark) Color.Black.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.40f),
            ),
            blurRadius = material.blurRadius,
            noiseFactor = material.noiseFactor,
            fallbackTint = material.fallbackTint,
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // ---- Header with back ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .then(
                    if (reduceDynamicBlur) Modifier.background(surface)
                    else Modifier.optimizedHazeEffect(state = hazeState, style = style)
                )
                .border(
                    0.5.dp,
                    if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f),
                    RoundedCornerShape(20.dp),
                )
                .clip(RoundedCornerShape(20.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clickable(onClick = onBack)) {
                IconBack()
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = userName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (userAvatar != null) {
                AsyncImage(userAvatar, null, Modifier.size(44.dp).clip(CircleShape))
            } else {
                AvatarMonogram(userName, Modifier.size(44.dp))
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- Sections ----
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            item { SectionTitle("Connected accounts") }
            item {
                ConnectedAccountsRow(
                    accounts = googleAccounts,
                    activeAccountId = activeAccountId,
                    activeProfileId = activeProfileId,
                    onSelect = onSelectProfile,
                    onAdd = onAddAccount,
                    onRemove = onRemoveAccount,
                    onSwitch = onSwitchAccount,
                    spotifyConnected = spotifyConnected,
                    onConnectSpotify = onConnectSpotify,
                )
            }

            item { Spacer(Modifier.height(8.dp)) }
            item { SectionTitle("Library") }
            item {
                LibraryRow(count = libraryCount, favoriteLanguages = favoriteLanguages)
            }

            item { Spacer(Modifier.height(8.dp)) }
            item { SectionTitle("Replay") }
            item {
                ReplayStoryDeck(
                    summary = replaySummary,
                    onShare = onShareReplay,
                )
            }

            item { Spacer(Modifier.height(8.dp)) }
            item {
                SettingsActionRow(
                    label = "Settings",
                    icon = SfIcons.Settings,
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun IconBack() {
    androidx.compose.material3.Icon(
        imageVector = SfIcons.ArrowBack,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun AvatarMonogram(name: String, modifier: Modifier) {
    val letter = (name.take(1).uppercase().firstOrNull() ?: "?").toString()
    val hash = name.hashCode().toInt().and(0x7FFFFFFF)
    val hue = (hash % 360).toFloat()
    val color = androidx.compose.ui.graphics.Color(
        android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.5f, 0.9f)),
    )
    Box(
        modifier = modifier.background(color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun ConnectedAccountsRow(
    accounts: List<GoogleAccountSession>,
    activeAccountId: String?,
    activeProfileId: String?,
    onSelect: (GoogleAccountSession, YouTubeProfile) -> Unit,
    onAdd: () -> Unit,
    onRemove: (GoogleAccountSession) -> Unit,
    onSwitch: () -> Unit,
    spotifyConnected: Boolean,
    onConnectSpotify: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            accounts.forEach { account ->
                account.profiles.forEach { profile ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = {
                            onSelect(account, profile)
                        }).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (profile.avatar != null) {
                            AsyncImage(profile.avatar, null, Modifier.size(34.dp).clip(CircleShape))
                        } else {
                            AvatarMonogram(profile.name, Modifier.size(34.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = account.email.ifBlank { account.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (profile.profileId == activeProfileId && account.accountId == activeAccountId) {
                            androidx.compose.material3.Icon(
                                imageVector = SfIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onConnectSpotify).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (spotifyConnected) "Spotify connected" else "Connect Spotify",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onSwitch).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = SfIcons.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Switch account",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = SfIcons.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Add account",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LibraryRow(count: Long, favoriteLanguages: List<String>) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Local library",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (favoriteLanguages.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    favoriteLanguages.take(5).forEach { lang ->
                        Text(
                            text = lang,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplayStoryDeck(summary: ReplaySummary?, onShare: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            summary?.let { s ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Total listening minutes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = s.minutes.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))

                TopList(
                    title = "Top artists",
                    items = s.artists.take(5).map { entry ->
                        TopListItemData(
                            art = entry.artworkUrl,
                            title = entry.title,
                            subtitle = null,
                            monogram = entry.title,
                        )
                    }
                )
                TopList(
                    title = "Top songs",
                    items = s.songs.take(5).map { ranked ->
                        TopListItemData(
                            art = ranked.song.thumbnailUrl,
                            title = ranked.song.title,
                            subtitle = ranked.song.artist,
                            monogram = ranked.song.title,
                        )
                    }
                )
                TopList(
                    title = "Top languages",
                    items = s.genres.take(5).map { entry ->
                        TopListItemData(
                            art = null,
                            title = entry.title,
                            subtitle = null,
                            monogram = entry.title,
                        )
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Peak listening hour",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = s.peakHour?.let { "%02d:00".format(it) } ?: "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(10.dp))
                ShareReplayCard(onShare = onShare)
            } ?: run {
                Text(
                    text = "Replay not available yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TopList(
    title: String,
    items: List<TopListItemData>,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(
                min = 48.dp * (items.size.coerceAtLeast(1).coerceAtMost(5)),
            ),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(items) { item ->
                ReplayRow(item)
            }
        }
    }
}

private data class TopListItemData(
    val art: String?,
    val title: String,
    val subtitle: String?,
    val monogram: String,
)

@Composable
private fun ReplayRow(item: TopListItemData) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.art != null) {
            AsyncImage(item.art, null, Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)))
        } else {
            AvatarMonogram(item.monogram, Modifier.size(32.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            item.subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ShareReplayCard(onShare: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onShare)
            .padding(vertical = 10.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            imageVector = SfIcons.Share,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Share replay summary",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingsActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
