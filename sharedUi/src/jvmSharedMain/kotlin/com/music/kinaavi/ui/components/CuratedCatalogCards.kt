package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.kinaavi.ui.icons.KinaaviIcons
import com.music.kinaavi.sharedui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Immutable
data class CuratedCatalogGroup(
    val id: String,
    val nameRes: StringResource,
    val searchQuery: String,
    val accent: Color,
    val icon: ImageVector,
    val artworkUrl: String? = null,
)

val curatedCatalogGroups: List<CuratedCatalogGroup> = listOf(
    CuratedCatalogGroup("tamil", Res.string.curated_tamil, "Tamil songs", Color(0xFFFF6B4A), KinaaviIcons.MusicNote),
    CuratedCatalogGroup("telugu", Res.string.curated_telugu, "Telugu songs", Color(0xFFFFB84D), KinaaviIcons.MusicNote),
    CuratedCatalogGroup("malayalam", Res.string.curated_malayalam, "Malayalam songs", Color(0xFF3ECF8E), KinaaviIcons.MusicNote),
    CuratedCatalogGroup("kannada", Res.string.curated_kannada, "Kannada songs", Color(0xFF4DA3FF), KinaaviIcons.MusicNote),
    CuratedCatalogGroup("hindi", Res.string.curated_hindi, "Hindi songs", Color(0xFFFF5C8A), KinaaviIcons.MusicNote),
    CuratedCatalogGroup("english", Res.string.curated_english, "English songs", Color(0xFF9B7BFF), KinaaviIcons.Globe),
    CuratedCatalogGroup("news", Res.string.curated_news, "News radio", Color(0xFF38BDF8), KinaaviIcons.TabRadio),
    CuratedCatalogGroup("devotional", Res.string.curated_devotional, "Devotional songs", Color(0xFFFFC93C), KinaaviIcons.PrismSparkle),
    CuratedCatalogGroup("sports", Res.string.curated_sports, "Sports radio", Color(0xFF7BE382), KinaaviIcons.Performance),
)

@Composable
fun CuratedCatalogRow(
    onGroupClick: (CuratedCatalogGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.curated_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(curatedCatalogGroups, key = { it.id }) { group ->
                CuratedCatalogCard(group = group, onClick = { onGroupClick(group) })
            }
        }
    }
}

@Composable
private fun CuratedCatalogCard(
    group: CuratedCatalogGroup,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .width(SHELF_CARD_WIDTH)
            .aspectRatio(1.15f)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        group.accent.copy(alpha = 0.92f),
                        group.accent.copy(alpha = 0.55f),
                        Color.Black.copy(alpha = 0.72f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.04f)),
                ),
                shape = shape,
            )
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f)),
                        startY = Float.POSITIVE_INFINITY,
                        endY = 0f,
                    ),
                ),
        )
        Icon(
            imageVector = group.icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(26.dp),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            val initial = stringResource(group.nameRes).take(1)
            Text(
                text = initial,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White.copy(alpha = 0.55f),
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(group.nameRes),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.size(0.dp))
    }
}
