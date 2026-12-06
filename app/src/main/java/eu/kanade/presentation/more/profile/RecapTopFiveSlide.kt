package eu.kanade.presentation.more.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.presentation.components.mochikuCardBorderStroke

/**
 * Slide 6: Ranked Top 5 series podium showcase with cover thumbnails and relative share bars.
 */
@Composable
internal fun RecapTopFiveSlide(data: MochikuRecapData) {
    val colorScheme = MaterialTheme.colorScheme
    val entries = remember(data.topMangaList) { buildTopFiveEntries(data.topMangaList) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PptxBuildIn(index = 0) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "TOP 5 ${data.periodDisplayTitle.uppercase()} READS",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colorScheme.primary,
                )
                Text(
                    text = "Your Leaderboard",
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Black,
                    color = colorScheme.onBackground,
                )
            }
        }

        if (entries.isEmpty()) {
            PptxBuildIn(index = 1) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surfaceContainer,
                    border = mochikuCardBorderStroke(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Read chapters this ${data.periodNoun} to build your Top 5 leaderboard.",
                        fontSize = 14.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                entries.forEachIndexed { idx, entry ->
                    PptxBuildIn(index = idx + 1, stepDelayMs = 130) {
                        TopRankedSeriesCard(entry = entry, isFirst = idx == 0)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopRankedSeriesCard(
    entry: TopRankedEntry,
    isFirst: Boolean,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val stat = entry.stat
    val coverWidth = if (isFirst) 44.dp else 36.dp
    val coverHeight = if (isFirst) 60.dp else 48.dp

    Surface(
        shape = RoundedCornerShape(15.dp),
        color = if (isFirst) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainer,
        border = if (isFirst) {
            BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.6f))
        } else {
            mochikuCardBorderStroke()
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (isFirst) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "#${entry.rank}",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = if (isFirst) 16.sp else 13.sp,
                color = if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.width(26.dp),
            )

            Box(
                modifier = Modifier
                    .width(coverWidth)
                    .height(coverHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorScheme.surfaceContainerHighest)
                    .border(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (stat.cover != null) {
                    val req = remember(stat.cover) {
                        ImageRequest.Builder(context).data(stat.cover).size(160).build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = stat.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Book,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stat.title,
                        fontSize = if (isFirst) 14.5.sp else 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isFirst) colorScheme.primary else colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                    )
                    Text(
                        text = "${stat.chaptersRead} ch · ${stat.durationFormatted}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                stat.author?.takeIf { it.isNotBlank() }?.let { author ->
                    Text(
                        text = author,
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(entry.shareOfHero)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            ),
                    )
                }
            }
        }
    }
}
