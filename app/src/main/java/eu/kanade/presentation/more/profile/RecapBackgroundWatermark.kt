package eu.kanade.presentation.more.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.ceil

private data class WatermarkBandSpec(
    val text: String,
    val fontSize: TextUnit,
    val isMono: Boolean = false,
    val isOutline: Boolean = false,
    val reverse: Boolean = false,
    val durationMs: Int = 22_000,
    val alphaFactor: Float = 1f,
)

/**
 * Renders per-section animated monochrome word watermarks behind Mochiku Story Rewind slides.
 */
@Composable
internal fun RecapSectionBackground(
    isCardVerified: Boolean,
    currentSlide: Int,
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    isDarkTheme: Boolean,
) {
    val stageTag = when {
        !isCardVerified -> -1
        data == null -> -2
        else -> currentSlide
    }

    val strongAlpha = if (isDarkTheme) 0.12f else 0.085f
    val baseAlpha = if (isDarkTheme) 0.085f else 0.06f
    val softAlpha = if (isDarkTheme) 0.045f else 0.035f

    AnimatedContent(
        targetState = stageTag,
        transitionSpec = {
            fadeIn(tween(420, easing = FastOutSlowInEasing))
                .togetherWith(fadeOut(tween(300, easing = FastOutSlowInEasing)))
        },
        label = "recapBackgroundStage",
    ) { target ->
        when (target) {
            -1 -> VerifyCardBackground(onBackgroundColor, strongAlpha, softAlpha)
            -2 -> CenteredSingleSweepBackground(
                text = "MOCHIKU",
                angle = -8f,
                color = onBackgroundColor.copy(alpha = baseAlpha),
            )
            0 -> JourneyBackground(onBackgroundColor, baseAlpha, softAlpha)
            1 -> MonthPaceBackground(data, onBackgroundColor, baseAlpha, strongAlpha)
            2 -> FavoriteWeekdayBackground(data, onBackgroundColor, softAlpha, strongAlpha)
            3 -> ReadingTempoBackground(data, onBackgroundColor, baseAlpha, strongAlpha)
            4 -> CoverGridBackground(data, onBackgroundColor, baseAlpha, strongAlpha)
            5 -> TopFiveBackground(data, onBackgroundColor, baseAlpha, strongAlpha)
            6 -> MilestoneBackground(data, onBackgroundColor, softAlpha, baseAlpha, strongAlpha)
            7 -> ThermalReceiptBackground(onBackgroundColor, softAlpha, strongAlpha)
            else -> ConclusionBackground(data, onBackgroundColor, baseAlpha, strongAlpha)
        }
    }
}

@Composable
private fun VerifyCardBackground(
    onBackgroundColor: Color,
    strongAlpha: Float,
    softAlpha: Float,
) {
    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        SeamlessVerticalMarqueeRail(
            text = "MOCHIKU PASSPORT · READERS ARCHIVE · VERIFY ·",
            fontSize = 13.sp,
            isMono = true,
            color = onBackgroundColor.copy(alpha = softAlpha),
            scrollUp = false,
            rotateClockwise = false,
            durationMs = 15_000,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp),
        )

        SeamlessVerticalMarqueeRail(
            text = "MOCHIKU",
            fontSize = 112.sp,
            isMono = false,
            color = onBackgroundColor.copy(alpha = strongAlpha),
            scrollUp = true,
            rotateClockwise = true,
            durationMs = 18_000,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 18.dp),
        )
    }
}

@Composable
private fun JourneyBackground(
    onBackgroundColor: Color,
    baseAlpha: Float,
    softAlpha: Float,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 64.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TiltedWatermarkBands(
            rotationDegrees = -6f,
            spacingDp = 8f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = softAlpha,
            bands = listOf(
                WatermarkBandSpec("JOURNEY   ARCHIVE", 104.sp, durationMs = 22_000),
                WatermarkBandSpec("READERS ARCHIVE · TOTAL TIME ·", 16.sp, isMono = true, reverse = true, durationMs = 18_000, alphaFactor = 0.55f),
            ),
        )
        TiltedWatermarkBands(
            rotationDegrees = -6f,
            spacingDp = 8f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = softAlpha,
            bands = listOf(
                WatermarkBandSpec("CHAPTERS LOGGED · SO LONG PARTNERS ·", 16.sp, isMono = true, durationMs = 18_000, alphaFactor = 0.55f),
                WatermarkBandSpec("ALL TIME   READER", 104.sp, reverse = true, durationMs = 22_000),
            ),
        )
    }
}

@Composable
private fun MonthPaceBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    baseAlpha: Float,
    strongAlpha: Float,
) {
    val period = (data?.periodDisplayTitle ?: "RECAP").uppercase(Locale.ENGLISH)
    val ch = data?.monthChaptersRead ?: 0
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        TiltedWatermarkBands(
            rotationDegrees = -10f,
            spacingDp = 12f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = strongAlpha,
            bands = listOf(
                WatermarkBandSpec("$period · ${ch}CH", 92.sp, durationMs = 24_000),
                WatermarkBandSpec("CALENDAR PACE ·", 92.sp, isOutline = true, reverse = true, durationMs = 20_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec("$period · PROGRESS", 92.sp, durationMs = 26_000),
                WatermarkBandSpec("OUT OF 100% ·", 92.sp, isOutline = true, reverse = true, durationMs = 22_000, alphaFactor = strongAlpha / baseAlpha),
            ),
        )
    }
}

@Composable
private fun FavoriteWeekdayBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    softAlpha: Float,
    strongAlpha: Float,
) {
    val dayWord = (data?.favoriteWeekday ?: data?.periodDisplayTitle ?: "MOCHIKU").uppercase(Locale.ENGLISH)
    val pulseTransition = rememberInfiniteTransition(label = "weekdayPulse")
    val pulse0 by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse0",
    )
    val pulse1 by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse1",
    )

    Column(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val phases = listOf(pulse0, pulse1, pulse0)
        phases.forEachIndexed { idx, p ->
            val scale = 1f + p * 0.045f
            val alpha = softAlpha + p * (strongAlpha - softAlpha)
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            ) {
                SeamlessHorizontalMarqueeBand(
                    text = dayWord,
                    fontSize = 90.sp,
                    color = onBackgroundColor.copy(alpha = alpha),
                    isOutline = idx != 1,
                    reverse = idx == 1,
                    durationMs = if (idx == 1) 24_000 else 28_000,
                )
            }
        }
    }
}

@Composable
private fun CenteredSingleSweepBackground(
    text: String,
    angle: Float,
    color: Color,
) {
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { rotationZ = angle },
        ) {
            SeamlessHorizontalMarqueeBand(
                text = text,
                fontSize = 136.sp,
                color = color,
                durationMs = 26_000,
            )
        }
    }
}

@Composable
private fun ReadingTempoBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    baseAlpha: Float,
    strongAlpha: Float,
) {
    val peakLabel = data?.hourlyPeakRangeLabel ?: "MOCHIKU TEMPO"
    val persona = remember(data?.hourlyBuckets, data?.hourlyPeakHours) {
        data?.let { resolveReadingTimePersona(it.hourlyBuckets, it.hourlyPeakHours)?.badgeLabel }
    } ?: "24H RHYTHM"
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        TiltedWatermarkBands(
            rotationDegrees = -12f,
            spacingDp = 16f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = strongAlpha,
            bands = listOf(
                WatermarkBandSpec("24-HOUR RHYTHM · ARCHIVE ·", 14.sp, isMono = true, durationMs = 16_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec(peakLabel, 90.sp, isMono = true, reverse = true, durationMs = 24_000),
                WatermarkBandSpec(persona, 88.sp, isOutline = true, durationMs = 20_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec("PEAK READING TEMPO ·", 14.sp, isMono = true, reverse = true, durationMs = 18_000, alphaFactor = strongAlpha / baseAlpha),
            ),
        )
    }
}

@Composable
private fun TopFiveBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    baseAlpha: Float,
    strongAlpha: Float,
) {
    val period = (data?.periodDisplayTitle ?: "RECAP").uppercase(Locale.ENGLISH)
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        TiltedWatermarkBands(
            rotationDegrees = -16f,
            spacingDp = 18f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = strongAlpha,
            bands = listOf(
                WatermarkBandSpec("TOP 5 READS · $period ARCHIVE ·", 14.sp, isMono = true, durationMs = 16_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec("#1  #2  #3  #4  #5", 92.sp, isMono = true, reverse = true, durationMs = 22_000),
                WatermarkBandSpec("LEADERBOARD ·", 88.sp, isOutline = true, durationMs = 20_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec("MOCHIKU PODIUM · $period ·", 14.sp, isMono = true, reverse = true, durationMs = 17_000, alphaFactor = strongAlpha / baseAlpha),
            ),
        )
    }
}

@Composable
private fun CoverGridBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    baseAlpha: Float,
    strongAlpha: Float,
) {
    val heroTitle = (data?.heroManga?.title ?: "TOP SERIES").uppercase(Locale.ENGLISH)
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        TiltedWatermarkBands(
            rotationDegrees = -20f,
            spacingDp = 36f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = strongAlpha,
            bands = listOf(
                WatermarkBandSpec("MOST READ SERIES · ARCHIVE SPOTLIGHT ·", 14.sp, isMono = true, durationMs = 17_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec(heroTitle, 96.sp, reverse = true, durationMs = 26_000),
                WatermarkBandSpec("#1 PICK   TOP SERIES", 96.sp, durationMs = 24_000),
                WatermarkBandSpec("MOST READ SERIES · ARCHIVE SPOTLIGHT ·", 14.sp, isMono = true, reverse = true, durationMs = 17_000, alphaFactor = strongAlpha / baseAlpha),
            ),
        )
    }
}

@Composable
private fun MilestoneBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    softAlpha: Float,
    baseAlpha: Float,
    strongAlpha: Float,
) {
    val chapters = data?.monthChaptersRead ?: 0
    val rankLabel = when {
        chapters >= 20 -> "S-RANK"
        chapters >= 10 -> "A-RANK"
        else -> "ADVENTURER"
    }
    Box(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        TiltedWatermarkBands(
            rotationDegrees = -14f,
            spacingDp = 18f,
            baseColor = onBackgroundColor,
            baseAlpha = baseAlpha,
            softAlpha = softAlpha,
            bands = listOf(
                WatermarkBandSpec("✦ $rankLabel OTAKU RATING · MILESTONE ·", 14.sp, isMono = true, durationMs = 15_000),
                WatermarkBandSpec("$chapters CHAPTERS", 104.sp, reverse = true, durationMs = 20_000, alphaFactor = softAlpha / baseAlpha),
                WatermarkBandSpec("$rankLabel · FEAT ·", 82.sp, isOutline = true, durationMs = 18_000, alphaFactor = strongAlpha / baseAlpha),
                WatermarkBandSpec("✦ CHAPTER VELOCITY LOCKED · ARCHIVE SYNCED ·", 14.sp, isMono = true, reverse = true, durationMs = 16_000),
            ),
        )
    }
}

@Composable
private fun ThermalReceiptBackground(
    onBackgroundColor: Color,
    softAlpha: Float,
    strongAlpha: Float,
) {
    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 42.dp)) {
            SeamlessHorizontalMarqueeBand(
                text = "RECEIPT   BILL",
                fontSize = 72.sp,
                color = onBackgroundColor.copy(alpha = softAlpha),
                durationMs = 22_000,
            )
        }
        Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)) {
            SeamlessHorizontalMarqueeBand(
                text = "ITEMIZED   TOTAL",
                fontSize = 72.sp,
                color = onBackgroundColor.copy(alpha = softAlpha),
                reverse = true,
                durationMs = 22_000,
            )
        }
        SeamlessVerticalMarqueeRail(
            text = "● ITEMIZED READING LOG · VERIFIED TOTAL ·",
            fontSize = 12.sp,
            isMono = true,
            color = onBackgroundColor.copy(alpha = strongAlpha),
            scrollUp = true,
            rotateClockwise = false,
            durationMs = 14_000,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp),
        )
        SeamlessVerticalMarqueeRail(
            text = "● THERMAL ARCHIVE · MOCHIKU EXPRESS ·",
            fontSize = 12.sp,
            isMono = true,
            color = onBackgroundColor.copy(alpha = strongAlpha),
            scrollUp = false,
            rotateClockwise = true,
            durationMs = 14_000,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        )
    }
}

@Composable
private fun ConclusionBackground(
    data: MochikuRecapData?,
    onBackgroundColor: Color,
    baseAlpha: Float,
    strongAlpha: Float,
) {
    val period = (data?.periodDisplayTitle ?: "RECAP").uppercase(Locale.ENGLISH)
    val haloTransition = rememberInfiniteTransition(label = "conclusionHalos")
    val halo0 by haloTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "halo0",
    )
    val halo1 = (halo0 + 0.5f) % 1f

    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        listOf(halo0, halo1).forEach { progress ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(230.dp)
                    .graphicsLayer {
                        val s = 0.84f + progress * 0.42f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - progress) * strongAlpha
                    }
                    .border(1.5.dp, onBackgroundColor, CircleShape),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 74.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            SeamlessHorizontalMarqueeBand(
                text = "$period   RECAP",
                fontSize = 98.sp,
                color = onBackgroundColor.copy(alpha = baseAlpha),
                durationMs = 30_000,
            )
            SeamlessHorizontalMarqueeBand(
                text = "MOCHIKU   FINALE",
                fontSize = 98.sp,
                color = onBackgroundColor.copy(alpha = baseAlpha),
                isOutline = true,
                reverse = true,
                durationMs = 30_000,
            )
        }
    }
}

@Composable
private fun TiltedWatermarkBands(
    rotationDegrees: Float,
    spacingDp: Float,
    baseColor: Color,
    baseAlpha: Float,
    softAlpha: Float,
    bands: List<WatermarkBandSpec>,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { rotationZ = rotationDegrees },
        verticalArrangement = Arrangement.spacedBy(spacingDp.dp),
    ) {
        bands.forEach { spec ->
            val bandAlpha = if (spec.isMono) {
                (softAlpha * spec.alphaFactor).coerceIn(0.02f, 0.25f)
            } else {
                (baseAlpha * spec.alphaFactor).coerceIn(0.02f, 0.25f)
            }
            SeamlessHorizontalMarqueeBand(
                text = spec.text,
                fontSize = spec.fontSize,
                color = baseColor.copy(alpha = bandAlpha),
                isMono = spec.isMono,
                isOutline = spec.isOutline,
                reverse = spec.reverse,
                durationMs = spec.durationMs,
            )
        }
    }
}

/**
 * Seamlessly translates one measured phrase chunk infinitely without wrap jumps.
 */
@Composable
private fun SeamlessHorizontalMarqueeBand(
    text: String,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    isMono: Boolean = false,
    isOutline: Boolean = false,
    reverse: Boolean = false,
    durationMs: Int = 24_000,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val strokeWidthPx = with(density) { 1.5.dp.toPx() }
    val chunk = remember(text) { "$text   " }

    val style = remember(fontSize, color, isMono, isOutline, strokeWidthPx) {
        TextStyle(
            color = color,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default,
            letterSpacing = if (isMono) 2.sp else (-1).sp,
            drawStyle = if (isOutline) Stroke(width = strokeWidthPx) else null,
        )
    }

    val chunkWidthPx = remember(chunk, style, textMeasurer) {
        textMeasurer.measure(chunk, style = style, maxLines = 1, softWrap = false).size.width.toFloat().coerceAtLeast(1f)
    }

    val driftTransition = rememberInfiniteTransition(label = "hMarquee_$text")
    val drift by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = "hDrift",
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val viewportPx = with(density) { maxWidth.toPx() }
        val leadChunks = remember(viewportPx, chunkWidthPx) {
            maxOf(1, ceil((viewportPx * 0.45f) / chunkWidthPx).toInt())
        }
        val leadOffsetPx = leadChunks * chunkWidthPx
        val repeats = remember(viewportPx, chunkWidthPx, leadChunks) {
            leadChunks + ceil((viewportPx * 1.6f) / chunkWidthPx).toInt() + 2
        }
        val repeated = remember(chunk, repeats) { chunk.repeat(repeats) }

        Text(
            text = repeated,
            style = style,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(unbounded = true, align = Alignment.Start)
                .graphicsLayer {
                    translationX = if (reverse) {
                        -leadOffsetPx - chunkWidthPx + drift * chunkWidthPx
                    } else {
                        -leadOffsetPx - drift * chunkWidthPx
                    }
                },
        )
    }
}

/**
 * Rotates a seamlessly looping text strip along a vertical edge spine.
 */
@Composable
private fun SeamlessVerticalMarqueeRail(
    text: String,
    fontSize: TextUnit,
    isMono: Boolean,
    color: Color,
    scrollUp: Boolean,
    rotateClockwise: Boolean,
    durationMs: Int,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val chunk = remember(text) { "$text   " }

    val style = remember(fontSize, color, isMono) {
        TextStyle(
            color = color,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default,
            letterSpacing = if (isMono) 2.sp else 4.sp,
        )
    }

    val chunkWidthPx = remember(chunk, style, textMeasurer) {
        textMeasurer.measure(chunk, style = style, maxLines = 1, softWrap = false).size.width.toFloat().coerceAtLeast(1f)
    }

    val driftTransition = rememberInfiniteTransition(label = "vMarquee_$text")
    val drift by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = "vDrift",
    )

    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val heightPx = with(density) { maxHeight.toPx() }
        val repeats = remember(heightPx, chunkWidthPx) {
            maxOf(4, ceil((heightPx * 1.5f) / chunkWidthPx).toInt() + 2)
        }
        val repeated = remember(chunk, repeats) { chunk.repeat(repeats) }

        Text(
            text = repeated,
            style = style,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints())
                    layout(placeable.height, constraints.maxHeight) {
                        placeable.place(
                            x = (placeable.height - placeable.width) / 2,
                            y = (placeable.width - placeable.height) / 2,
                        )
                    }
                }
                .graphicsLayer {
                    rotationZ = if (rotateClockwise) 90f else -90f
                    translationY = if (scrollUp) {
                        -drift * chunkWidthPx
                    } else {
                        -chunkWidthPx + drift * chunkWidthPx
                    }
                },
        )
    }
}
