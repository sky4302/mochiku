package eu.kanade.presentation.reader.print

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

@Composable
fun PanelPrintDialog(
    imageUri: Uri,
    metadata: PanelPrintMetadata,
    onDismissRequest: () -> Unit,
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
                        IconButton(onClick = { crop = PanelCropState() }) {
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
                                quote = quote,
                                hideChapter = hideChapter,
                                tintColors = tintColors,
                                onCropChange = { crop = it },
                                onResetCrop = { crop = PanelCropState() },
                                onBitmapReady = { bmp ->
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
                                onFillChange = { crop = crop.withFillFrame(it) },
                                onZoomChange = { crop = crop.withZoom(it) },
                                onResetCrop = { crop = PanelCropState() },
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
    quote: String,
    hideChapter: Boolean,
    tintColors: Pair<Color, Color>,
    onCropChange: (PanelCropState) -> Unit,
    onResetCrop: () -> Unit,
    onBitmapReady: (Bitmap) -> Unit,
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
            onCropChange = onCropChange,
            onResetCrop = onResetCrop,
            onBitmapReady = onBitmapReady,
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
    onCropChange: (PanelCropState) -> Unit,
    onResetCrop: () -> Unit,
    onBitmapReady: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    val shape = RoundedCornerShape(4.dp)

    val request = remember(imageUri, context) {
        ImageRequest.Builder(context)
            .data(imageUri)
            .size(1440, 4096)
            .allowHardware(false)
            .build()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(artWellColor)
            .border(1.dp, borderColor, shape)
            .clipToBounds()
            .onSizeChanged { boxSize = it }
            .pointerInput(crop.fillFrame) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val w = boxSize.width.coerceAtLeast(1).toFloat()
                    val h = boxSize.height.coerceAtLeast(1).toFloat()
                    val updated = PanelCropState.clamped(
                        zoom = crop.zoom * zoomChange,
                        panXFraction = crop.panXFraction + pan.x / w,
                        panYFraction = crop.panYFraction + pan.y / h,
                        fillFrame = crop.fillFrame,
                    )
                    onCropChange(updated)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onResetCrop() })
            },
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = if (crop.fillFrame) ContentScale.Crop else ContentScale.Fit,
            onSuccess = { result ->
                result.result.image
                    .asDrawable(context.resources)
                    .getBitmapOrNull()
                    ?.let(onBitmapReady)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = crop.zoom
                    scaleY = crop.zoom
                    translationX = crop.panXFraction * size.width
                    translationY = crop.panYFraction * size.height
                },
        )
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
    onFillChange: (Boolean) -> Unit,
    onZoomChange: (Float) -> Unit,
    onResetCrop: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
