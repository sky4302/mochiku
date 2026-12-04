package eu.kanade.presentation.reader.print

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.scale
import androidx.palette.graphics.Palette
import coil3.asDrawable
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import eu.kanade.presentation.components.mochikuCardBorderStroke
import eu.kanade.presentation.components.mochikuFilterChipColors
import eu.kanade.presentation.more.profile.mochikuDotColor
import eu.kanade.presentation.more.profile.mochikuDotMatrix
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.getBitmapOrNull
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import exh.log.xLogE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.decoder.ImageDecoder
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

private val DEFAULT_PRINT_TINT = Color(0xFF282038) to Color(0xFF152033)

private data class DecodedArtworkTile(
    val imageBitmap: ImageBitmap,
    val rawBitmap: Bitmap,
    val sourceHeightPx: Int,
)

private data class DecodedArtworkWindow(
    val windowSpec: ChapterWindowSpec,
    val tiles: List<DecodedArtworkTile>,
    val tintBitmap: Bitmap?,
) {
    val totalSourceHeightPx: Int = tiles.sumOf { it.sourceHeightPx }.coerceAtLeast(1)
}

@Composable
fun PanelPrintDialog(
    imageUri: Uri,
    metadata: PanelPrintMetadata,
    onDismissRequest: () -> Unit,
    initialFocusYFraction: Float = 0f,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    var style by remember { mutableStateOf(PanelPrintStyle.GALLERY_MATTE) }
    var finish by remember { mutableStateOf(PanelPrintFinish.PURE_INK) }
    var ratio by remember { mutableStateOf(PanelPrintRatio.FEED_4_5) }
    var crop by remember { mutableStateOf(PanelCropState()) }
    var quote by remember { mutableStateOf("") }
    var hideChapter by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) }
    var tintColors by remember { mutableStateOf(DEFAULT_PRINT_TINT) }
    var isExporting by remember { mutableStateOf(false) }

    var windowSpec by remember(imageUri) {
        mutableStateOf(computeChapterWindow(1, 1, initialFocusYFraction))
    }
    var dimsReady by remember(imageUri) { mutableStateOf(false) }
    var viewportSize by remember(imageUri) { mutableStateOf(IntSize.Zero) }
    var hasInitializedCrop by remember(imageUri) { mutableStateOf(false) }
    var hasAutoOpenedCropTab by remember(imageUri) { mutableStateOf(false) }
    var decodedWindow by remember(imageUri) { mutableStateOf<DecodedArtworkWindow?>(null) }
    var useCoilFallback by remember(imageUri) { mutableStateOf(false) }
    var previewSampleMultiplier by remember(imageUri) { mutableIntStateOf(1) }
    var sliderChapterFraction by remember(imageUri) { mutableFloatStateOf(0f) }
    var isScrubbingChapter by remember(imageUri) { mutableStateOf(false) }
    var pendingStepCrop by remember(imageUri) {
        mutableStateOf<Pair<ChapterWindowSpec, PanelCropState>?>(null)
    }

    val frameAspect = remember(viewportSize, ratio) {
        if (viewportSize.width > 1 && viewportSize.height > 1) {
            viewportSize.width.toFloat() / viewportSize.height.toFloat()
        } else {
            ratio.ratio
        }
    }

    LaunchedEffect(imageUri) {
        val dims = withContext(Dispatchers.IO) {
            probeImageDimensions(context, imageUri)
        }
        if (dims != null) {
            val initialWin = computeChapterWindow(
                imageWidth = dims.width,
                imageHeight = dims.height,
                focusYFraction = initialFocusYFraction,
            )
            windowSpec = initialWin
            sliderChapterFraction = initialWin.startFraction
            useCoilFallback = false
            if (initialWin.isWindowedChapter && !hasAutoOpenedCropTab) {
                activeTab = 1
                hasAutoOpenedCropTab = true
            }
        } else {
            useCoilFallback = true
        }
        dimsReady = true
    }

    LaunchedEffect(dimsReady, viewportSize) {
        if (dimsReady && viewportSize.width > 1 && viewportSize.height > 1 && !hasInitializedCrop) {
            crop = initialCropForSlice(
                windowSpec = windowSpec,
                focusYFraction = initialFocusYFraction,
                frameAspect = frameAspect,
            )
            hasInitializedCrop = true
        }
    }

    LaunchedEffect(frameAspect, windowSpec.sliceAspect) {
        if (hasInitializedCrop) {
            crop = crop.clampedToBounds(windowSpec.sliceAspect, frameAspect)
        }
    }

    val scheduleChapterScrub: (Int) -> Unit = { sampleMultiplier ->
        val scrubbed = windowSpec.withStartFraction(sliderChapterFraction)
        previewSampleMultiplier = sampleMultiplier
        pendingStepCrop = scrubbed to PanelCropState.clamped(
            zoom = crop.zoom,
            panXFraction = crop.panXFraction,
            panYFraction = 0f,
            fillFrame = crop.fillFrame,
            sliceAspect = scrubbed.sliceAspect,
            frameAspect = frameAspect,
        )
        windowSpec = scrubbed
    }

    LaunchedEffect(sliderChapterFraction, isScrubbingChapter) {
        if (dimsReady && windowSpec.isWindowedChapter && isScrubbingChapter) {
            delay(90)
            scheduleChapterScrub(2)
        }
    }

    LaunchedEffect(dimsReady, windowSpec, previewSampleMultiplier) {
        if (!dimsReady || useCoilFallback) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            loadDecodedArtworkWindow(
                context = context,
                imageUri = imageUri,
                windowSpec = windowSpec,
                sampleMultiplier = previewSampleMultiplier,
            )
        }
        if (loaded != null) {
            decodedWindow = loaded
            pendingStepCrop
                ?.takeIf { it.first == loaded.windowSpec }
                ?.let { (_, nextCrop) ->
                    crop = nextCrop
                    pendingStepCrop = null
                }
            loaded.tintBitmap?.let { bmp ->
                scope.launch(Dispatchers.Default) {
                    extractPrintTintPalette(bmp)?.let { tintColors = it }
                }
            }
        } else {
            useCoilFallback = true
        }
    }

    val resetCropAction: () -> Unit = {
        val activeWindow = decodedWindow?.windowSpec ?: windowSpec
        crop = if (activeWindow.isWindowedChapter) {
            PanelCropState.clamped(
                zoom = PanelCropState.MIN_ZOOM,
                panXFraction = 0f,
                panYFraction = 0f,
                fillFrame = true,
                sliceAspect = activeWindow.sliceAspect,
                frameAspect = frameAspect,
            )
        } else {
            initialCropForSlice(
                windowSpec = activeWindow,
                focusYFraction = initialFocusYFraction,
                frameAspect = frameAspect,
            )
        }
    }

    val stepChapterAction: (Int) -> Unit = { direction ->
        val baseWindow = decodedWindow?.windowSpec ?: windowSpec
        val (nextWindow, nextCrop) = stepChapterWindow(
            windowSpec = baseWindow,
            crop = crop,
            frameAspect = frameAspect,
            stepDirection = direction,
        )
        if (nextWindow != baseWindow) {
            previewSampleMultiplier = 1
            pendingStepCrop = nextWindow to nextCrop
            sliderChapterFraction = nextWindow.startFraction
            windowSpec = nextWindow
        }
    }

    val finishChapterScrubAction: () -> Unit = {
        if (windowSpec.isWindowedChapter) {
            isScrubbingChapter = false
            scheduleChapterScrub(1)
        }
    }

    val printLayer = rememberGraphicsLayer()

    val performSave: () -> Unit = {
        if (!isExporting) {
            isExporting = true
            scope.launch {
                try {
                    savePrintToGallery(context, printLayer, ratio, metadata, hideChapter)
                    context.toast(KMR.strings.print_saved_gallery)
                } catch (e: Exception) {
                    xLogE("Failed to save panel print", e)
                    context.toast(KMR.strings.print_export_failed)
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val savePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) performSave()
    }

    val onSaveClick: () -> Unit = {
        val needsLegacyStoragePermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_DENIED
        if (needsLegacyStoragePermission) {
            savePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            performSave()
        }
    }

    val onShareClick: () -> Unit = {
        if (!isExporting) {
            isExporting = true
            scope.launch {
                try {
                    sharePrintImage(context, printLayer, ratio, metadata, hideChapter)
                } catch (e: Exception) {
                    xLogE("Failed to share panel print", e)
                    context.toast(KMR.strings.print_export_failed)
                } finally {
                    isExporting = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background,
            contentColor = colors.onBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = onDismissRequest) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(MR.strings.action_close),
                            )
                        }
                        Text(
                            text = stringResource(KMR.strings.print_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = resetCropAction) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = stringResource(KMR.strings.print_crop_reset),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = onSaveClick,
                            enabled = !isExporting,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text(
                                text = stringResource(MR.strings.action_save),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                val activeDisplayWindow = decodedWindow?.windowSpec ?: windowSpec
                val activeCropBounds = computeCropBounds(
                    imageAspect = activeDisplayWindow.sliceAspect,
                    frameAspect = frameAspect,
                    zoom = crop.zoom,
                    fillFrame = crop.fillFrame,
                )

                // Live Framing Canvas
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val fittedWidth = min(maxWidth, maxHeight * ratio.ratio)
                    Box(
                        modifier = Modifier
                            .width(fittedWidth)
                            .aspectRatio(ratio.ratio)
                            .clip(RoundedCornerShape(14.dp))
                            .border(mochikuCardBorderStroke(), RoundedCornerShape(14.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    printLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(printLayer)
                                },
                        ) {
                            PanelPrintExportCanvas(
                                imageUri = imageUri,
                                metadata = metadata,
                                style = style,
                                finish = finish,
                                crop = crop,
                                displayWindow = activeDisplayWindow,
                                decodedWindow = decodedWindow,
                                useCoilFallback = useCoilFallback,
                                dimsReady = dimsReady,
                                quote = quote,
                                hideChapter = hideChapter,
                                tintColors = tintColors,
                                onViewportMeasured = { size -> viewportSize = size },
                                onCropChange = { crop = it },
                                onResetCrop = resetCropAction,
                                onFallbackBitmapReady = { bmp ->
                                    if (windowSpec.imageWidth <= 1 && bmp.width > 0 && bmp.height > 0) {
                                        val fallbackWin = computeChapterWindow(
                                            imageWidth = bmp.width,
                                            imageHeight = bmp.height,
                                            focusYFraction = initialFocusYFraction,
                                        )
                                        windowSpec = fallbackWin
                                        sliderChapterFraction = fallbackWin.startFraction
                                        if (!hasInitializedCrop && viewportSize.width > 1 && viewportSize.height > 1) {
                                            crop = initialCropForSlice(fallbackWin, initialFocusYFraction, frameAspect)
                                            hasInitializedCrop = true
                                        }
                                    }
                                    scope.launch(Dispatchers.Default) {
                                        extractPrintTintPalette(bmp)?.let { tintColors = it }
                                    }
                                },
                            )
                        }
                    }
                }

                // Controls Dock
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainerLow,
                    border = mochikuCardBorderStroke(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                0 to stringResource(KMR.strings.print_tab_frame),
                                1 to stringResource(KMR.strings.print_tab_crop),
                                2 to stringResource(KMR.strings.print_tab_caption),
                            ).forEach { (tabIdx, label) ->
                                val selected = activeTab == tabIdx
                                Surface(
                                    onClick = { activeTab = tabIdx },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape,
                                    color = if (selected) colors.surfaceContainerHigh else Color.Transparent,
                                    border = if (selected) mochikuCardBorderStroke() else null,
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        when (activeTab) {
                            0 -> PrintFrameControlsTab(
                                style = style,
                                finish = finish,
                                ratio = ratio,
                                onSelectStyle = { style = it },
                                onSelectFinish = { finish = it },
                                onSelectRatio = { ratio = it },
                            )
                            1 -> PrintCropControlsTab(
                                crop = crop,
                                windowSpec = activeDisplayWindow,
                                cropBounds = activeCropBounds,
                                sliceAspect = activeDisplayWindow.sliceAspect,
                                frameAspect = frameAspect,
                                chapterSliderFraction = sliderChapterFraction,
                                isScrubbingChapter = isScrubbingChapter,
                                onFillChange = {
                                    crop = crop.withFillFrame(it, activeDisplayWindow.sliceAspect, frameAspect)
                                },
                                onZoomChange = {
                                    crop = crop.withZoom(it, activeDisplayWindow.sliceAspect, frameAspect)
                                },
                                onScrollChange = { frac ->
                                    crop = crop.withVerticalScrollFraction(
                                        frac,
                                        activeDisplayWindow.sliceAspect,
                                        frameAspect,
                                    )
                                },
                                onChapterScrub = { frac ->
                                    isScrubbingChapter = true
                                    sliderChapterFraction = frac
                                },
                                onChapterScrubFinished = finishChapterScrubAction,
                                onStepChapter = stepChapterAction,
                                onResetCrop = resetCropAction,
                            )
                            else -> PrintCaptionControlsTab(
                                quote = quote,
                                hideChapter = hideChapter,
                                onQuoteChange = { quote = it.take(80) },
                                onToggleHideChapter = { hideChapter = !hideChapter },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onSaveClick,
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(KMR.strings.print_save_png),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Button(
                                onClick = onShareClick,
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                if (isExporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(KMR.strings.print_share),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelPrintExportCanvas(
    imageUri: Uri,
    metadata: PanelPrintMetadata,
    style: PanelPrintStyle,
    finish: PanelPrintFinish,
    crop: PanelCropState,
    displayWindow: ChapterWindowSpec,
    decodedWindow: DecodedArtworkWindow?,
    useCoilFallback: Boolean,
    dimsReady: Boolean,
    quote: String,
    hideChapter: Boolean,
    tintColors: Pair<Color, Color>,
    onViewportMeasured: (IntSize) -> Unit,
    onCropChange: (PanelCropState) -> Unit,
    onResetCrop: () -> Unit,
    onFallbackBitmapReady: (Bitmap) -> Unit,
) {
    val bgColor: Color
    val inkColor: Color
    val mutedColor: Color
    val artWellColor: Color
    when (finish) {
        PanelPrintFinish.PURE_INK -> {
            bgColor = Color(0xFF101114)
            inkColor = Color(0xFFF3F5F8)
            mutedColor = Color(0xFFA0A6B4)
            artWellColor = Color(0xFF181A20)
        }
        PanelPrintFinish.WARM_PAPER -> {
            bgColor = Color(0xFFF4EFE4)
            inkColor = Color(0xFF17181B)
            mutedColor = Color(0xFF5D6068)
            artWellColor = Color(0xFFE9E2D3)
        }
        PanelPrintFinish.AUTO_TINT -> {
            bgColor = Color(0xFF101218)
            inkColor = Color(0xFFF5F7FA)
            mutedColor = Color(0xFFC2C8D6)
            artWellColor = Color(0xFF181B24)
        }
    }

    val dotColor = mochikuDotColor(surfaceColor = bgColor, onBackgroundColor = inkColor)
    val baseModifier = Modifier
        .fillMaxSize()
        .background(bgColor)
        .then(
            when {
                finish == PanelPrintFinish.AUTO_TINT -> {
                    Modifier.background(
                        Brush.radialGradient(
                            colors = listOf(tintColors.first.copy(alpha = 0.72f), Color.Transparent),
                            center = Offset(140f, 160f),
                            radius = 780f,
                        ),
                    ).background(
                        Brush.radialGradient(
                            colors = listOf(tintColors.second.copy(alpha = 0.65f), Color.Transparent),
                            center = Offset(880f, 1200f),
                            radius = 860f,
                        ),
                    )
                }
                style == PanelPrintStyle.CONTACT_SHEET -> {
                    Modifier.mochikuDotMatrix(dotColor = dotColor, spacing = 18.dp, radius = 1.dp)
                }
                else -> Modifier
            },
        )
        .padding(
            horizontal = if (style == PanelPrintStyle.GALLERY_MATTE) 18.dp else 14.dp,
            vertical = if (style == PanelPrintStyle.GALLERY_MATTE) 18.dp else 14.dp,
        )

    Column(
        modifier = baseModifier,
        verticalArrangement = Arrangement.spacedBy(if (style == PanelPrintStyle.GALLERY_MATTE) 11.dp else 8.dp),
    ) {
        if (style == PanelPrintStyle.ZINE_EDITORIAL) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = metadata.mangaTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hideChapter) "PRINT" else metadata.pageLabel.uppercase(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = mutedColor,
                    )
                }
                HorizontalDivider(color = inkColor.copy(alpha = 0.65f))
            }
        } else if (style == PanelPrintStyle.CONTACT_SHEET) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 0.75.dp,
                        color = inkColor.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "MKU FILM PRINT",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    letterSpacing = 1.sp,
                    color = mutedColor,
                )
                Text(
                    text = if (hideChapter) "ARCHIVE" else metadata.pageLabel.uppercase(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    color = mutedColor,
                )
            }
        }

        PanelArtworkViewport(
            imageUri = imageUri,
            artWellColor = artWellColor,
            borderColor = inkColor.copy(alpha = 0.22f),
            crop = crop,
            displayWindow = displayWindow,
            decodedWindow = decodedWindow,
            useCoilFallback = useCoilFallback,
            dimsReady = dimsReady,
            onViewportMeasured = onViewportMeasured,
            onCropChange = onCropChange,
            onResetCrop = onResetCrop,
            onFallbackBitmapReady = onFallbackBitmapReady,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )

        val trimmedQuote = quote.trim()
        if (trimmedQuote.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(inkColor.copy(alpha = 0.75f)),
                )
                Text(
                    text = "“$trimmedQuote”",
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = inkColor.copy(alpha = 0.92f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = metadata.mangaTitle.uppercase(),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    color = inkColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                metadata.author?.takeIf { it.isNotBlank() }?.let { author ->
                    Text(
                        text = author,
                        fontSize = 9.5.sp,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatPrintReference(metadata.chapterName, metadata.pageLabel, hideChapter),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.5.sp,
                    color = inkColor.copy(alpha = 0.85f),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "餅ク MOCHIKU",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = mutedColor,
                )
            }
        }
    }
}

@Composable
private fun PanelArtworkViewport(
    imageUri: Uri,
    artWellColor: Color,
    borderColor: Color,
    crop: PanelCropState,
    displayWindow: ChapterWindowSpec,
    decodedWindow: DecodedArtworkWindow?,
    useCoilFallback: Boolean,
    dimsReady: Boolean,
    onViewportMeasured: (IntSize) -> Unit,
    onCropChange: (PanelCropState) -> Unit,
    onResetCrop: () -> Unit,
    onFallbackBitmapReady: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    val shape = RoundedCornerShape(4.dp)

    val latestCrop by rememberUpdatedState(crop)
    val latestSliceAspect by rememberUpdatedState(displayWindow.sliceAspect)
    val latestBoxSize by rememberUpdatedState(boxSize)
    val latestOnCropChange by rememberUpdatedState(onCropChange)
    val latestOnResetCrop by rememberUpdatedState(onResetCrop)

    val frameAspect = if (boxSize.width > 1 && boxSize.height > 1) {
        boxSize.width.toFloat() / boxSize.height.toFloat()
    } else {
        1f
    }
    val bounds = computeCropBounds(
        imageAspect = displayWindow.sliceAspect,
        frameAspect = frameAspect,
        zoom = crop.zoom,
        fillFrame = crop.fillFrame,
    )
    val stageWidthDp = with(density) { (boxSize.width * bounds.baseWidthRatio).toDp() }
    val stageHeightDp = with(density) { (boxSize.height * bounds.baseHeightRatio).toDp() }

    val fallbackRequest = remember(imageUri, context, useCoilFallback) {
        if (!useCoilFallback) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(imageUri)
                .size(PanelCropState.MAX_ARTWORK_WIDTH_PX, PanelCropState.MAX_WINDOW_HEIGHT_PX)
                .allowHardware(false)
                .build()
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(artWellColor)
            .border(1.dp, borderColor, shape)
            .clipToBounds()
            .onSizeChanged {
                boxSize = it
                onViewportMeasured(it)
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    val currentSize = latestBoxSize
                    val w = currentSize.width.coerceAtLeast(1).toFloat()
                    val h = currentSize.height.coerceAtLeast(1).toFloat()
                    val updated = latestCrop.applyGestureTransform(
                        panDxFraction = pan.x / w,
                        panDyFraction = pan.y / h,
                        zoomChange = zoomChange,
                        focalXFromCenter = (centroid.x - w / 2f) / w,
                        focalYFromCenter = (centroid.y - h / 2f) / h,
                        sliceAspect = latestSliceAspect,
                        frameAspect = w / h,
                    )
                    latestOnCropChange(updated)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { latestOnResetCrop() })
            },
        contentAlignment = Alignment.Center,
    ) {
        val artworkTransformModifier = Modifier
            .requiredSize(stageWidthDp, stageHeightDp)
            .graphicsLayer {
                scaleX = crop.zoom
                scaleY = crop.zoom
                translationX = crop.panXFraction * boxSize.width
                translationY = crop.panYFraction * boxSize.height
            }

        when {
            decodedWindow != null -> {
                val totalHeight = decodedWindow.totalSourceHeightPx.toFloat()
                Column(modifier = artworkTransformModifier) {
                    decodedWindow.tiles.forEach { tile ->
                        val weight = (tile.sourceHeightPx.toFloat() / totalHeight).coerceAtLeast(0.0001f)
                        Image(
                            bitmap = tile.imageBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(weight),
                        )
                    }
                }
            }
            fallbackRequest != null -> {
                AsyncImage(
                    model = fallbackRequest,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    onSuccess = { result ->
                        result.result.image
                            .asDrawable(context.resources)
                            .getBitmapOrNull()
                            ?.let(onFallbackBitmapReady)
                    },
                    modifier = artworkTransformModifier,
                )
            }
            !dimsReady || !useCoilFallback -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrintFrameControlsTab(
    style: PanelPrintStyle,
    finish: PanelPrintFinish,
    ratio: PanelPrintRatio,
    onSelectStyle: (PanelPrintStyle) -> Unit,
    onSelectFinish: (PanelPrintFinish) -> Unit,
    onSelectRatio: (PanelPrintRatio) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                PanelPrintStyle.GALLERY_MATTE to stringResource(KMR.strings.print_style_matte),
                PanelPrintStyle.ZINE_EDITORIAL to stringResource(KMR.strings.print_style_zine),
                PanelPrintStyle.CONTACT_SHEET to stringResource(KMR.strings.print_style_sheet),
            ).forEach { (option, label) ->
                PrintOptionChip(label = label, selected = style == option, onClick = { onSelectStyle(option) })
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                PanelPrintFinish.PURE_INK to stringResource(KMR.strings.print_finish_ink),
                PanelPrintFinish.WARM_PAPER to stringResource(KMR.strings.print_finish_paper),
                PanelPrintFinish.AUTO_TINT to stringResource(KMR.strings.print_finish_tint),
            ).forEach { (option, label) ->
                PrintOptionChip(label = label, selected = finish == option, onClick = { onSelectFinish(option) })
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PanelPrintRatio.entries.forEach { option ->
                PrintOptionChip(
                    label = option.chipLabel,
                    selected = ratio == option,
                    onClick = { onSelectRatio(option) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrintCropControlsTab(
    crop: PanelCropState,
    windowSpec: ChapterWindowSpec,
    cropBounds: CropBounds,
    sliceAspect: Float,
    frameAspect: Float,
    chapterSliderFraction: Float,
    isScrubbingChapter: Boolean,
    onFillChange: (Boolean) -> Unit,
    onZoomChange: (Float) -> Unit,
    onScrollChange: (Float) -> Unit,
    onChapterScrub: (Float) -> Unit,
    onChapterScrubFinished: () -> Unit,
    onStepChapter: (Int) -> Unit,
    onResetCrop: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PrintOptionChip(
                label = stringResource(KMR.strings.print_crop_fit),
                selected = !crop.fillFrame,
                onClick = { onFillChange(false) },
            )
            PrintOptionChip(
                label = stringResource(KMR.strings.print_crop_fill),
                selected = crop.fillFrame,
                onClick = { onFillChange(true) },
            )
            PrintOptionChip(
                label = stringResource(KMR.strings.print_crop_reset),
                selected = false,
                onClick = onResetCrop,
            )
        }

        if (windowSpec.isWindowedChapter) {
            val totalHeight = windowSpec.imageHeight.coerceAtLeast(1)
            val displayCenterY = if (isScrubbingChapter) {
                val maxStart = (totalHeight - windowSpec.windowHeight).coerceAtLeast(0)
                (chapterSliderFraction * maxStart + windowSpec.windowHeight / 2f).toInt()
            } else {
                viewportCenterWorldY(windowSpec, crop, frameAspect)
            }.coerceIn(0, totalHeight)
            val pct = ((displayCenterY.toFloat() / totalHeight.toFloat()) * 100f).toInt().coerceIn(0, 100)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceContainerHigh,
                border = mochikuCardBorderStroke(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${stringResource(KMR.strings.print_crop_chapter)} · $pct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                        )
                        Text(
                            text = String.format(Locale.US, "%,d / %,d px", displayCenterY, totalHeight),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ChapterStepPill(
                            label = stringResource(KMR.strings.print_crop_earlier),
                            enabled = windowSpec.windowStartY > 0,
                            onClick = { onStepChapter(-1) },
                        )
                        Slider(
                            value = chapterSliderFraction.coerceIn(0f, 1f),
                            onValueChange = onChapterScrub,
                            onValueChangeFinished = onChapterScrubFinished,
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f),
                        )
                        ChapterStepPill(
                            label = stringResource(KMR.strings.print_crop_later),
                            enabled = windowSpec.windowEndY < totalHeight,
                            onClick = { onStepChapter(1) },
                        )
                    }
                }
            }
        }

        if (cropBounds.maxPanYFraction > 0.02f) {
            val scrollFraction = crop.verticalScrollFraction(sliceAspect, frameAspect)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(KMR.strings.print_crop_scroll),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Slider(
                    value = scrollFraction,
                    onValueChange = onScrollChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(scrollFraction * 100f).toInt()}%",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = String.format(Locale.US, "%.2fx", crop.zoom),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
            )
            Slider(
                value = crop.zoom,
                onValueChange = onZoomChange,
                valueRange = PanelCropState.MIN_ZOOM..PanelCropState.MAX_ZOOM,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = stringResource(KMR.strings.print_crop_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChapterStepPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = colors.surfaceContainer,
        border = mochikuCardBorderStroke(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.4f),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun PrintCaptionControlsTab(
    quote: String,
    hideChapter: Boolean,
    onQuoteChange: (String) -> Unit,
    onToggleHideChapter: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = quote,
            onValueChange = onQuoteChange,
            placeholder = { Text(stringResource(KMR.strings.print_quote_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        PrintOptionChip(
            label = stringResource(KMR.strings.print_hide_chapter),
            selected = hideChapter,
            onClick = onToggleHideChapter,
        )
    }
}

@Composable
private fun PrintOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        colors = mochikuFilterChipColors(),
        border = if (selected) null else mochikuCardBorderStroke(),
        shape = CircleShape,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        },
    )
}

private fun probeImageDimensions(context: Context, imageUri: Uri): IntSize? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(imageUri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
    }
    if (opts.outWidth > 0 && opts.outHeight > 0) {
        return IntSize(opts.outWidth, opts.outHeight)
    }
    val decoder = context.contentResolver.openInputStream(imageUri)?.use { stream ->
        ImageDecoder.newInstance(stream)
    } ?: return null
    return try {
        if (decoder.width > 0 && decoder.height > 0) {
            IntSize(decoder.width, decoder.height)
        } else {
            null
        }
    } finally {
        decoder.recycle()
    }
}

private fun loadDecodedArtworkWindow(
    context: Context,
    imageUri: Uri,
    windowSpec: ChapterWindowSpec,
    sampleMultiplier: Int,
): DecodedArtworkWindow? {
    val ranges = buildSliceTileRanges(windowSpec.windowStartY, windowSpec.windowEndY)
    if (ranges.isEmpty()) return null

    val sampleSize = calculateArtworkSampleSize(
        imageWidth = windowSpec.imageWidth,
        multiplier = sampleMultiplier,
    )

    val bitmaps = decodeTilesWithImageDecoder(context, imageUri, windowSpec.imageWidth, ranges, sampleSize)
        ?: decodeTilesWithRegionDecoder(context, imageUri, windowSpec.imageWidth, ranges, sampleSize)
        ?: return null

    if (bitmaps.size != ranges.size) return null

    val tiles = bitmaps.mapIndexed { idx, bmp ->
        val software = if (bmp.config == Bitmap.Config.HARDWARE) {
            bmp.copy(Bitmap.Config.ARGB_8888, false) ?: bmp
        } else {
            bmp
        }
        DecodedArtworkTile(
            imageBitmap = software.asImageBitmap(),
            rawBitmap = software,
            sourceHeightPx = ranges[idx].last - ranges[idx].first + 1,
        )
    }
    val tintBmp = tiles.getOrNull(tiles.size / 2)?.rawBitmap
    return DecodedArtworkWindow(
        windowSpec = windowSpec,
        tiles = tiles,
        tintBitmap = tintBmp,
    )
}

private fun decodeTilesWithImageDecoder(
    context: Context,
    imageUri: Uri,
    imageWidth: Int,
    ranges: List<IntRange>,
    sampleSize: Int,
): List<Bitmap>? = decodeRectTiles(
    context = context,
    imageUri = imageUri,
    imageWidth = imageWidth,
    ranges = ranges,
    openDecoder = { stream -> ImageDecoder.newInstance(stream) },
    decodeRegion = { decoder, rect -> decoder.decode(rect, sampleSize) },
    recycleDecoder = { decoder -> decoder.recycle() },
)

private fun decodeTilesWithRegionDecoder(
    context: Context,
    imageUri: Uri,
    imageWidth: Int,
    ranges: List<IntRange>,
    sampleSize: Int,
): List<Bitmap>? {
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return decodeRectTiles(
        context = context,
        imageUri = imageUri,
        imageWidth = imageWidth,
        ranges = ranges,
        openDecoder = { stream ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(stream)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(stream, false)
            }
        },
        decodeRegion = { decoder, rect -> decoder.decodeRegion(rect, opts) },
        recycleDecoder = { decoder -> decoder.recycle() },
    )
}

private inline fun <D> decodeRectTiles(
    context: Context,
    imageUri: Uri,
    imageWidth: Int,
    ranges: List<IntRange>,
    openDecoder: (java.io.InputStream) -> D?,
    decodeRegion: (D, Rect) -> Bitmap?,
    recycleDecoder: (D) -> Unit,
): List<Bitmap>? {
    val decoder = context.contentResolver.openInputStream(imageUri)?.use(openDecoder) ?: return null
    return try {
        val result = ArrayList<Bitmap>(ranges.size)
        for (range in ranges) {
            val rect = Rect(0, range.first, imageWidth, range.last + 1)
            result += decodeRegion(decoder, rect) ?: return null
        }
        result
    } catch (_: Throwable) {
        null
    } finally {
        recycleDecoder(decoder)
    }
}

private fun extractPrintTintPalette(bitmap: Bitmap): Pair<Color, Color>? {
    val safeBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
    } else {
        bitmap
    }
    val palette = Palette.from(safeBitmap).generate()
    val primaryInt = palette.vibrantSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: return null
    val secondaryInt = palette.mutedSwatch?.rgb
        ?: palette.darkVibrantSwatch?.rgb
        ?: palette.lightMutedSwatch?.rgb
        ?: primaryInt
    return darkenPrintTint(Color(primaryInt)) to darkenPrintTint(Color(secondaryInt))
}

private fun darkenPrintTint(color: Color): Color {
    return Color(
        red = (color.red * 0.4f).coerceIn(0.05f, 0.4f),
        green = (color.green * 0.4f).coerceIn(0.05f, 0.4f),
        blue = (color.blue * 0.4f).coerceIn(0.05f, 0.4f),
        alpha = 1f,
    )
}

private suspend fun capturePrintPngBitmap(
    layer: GraphicsLayer,
    ratio: PanelPrintRatio,
): Bitmap {
    val raw = layer.toImageBitmap().asAndroidBitmap()
    val software = if (raw.config == Bitmap.Config.HARDWARE) {
        raw.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        raw
    }
    return withContext(Dispatchers.Default) {
        if (software.width == ratio.widthPx && software.height == ratio.heightPx) {
            software
        } else {
            software.scale(ratio.widthPx, ratio.heightPx)
        }
    }
}

private suspend fun savePrintToGallery(
    context: Context,
    layer: GraphicsLayer,
    ratio: PanelPrintRatio,
    metadata: PanelPrintMetadata,
    hideChapter: Boolean,
) {
    val bitmap = capturePrintPngBitmap(layer, ratio)
    val pngBytes = withContext(Dispatchers.IO) {
        ByteArrayOutputStream().use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                "Bitmap.compress returned false"
            }
            stream.toByteArray()
        }
    }
    val name = buildPanelPrintFilename(
        mangaTitle = metadata.mangaTitle,
        pageLabel = metadata.pageLabel,
        hideChapter = hideChapter,
        timestampMs = System.currentTimeMillis(),
    )
    withContext(Dispatchers.IO) {
        Injekt.get<ImageSaver>().save(
            Image.Page(
                inputStream = { ByteArrayInputStream(pngBytes) },
                name = name,
                location = Location.Pictures.create("Prints"),
            ),
        )
    }
}

private suspend fun sharePrintImage(
    context: Context,
    layer: GraphicsLayer,
    ratio: PanelPrintRatio,
    metadata: PanelPrintMetadata,
    hideChapter: Boolean,
) {
    val bitmap = capturePrintPngBitmap(layer, ratio)
    val uri = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
        shareDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
        val name = buildPanelPrintFilename(
            mangaTitle = metadata.mangaTitle,
            pageLabel = metadata.pageLabel,
            hideChapter = hideChapter,
            timestampMs = System.currentTimeMillis(),
        )
        val outFile = File(shareDir, "$name.png")
        FileOutputStream(outFile).use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                "Bitmap.compress returned false"
            }
        }
        outFile.getUriCompat(context)
    }
    context.startActivity(uri.toShareIntent(context, type = "image/png"))
}
