package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.ui.theme.*
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

/** Hero card width — the featured / spotlight cards on home. These are large, cover-art driven. */
val HERO_CARD_WIDTH = 320.dp

/**
 * The Kinaavi Hero Card — a large cover-art-driven card for featured artists,
 * new releases, and replay highlights on home.
 *
 *   • Cover art fills ~85% of the card; the bottom 15% is a glass panel with title + artist.
 *   • The card's dominant cover color bleeds into an inner glow at the bottom edge.
 *   • Subtle depth shadow — floats off the page.
 *   • Consistent 320dp wide x 425dp tall.
 *
 * @param item shelf item (title, subtitle, cover URL, videoId/browseId)
 * @param accent cover-art-derived accent (defaults to cyan)
 * @param onClick fired when tapped
 */
@Composable
fun KinaaviHeroCard(
    item: ShelfItem,
    accent: Color = KinaaviAccentCyan,
    width: Dp = HERO_CARD_WIDTH,
    onClick: (() -> Unit)? = null,
) {
    val cardHeight = with(LocalDensity.current) { (width.toPx() * 1.33f).toDp() }
    val contentModifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier

    Box(
        modifier = Modifier
            .size(width, cardHeight)
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF161B22).copy(alpha = 0.35f),
                        Color(0xFF0F1218).copy(alpha = 0.35f),
                    ),
                ),
                shape = RoundedCornerShape(32.dp),
            )
            .border(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.08f), RoundedCornerShape(32.dp))
            .then(contentModifier)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Transparent,
                        Color(0xCC0F1218),
                    ),
                )
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // ── Cover art hero ──────────────────────────────────────────────
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight * 0.82f)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xFF0B0D14)),
        )

        // ── Glow accent at bottom of art ────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight * 0.82f)
                .clip(RoundedCornerShape(32.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            accent.copy(alpha = 0.06f),
                        ),
                        start = Offset.Zero,
                        end = Offset(x = 0f, y = 1f),
                    )
                )
        )

        // ── Glass title panel ───────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF0F1218).copy(alpha = 0.92f),
                        ),
                    )
                ),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = item.title,
                style = TextStyle(fontWeight = FontWeight.W800),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
            item.subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = KinaaviTextMutedDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A compact hero chip used on top of cards (e.g. "NEW", "FEATURED", "REPLAY"). */
@Composable
fun KinaaviHeroChip(
    text: String,
    color: Color = KinaaviAccentCyan,
) {
    Box(
        modifier = Modifier
            .background(
                color = Color(0xFF0F1218).copy(alpha = 0.8f),
                shape = RoundedCornerShape(16.dp),
            )
            .border(0.75.dp, color.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(fontWeight = FontWeight.W700),
            color = color,
        )
    }
}
