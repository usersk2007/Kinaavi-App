package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.ui.theme.*
import coil3.compose.AsyncImage

/** Shelf card width used across the new home UI — consistent grid. */
val HOME_CARD_WIDTH = 176.dp
/** Vertical card width (portrait) used for featured / new-release stacks. */
val VERTICAL_CARD_WIDTH = 150.dp

private val SHADOW_SHAPE = RoundedCornerShape(24.dp)

private val ACCENT_TINT_BG = Brush.linearGradient(
    colors = listOf(
        Color(0x5922D3EE),   // cyan 35%
        Color(0x0022D3EE),   // fully transparent
    ),
    start = Offset.Zero, end = Offset(x = 0f, y = 1f)
)

private fun glassFadeBottom() = Brush.linearGradient(
    colors = listOf(
        Color.Transparent,
        Color(0xCC0F1218),
    ),
    start = Offset.Zero, end = Offset(x = 0f, y = 1f)
)

private fun glassPanelBottom() = Brush.linearGradient(
    colors = listOf(
        Color.Transparent,
        Color(0xFF0F1218).copy(alpha = 0.9f),
    ),
    start = Offset.Zero, end = Offset(x = 0f, y = 1f)
)

/**
 * The unified Kinaavi shelf card — Apple Music–style: large cover-art hero,
 * inner accent glow, glass title panel, consistent 176dp grid unit.
 */
@Composable
fun KinaaviShelfCard(
    item: ShelfItem,
    accent: Color = KinaaviAccentCyan,
    width: Dp = HOME_CARD_WIDTH,
    onClick: (() -> Unit)? = null,
) {
    val cardHeight = with(LocalDensity.current) { (width.toPx() * 1.33f).toDp() }
    val contentModifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier

    Box(
        modifier = Modifier
            .size(width, cardHeight)
            .clip(SHADOW_SHAPE)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF161B22).copy(alpha = 0.35f),
                        Color(0xFF0F1218).copy(alpha = 0.35f),
                    ),
                ),
                shape = SHADOW_SHAPE,
            )
            .border(0.75.dp, Color(0xFFFFFFFF).copy(alpha = 0.06f), SHADOW_SHAPE)
            .shadow(elevation = 4.dp, shape = SHADOW_SHAPE, ambientColor = Color.Black.copy(alpha = 0.4f))
            .then(contentModifier)
            .background(glassFadeBottom()),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Cover art hero
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight * 0.88f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0B0D14)),
        )

        // Subtle inner glow accent at bottom of art
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight * 0.88f)
                .clip(RoundedCornerShape(24.dp))
                .background(ACCENT_TINT_BG)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .background(brush = glassPanelBottom()),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            )
            item.subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = KinaaviTextMutedDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Vertical (portrait) shelf card — featured artist / new-release stacks.
 */
@Composable
fun KinaaviVerticalCard(
    item: ShelfItem,
    accent: Color = KinaaviAccentCyan,
    width: Dp = VERTICAL_CARD_WIDTH,
    onClick: (() -> Unit)? = null,
) {
    val cardHeight = with(LocalDensity.current) { (width.toPx() * 1.78f).toDp() }
    val contentModifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier

    Box(
        modifier = Modifier
            .size(width, cardHeight)
            .clip(SHADOW_SHAPE)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF161B22).copy(alpha = 0.35f),
                        Color(0xFF0F1218).copy(alpha = 0.35f),
                    ),
                ),
                shape = SHADOW_SHAPE,
            )
            .border(0.75.dp, Color(0xFFFFFFFF).copy(alpha = 0.06f), SHADOW_SHAPE)
            .shadow(elevation = 4.dp, shape = SHADOW_SHAPE, ambientColor = Color.Black.copy(alpha = 0.4f))
            .then(contentModifier)
            .background(glassFadeBottom()),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight * 0.85f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0B0D14)),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight * 0.85f)
                .clip(RoundedCornerShape(24.dp))
                .background(ACCENT_TINT_BG)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .background(brush = glassPanelBottom()),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            )
            item.subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = KinaaviTextMutedDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A compact pill badge used over cards (e.g. "Hi-Res", "Live", "Atmos"). */
@Composable
fun KinaaviBadge(
    text: String,
    color: Color = KinaaviAccentEmerald,
) {
    Box(
        modifier = Modifier
            .background(
                color = color.copy(alpha = 0.16f),
                shape = RoundedCornerShape(20.dp),
            )
            .border(
                width = 0.75.dp,
                color = color.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(fontWeight = FontWeight.W700, color = color),
        )
    }
}

/** Section header with a right-facing "See all" option. */
@Composable
fun KinaaviSectionHeader(
    title: String,
    subtitle: String? = null,
    onSeeAll: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = title,
                style = TextStyle(fontWeight = FontWeight.W800, fontSize = 24.sp, lineHeight = 32.sp),
                color = Color.White,
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = KinaaviTextMutedDark,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) {
                Text(
                    text = "See all",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = KinaaviAccentCyan,
                        fontWeight = FontWeight.W700,
                    ),
                )
            }
        }
    }
}

