package eu.kanade.presentation.more.profile

// KMK -->
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import eu.kanade.presentation.more.stats.components.PAGE_OTAKU_RANK
import eu.kanade.presentation.more.stats.components.PAGE_READER_ID
import eu.kanade.presentation.more.stats.components.PAGE_RECEIPT
import eu.kanade.presentation.more.stats.components.PAGE_TEMPO
import eu.kanade.presentation.more.stats.components.PAGE_TOP_FIVE
import eu.kanade.presentation.more.stats.components.PassportStampBadge
import eu.kanade.presentation.more.stats.components.RecapSharePreviewDialog
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.history.model.StampState
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private const val TOTAL_RECAP_SLIDES = 9

// A launch while reading history stays dismissible and cannot queue a second dialog.
@Composable
internal fun PassportDialog(
    page: PassportPage,
    retry: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable (PassportSnapshot) -> Unit,
) {
    if (page is PassportPage.Ready) {
        content(remember(page.range) { page.snapshot })
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (page is PassportPage.Failed) {
                    OutlinedButton(onClick = retry) { Text(stringResource(KMR.strings.recap_retry)) }
                } else {
                    CircularProgressIndicator()
                    Text(stringResource(MR.strings.loading))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_close)) }
            }
        }
    }
}

@Composable
fun MochikuStoryRecapDialog(
    recap: PassportSnapshot,
    onDismissRequest: () -> Unit,
    startWithCardVerify: Boolean = false,
) {
    val (username, photoPath, cardNumber, joinedDate) = recap.profile
    val recentStamps = recap.unlockedStamps
    val data = recap.data

    var isCardVerified by remember(startWithCardVerify) { mutableStateOf(!startWithCardVerify) }
    var currentSlide by remember { mutableIntStateOf(0) }
    var sharePreviewInitialPage by remember { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current

    fun advanceSlide() {
        if (currentSlide < TOTAL_RECAP_SLIDES - 1) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentSlide++
        } else {
            onDismissRequest()
        }
    }

    fun rewindSlide() {
        if (currentSlide > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentSlide--
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        var dialogVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { dialogVisible = true }
        val dialogAlpha by animateFloatAsState(
            targetValue = if (dialogVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
            label = "recapDialogAlpha",
        )

        val colorScheme = MaterialTheme.colorScheme
        val backgroundColor = colorScheme.background
        val onBackgroundColor = colorScheme.onBackground
        val dotColor = mochikuDotColor(surfaceColor = backgroundColor, onBackgroundColor = onBackgroundColor)
        val isDarkTheme = backgroundColor.luminance() < 0.5f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dialogAlpha }
                .background(backgroundColor)
                .clipToBounds(),
        ) {
            // Per-section animated monochrome word watermark layer
            RecapSectionBackground(
                isCardVerified = isCardVerified,
                currentSlide = currentSlide,
                data = data,
                onBackgroundColor = onBackgroundColor,
                isDarkTheme = isDarkTheme,
            )

            // Cached Mochy-style dot-matrix texture
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .mochikuDotMatrix(
                        dotColor = dotColor,
                        spacing = 28.dp,
                        radius = 1.3.dp,
                        centerStartOffset = false,
                    ),
            )

            val stageKey = if (isCardVerified) 1 else 0

            AnimatedContent(
                targetState = stageKey,
                transitionSpec = {
                    (
                        fadeIn(tween(450, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(450, easing = FastOutSlowInEasing),
                            )
                        )
                        .togetherWith(fadeOut(tween(320, easing = FastOutSlowInEasing)))
                },
                label = "recapStageTransition",
            ) { targetStage ->
                when (targetStage) {
                    0 -> {
                        // Stage 0/1: Centered Front Card -> Tap to Flip 180deg -> Scratch Foil -> Laser Verify
                        Box(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.systemBars)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.surfaceContainer,
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Image(
                                            painter = painterResource(R.drawable.komikku),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape),
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onDismissRequest,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Close",
                                        tint = onBackgroundColor,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.systemBars)
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                RecapCardVerifyStage(
                                    barcode = recap.barcode,
                                    username = username,
                                    photoPath = photoPath,
                                    cardNumber = cardNumber,
                                    joinedDate = joinedDate,
                                    recentStamps = recentStamps,
                                    rankBadge = data.rankProgress.idBadgeText,
                                    rankTier = data.rankProgress.tier,
                                    onVerified = { isCardVerified = true },
                                )
                            }
                        }
                    }

                    else -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Tap Navigation Overlay (Left 30% = Prev, Right 70% = Next)
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { rewindSlide() },
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(2f)
                                        .fillMaxHeight()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { advanceSlide() },
                                )
                            }

                            // Scene Content with Video-Reel Crossfade & Scale Cuts
                            AnimatedContent(
                                targetState = currentSlide,
                                modifier = Modifier.fillMaxSize(),
                                transitionSpec = {
                                    (
                                        fadeIn(tween(450, easing = FastOutSlowInEasing)) +
                                            scaleIn(
                                                initialScale = 0.96f,
                                                animationSpec = tween(450, easing = FastOutSlowInEasing),
                                            )
                                        )
                                        .togetherWith(fadeOut(tween(280, easing = FastOutSlowInEasing)))
                                },
                                label = "recapSceneTransition",
                            ) { targetSlide ->
                                if (targetSlide == 4) {
                                    RecapCoverGridSlide(data)
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .windowInsetsPadding(WindowInsets.systemBars)
                                            .padding(horizontal = 24.dp, vertical = 72.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (targetSlide) {
                                            0 -> SlideJourney(
                                                username,
                                                photoPath,
                                                joinedDate,
                                                data.allTimeDurationMs,
                                            )
                                            1 -> SlideMonthProgress(data)
                                            2 -> SlideFavoriteWeekday(data)
                                            3 -> RecapReadingTempoSlide(data)
                                            5 -> RecapTopFiveSlide(data)
                                            6 -> SlideMilestoneChapters(data)
                                            7 -> RecapThermalReceiptSlide(
                                                receipt = recap.receipt,
                                                periodTitle = data.periodDisplayTitle,
                                                onContinue = ::advanceSlide,
                                            )
                                            8 -> SlideConclusion(
                                                username = username,
                                                cardNumber = cardNumber,
                                                joinedDate = joinedDate,
                                                periodTitle = data.periodDisplayTitle,
                                                photoPath = photoPath,
                                                recentStamps = recentStamps,
                                                onFinish = onDismissRequest,
                                            )
                                        }
                                    }
                                }
                            }

                            // Top Chrome drawn above scene content so progress bars & Close stay legible on full-bleed slides
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.systemBars)
                                    .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    for (i in 0 until TOTAL_RECAP_SLIDES) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(2.dp)
                                                .clip(RoundedCornerShape(1.dp))
                                                .background(
                                                    if (i <= currentSlide) {
                                                        onBackgroundColor.copy(alpha = 0.85f)
                                                    } else {
                                                        colorScheme.outlineVariant.copy(alpha = 0.32f)
                                                    },
                                                ),
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        AnimatedVisibility(
                                            visible = currentSlide > 0,
                                            enter = fadeIn(tween(260)) +
                                                scaleIn(initialScale = 0.75f, animationSpec = tween(260)),
                                            exit = fadeOut(tween(180)),
                                        ) {
                                            StoryAvatar(photoPath = photoPath, size = 30)
                                        }

                                        Surface(
                                            shape = CircleShape,
                                            color = colorScheme.surfaceContainer,
                                            modifier = Modifier.size(24.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Image(
                                                    painter = painterResource(R.drawable.komikku),
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape),
                                                )
                                            }
                                        }
                                        Text(
                                            text = data.periodLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = onBackgroundColor.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        IconButton(
                                            onClick = {
                                                sharePreviewInitialPage = when (currentSlide) {
                                                    2, 3 -> PAGE_TEMPO
                                                    4, 5 -> PAGE_TOP_FIVE
                                                    6 -> PAGE_OTAKU_RANK
                                                    7 -> PAGE_RECEIPT
                                                    else -> PAGE_READER_ID
                                                }
                                            },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Share,
                                                contentDescription = "Share Recap",
                                                tint = onBackgroundColor,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = onDismissRequest,
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Close",
                                                tint = onBackgroundColor,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sharePreviewInitialPage != null) {
                RecapSharePreviewDialog(
                    snapshot = recap,
                    initialPage = sharePreviewInitialPage!!,
                    onDismissRequest = { sharePreviewInitialPage = null },
                )
            }
        }
    }
}

/**
 * Full-screen Stage 0/1: centers the front ID card, waits for user tap to flip 180deg in 3D,
 * presents the monochrome scratch foil + "scratch!" cue, and runs laser verification into Slide 1.
 */
@Composable
private fun RecapCardVerifyStage(
    barcode: PassportBarcode,
    username: String,
    photoPath: String?,
    cardNumber: String,
    joinedDate: String,
    recentStamps: List<StampState>,
    rankBadge: String?,
    rankTier: RankTier?,
    onVerified: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val entryScale = remember { Animatable(0.86f) }
    val cardRotation = remember { Animatable(0f) }
    val laserProgress = remember { Animatable(0f) }

    var isFlipped by remember { mutableStateOf(false) }
    var isFlipSettled by remember { mutableStateOf(false) }
    var isScratchedDone by remember { mutableStateOf(false) }
    var showSkipCue by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var isVerified by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        entryScale.animateTo(
            1f,
            tween(durationMillis = 480, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        )
    }

    LaunchedEffect(isFlipSettled) {
        if (isFlipSettled) {
            delay(1500)
            showSkipCue = true
        }
    }

    fun flipCard() {
        if (isFlipped) return
        isFlipped = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            cardRotation.animateTo(
                180f,
                tween(durationMillis = 950, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
            )
            isFlipSettled = true
        }
    }

    fun triggerVerifySweep() {
        if (isScanning || isVerified) return
        isScratchedDone = true
        isScanning = true
        scope.launch {
            laserProgress.snapTo(0f)
            laserProgress.animateTo(1f, tween(durationMillis = 1050, easing = FastOutSlowInEasing))
            isVerified = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(750)
            isScanning = false
            onVerified()
        }
    }

    val foilAlpha by animateFloatAsState(
        targetValue = if (isScratchedDone) 0f else 1f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "verifyFoilAlpha",
    )

    val flipProgress = (cardRotation.value / 180f).coerceIn(0f, 1f)
    val midFlipLift = 1f + sin(flipProgress * PI).toFloat() * 0.05f

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ID_CARD_ASPECT)
                .graphicsLayer {
                    scaleX = entryScale.value * midFlipLift
                    scaleY = entryScale.value * midFlipLift
                    rotationY = cardRotation.value
                    cameraDistance = 14f * density.density
                }
                .clip(RoundedCornerShape(22.dp))
                .background(colorScheme.surfaceContainerHigh)
                .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .clickable(
                    enabled = !isFlipped,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = ::flipCard,
                ),
        ) {
            if (cardRotation.value <= 90f) {
                MochikuIdCardFrontContent(
                    username = username,
                    photoPath = photoPath,
                    cardNumber = cardNumber,
                    joinedDate = joinedDate,
                    onEditProfileClick = null,
                    hintText = null,
                    recentStamps = recentStamps,
                    rankBadge = rankBadge,
                    rankTier = rankTier,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f },
                ) {
                    MochikuIdCardBackContent(
                        barcode = barcode,
                        username = username,
                        isScanning = isScanning,
                        isVerified = isVerified,
                        scanProgress = laserProgress.value,
                        statusText = when {
                            isVerified -> "VERIFIED"
                            isScanning -> "SCANNING BARCODE..."
                            else -> null
                        },
                        barcodeOverlay = {
                            if (foilAlpha > 0f) {
                                ScratchOffFoilOverlay(
                                    sessionKey = 0,
                                    alpha = foilAlpha,
                                    enabled = isFlipSettled && !isScratchedDone && !isScanning && !isVerified,
                                    onScratchComplete = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        triggerVerifySweep()
                                    },
                                )
                            }
                        },
                    )
                }
            }
        }

        val promptStage = when {
            !isFlipped -> 0
            isFlipSettled && !isScratchedDone && !isScanning && !isVerified -> 1
            else -> 2
        }

        Box(
            modifier = Modifier.height(52.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = promptStage,
                transitionSpec = {
                    fadeIn(tween(300, easing = FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(180, easing = FastOutSlowInEasing)))
                },
                contentAlignment = Alignment.Center,
                label = "cardPromptStage",
            ) { stage ->
                when (stage) {
                    0 -> {
                        Text(
                            text = "Tap card to flip",
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onBackground.copy(alpha = 0.72f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = ::flipCard)
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                        )
                    }
                    1 -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "scratch!",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = colorScheme.onBackground,
                            )
                            if (showSkipCue) {
                                Text(
                                    text = "TAP TO SKIP",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onBackground.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = ::triggerVerifySweep)
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Reusable staggered entrance build-in component. */
@Composable
internal fun PptxBuildIn(
    index: Int,
    stepDelayMs: Int = 170,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * stepDelayMs).toLong())
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "pptxAlpha",
    )
    val offsetY by animateDpAsState(
        targetValue = if (visible) 0.dp else 26.dp,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "pptxOffset",
    )
    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY.toPx()
        },
    ) {
        content()
    }
}

internal fun resolveCounterLineHeight(
    fontSize: TextUnit,
    lineHeight: TextUnit = TextUnit.Unspecified,
): TextUnit {
    if (lineHeight != TextUnit.Unspecified) return lineHeight
    return if (fontSize != TextUnit.Unspecified) fontSize * 1.15f else TextUnit.Unspecified
}

/** Animated integer odometer counter. */
@Composable
internal fun RollingCounterText(
    targetValue: Int,
    modifier: Modifier = Modifier,
    prefix: String = "",
    suffix: String = "",
    fontSize: TextUnit = 32.sp,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight = FontWeight.Black,
    fontFamily: FontFamily = FontFamily.Monospace,
    color: Color = MaterialTheme.colorScheme.onBackground,
    textAlign: TextAlign = TextAlign.Center,
) {
    val counter = remember(targetValue) { Animatable(0f) }
    LaunchedEffect(targetValue) {
        counter.snapTo(0f)
        delay(180)
        counter.animateTo(
            targetValue = targetValue.toFloat(),
            animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing),
        )
    }
    Text(
        text = "$prefix${counter.value.toInt()}$suffix",
        style = MaterialTheme.typography.displaySmall.copy(
            fontSize = fontSize,
            lineHeight = resolveCounterLineHeight(fontSize, lineHeight),
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            fontFeatureSettings = "tnum",
        ),
        color = color,
        textAlign = textAlign,
        modifier = modifier,
    )
}

/** Slide 1: Journey Start */
@Composable
private fun SlideJourney(
    username: String,
    photoPath: String?,
    joinedDate: String,
    allTimeDurationMs: Long,
) {
    val durationAnim = remember(allTimeDurationMs) { Animatable(0f) }
    LaunchedEffect(allTimeDurationMs) {
        durationAnim.snapTo(0f)
        delay(380)
        durationAnim.animateTo(
            targetValue = allTimeDurationMs.toFloat(),
            animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PptxBuildIn(index = 0) {
            StoryAvatar(photoPath = photoPath, size = 110)
        }

        Spacer(Modifier.height(4.dp))

        PptxBuildIn(index = 1) {
            Text(
                text = "$username you started your journey in Mochiku on",
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
        }

        PptxBuildIn(index = 2) {
            Text(
                text = joinedDate,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }

        PptxBuildIn(index = 3) {
            Text(
                text = "and you have been reading manga for a total time of",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
        }

        PptxBuildIn(index = 4) {
            Text(
                text = formatDurationMs(durationAnim.value.toLong()),
                fontSize = 44.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(10.dp))

        PptxBuildIn(index = 5) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "so long, partners!",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "TAP !",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/** Slide 2: Month or Year Pace (Real calendar progress with animated 2-decimal count-up) */
@Composable
private fun SlideMonthProgress(data: MochikuRecapData) {
    val periodTitle = data.periodDisplayTitle
    val chaptersRead = data.monthChaptersRead
    val currentDay = data.currentDay
    val totalDays = data.totalDays
    val periodNoun = data.periodNoun
    val targetProgress = (currentDay.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)
    val targetPercentage = targetProgress * 100f

    val animatedPercent = remember { Animatable(0f) }
    val animatedBar = remember { Animatable(0f) }

    LaunchedEffect(targetPercentage) {
        delay(250)
        animatedPercent.animateTo(
            targetValue = targetPercentage,
            animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        )
    }

    LaunchedEffect(targetProgress) {
        delay(250)
        animatedBar.animateTo(
            targetValue = targetProgress,
            animationSpec = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        PptxBuildIn(index = 0) {
            Text(
                text = "$periodTitle is",
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
            )
        }

        PptxBuildIn(index = 1) {
            Text(
                text = String.format(Locale.US, "%.2f%%", animatedPercent.value),
                fontSize = 62.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        PptxBuildIn(index = 2) {
            Text(
                text = "out of 100%",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }

        PptxBuildIn(index = 3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedBar.value.coerceIn(0.01f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }

        PptxBuildIn(index = 4) {
            Text(
                text = if (chaptersRead > 0) {
                    "Day $currentDay of $totalDays · $chaptersRead chapters read this $periodNoun"
                } else {
                    "Day $currentDay of $totalDays · 0 chapters read so far"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Slide 3: Favorite Reading Weekday */
@Composable
private fun SlideFavoriteWeekday(data: MochikuRecapData) {
    val colorScheme = MaterialTheme.colorScheme
    val weekday = data.favoriteWeekday

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (weekday == null) {
            PptxBuildIn(index = 0) {
                Text(
                    text = "and at this time,",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onBackground.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )
            }
            PptxBuildIn(index = 1) {
                Text(
                    text = "NO PEAK DAY YET",
                    fontSize = 36.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.Black,
                    color = colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
            }
            PptxBuildIn(index = 2) {
                Text(
                    text = "Read chapters across the week to crown your favorite reading day.",
                    fontSize = 15.sp,
                    color = colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            PptxBuildIn(index = 0) {
                Text(
                    text = "and at this time,",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onBackground.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
            }

            PptxBuildIn(index = 1) {
                Text(
                    text = weekday.uppercase(Locale.ENGLISH),
                    fontSize = 44.sp,
                    lineHeight = 48.sp,
                    fontWeight = FontWeight.Black,
                    color = colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            PptxBuildIn(index = 2) {
                Text(
                    text = "is your favourite day to read manga",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onBackground.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(6.dp))

            PptxBuildIn(index = 3) {
                val pct = data.percentMoreThanSecondDay
                if (data.favoriteWeekdayMinutes > 0L) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RollingCounterText(
                            targetValue = data.favoriteWeekdayMinutes.toInt(),
                            suffix = if (pct != null && pct > 0) " minutes, $pct% more than your 2nd!" else " minutes read!",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onBackground,
                        )
                    }
                } else {
                    Text(
                        text = "your top reading day this ${data.periodDisplayTitle}",
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onBackground.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Slide 6: Editorial Rank & Chapter Milestone Edition Plate */
@Composable
private fun SlideMilestoneChapters(data: MochikuRecapData) {
    val rank = data.rankProgress
    val palette = rememberRankTierPalette(rank.tier)
    val chapters = data.monthChaptersRead
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    val hairlineColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
    val mutedColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f)
    val next = rank.nextTier

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        PptxBuildIn(index = 0) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = rank.periodLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = mutedColor,
                        maxLines = 1,
                    )
                    Text(
                        text = if (data.isYearMode) "Annual edition" else "Monthly edition",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = mutedColor,
                        maxLines = 1,
                    )
                }
                HorizontalDivider(color = hairlineColor, thickness = 1.dp)
            }
        }

        PptxBuildIn(index = 1) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
                Text(
                    text = rank.tier.code,
                    fontSize = 96.sp,
                    lineHeight = 96.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    color = palette.accent,
                    maxLines = 1,
                )
                Text(
                    text = rank.title,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        PptxBuildIn(index = 2) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HorizontalDivider(color = hairlineColor, thickness = 1.dp)

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RollingCounterText(
                        targetValue = chapters,
                        fontSize = 36.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Default,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (chapters == 1) "chapter read" else "chapters read",
                        fontSize = 14.sp,
                        color = mutedColor,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }

                LinearProgressIndicator(
                    progress = { rank.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = palette.accent,
                    trackColor = hairlineColor,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = numberFormat.format(rank.currentTierMin),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = mutedColor,
                    )
                    Text(
                        text = if (next != null) {
                            "${numberFormat.format(next.minChapters)} · ${next.tier.code}"
                        } else {
                            tachiyomi.presentation.core.i18n.stringResource(
                                tachiyomi.i18n.kmk.KMR.strings.otaku_rank_max_reached,
                            )
                        },
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = mutedColor,
                    )
                }

                if (next != null) {
                    val rem = numberFormat.format(rank.chaptersRemaining)
                    Text(
                        text = tachiyomi.presentation.core.i18n.pluralStringResource(
                            tachiyomi.i18n.kmk.KMR.plurals.otaku_rank_chapters_to_next,
                            rank.chaptersRemaining,
                            rem,
                            next.title,
                        ),
                        fontSize = 13.sp,
                        color = mutedColor,
                    )
                }
            }
        }
    }
}

/** Slide 8: Conclusion */
@Composable
private fun SlideConclusion(
    username: String,
    cardNumber: String,
    joinedDate: String,
    periodTitle: String,
    photoPath: String?,
    recentStamps: List<StampState> = emptyList(),
    onFinish: () -> Unit,
) {
    val latestMiniStamps = remember(recentStamps) {
        recentStamps
            .filter { it.isUnlocked }
            .sortedByDescending { it.unlockedAt ?: 0L }
            .take(3)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PptxBuildIn(index = 0) {
            Text(
                text = "There you go",
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Mini preview of the ID card (minimalist card + latest earned mini-stamps)
        PptxBuildIn(index = 1) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .height(130.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StoryAvatar(photoPath = photoPath, size = 60)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = if (latestMiniStamps.isNotEmpty()) 88.dp else 0.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("PROFILE USR#$cardNumber", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(username, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("joined at $joinedDate", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }

                    if (latestMiniStamps.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 12.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy((-10).dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            latestMiniStamps.forEach { stamp ->
                                PassportStampBadge(
                                    state = stamp,
                                    size = 38.dp,
                                    compact = true,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        PptxBuildIn(index = 2) {
            Text(
                text = "That's your $periodTitle recap!",
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(10.dp))

        PptxBuildIn(index = 3) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onFinish)
                    .padding(horizontal = 28.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "TAP TO FINISH",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
internal fun StoryAvatar(photoPath: String?, size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(2.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (photoPath != null) {
            AsyncImage(
                model = photoPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((size * 0.55).dp),
            )
        }
    }
}
// KMK <--
