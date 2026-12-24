package eu.kanade.presentation.more.profile

// KMK -->
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.mochikuCardBorderStroke
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Slide 4: Highlights the user's peak 3-hour reading window and animated 24-hour reading tempo.
 */
@Composable
internal fun RecapReadingTempoSlide(data: MochikuRecapData) {
    val colorScheme = MaterialTheme.colorScheme
    val peakRange = data.hourlyPeakRangeLabel
    val persona = data.persona
    val peakSharePct = data.peakSharePct

    val barSweep = remember(peakRange) { Animatable(0f) }
    LaunchedEffect(peakRange) {
        barSweep.snapTo(0f)
        delay(280)
        barSweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PptxBuildIn(index = 0) {
            Text(
                text = "Peak 3-hour window",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        PptxBuildIn(index = 1) {
            Text(
                text = peakRange?.replace(" - ", " – ") ?: "No peak hour yet",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = if (peakRange != null) 32.sp else 26.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Default,
                    fontFeatureSettings = "tnum",
                    letterSpacing = if (peakRange != null) (-0.5).sp else 0.sp,
                ),
                color = if (peakRange != null) colorScheme.onBackground else colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
            )
        }

        PptxBuildIn(index = 2) {
            HourlyTempoChartCard(
                buckets = data.hourlyBuckets,
                peakHours = data.hourlyPeakHours,
                barRevealProgress = barSweep.value,
            )
        }

        if (persona != null && peakRange != null) {
            PptxBuildIn(index = 3) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorScheme.surfaceContainer,
                    border = mochikuCardBorderStroke(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.primary),
                            )
                            Text(
                                text = persona.badgeLabel
                                    .lowercase(Locale.ENGLISH)
                                    .replaceFirstChar { it.uppercase(Locale.ENGLISH) },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        data.readerStyle?.let { style ->
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(14.dp)
                                    .background(colorScheme.outlineVariant),
                            )
                            Text(
                                text = style.badgeLabel
                                    .lowercase(Locale.ENGLISH)
                                    .replaceFirstChar { it.uppercase(Locale.ENGLISH) },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }

            PptxBuildIn(index = 4) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (peakSharePct > 0) {
                        RollingCounterText(
                            targetValue = peakSharePct,
                            suffix = "% of this ${data.periodNoun}'s reading happened here",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Default,
                            color = colorScheme.onBackground,
                        )
                    }
                    val subtitle = (data.readerStyle?.tagline ?: persona.tagline)
                        .removeSuffix(".")
                        .replace("this period", "this ${data.periodNoun}")
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = colorScheme.onBackground.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            PptxBuildIn(index = 3) {
                Text(
                    text = "Read chapters across the day to map your reading rhythm.",
                    fontSize = 14.sp,
                    color = colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun HourlyTempoChartCard(
    buckets: List<Long>,
    peakHours: Set<Int>,
    barRevealProgress: Float,
) {
    val colorScheme = MaterialTheme.colorScheme
    val maxWeight = buckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainer,
        border = mochikuCardBorderStroke(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (hr in 0 until 24) {
                    val value = buckets.getOrElse(hr) { 0L }
                    val isPeak = hr in peakHours
                    val targetHeightDp = if (value <= 0L) {
                        4f
                    } else {
                        8f + 92f * (value.toFloat() / maxWeight.toFloat())
                    }
                    val stagger = ((barRevealProgress - hr * 0.02f) / 0.52f).coerceIn(0f, 1f)
                    val animatedHeight = (4f + (targetHeightDp - 4f) * stagger).dp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(animatedHeight)
                            .graphicsLayer { alpha = if (value > 0L) 0.35f + 0.65f * stagger else 0.6f }
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(
                                if (isPeak) colorScheme.primary else colorScheme.surfaceContainerHighest,
                            ),
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { label ->
                    Text(
                        text = label,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
// KMK <--
