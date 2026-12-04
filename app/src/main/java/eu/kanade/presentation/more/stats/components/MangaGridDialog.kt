package eu.kanade.presentation.more.stats.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import eu.kanade.presentation.more.profile.MochikuMangaStat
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
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private val TITLE_PRESETS = listOf(
    "MY TOP 9 MANGA",
    "ALL-TIME FAVORITES",
    "2026 READING LOG",
    "COMFORT SERIES",
)

private val DEFAULT_PALETTE_TOP = Color(0xFF282038)
private val DEFAULT_PALETTE_BOTTOM = Color(0xFF152033)

@Composable
fun MangaGridDialog(
    initialCandidates: List<MochikuMangaStat>,
    username: String,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    val initialSlots = remember(initialCandidates) { seedGridSlots(initialCandidates) }
    var slots by remember(initialSlots) { mutableStateOf(initialSlots) }
    var layoutMode by remember { mutableStateOf(GridLayoutMode.CLASSIC_3X3) }
    var ratio by remember { mutableStateOf(GridAspectRatio.SQUARE_1_1) }
    var finish by remember { mutableStateOf(GridFinish.INK_DARK) }
    var showRanks by remember { mutableStateOf(true) }
    var roundedCorners by remember { mutableStateOf(true) }
    var hideUsername by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf(TITLE_PRESETS.first()) }

    var activeTab by remember { mutableIntStateOf(0) }
    var reorderMode by remember { mutableStateOf(false) }
    var firstSwapIndex by remember { mutableStateOf<Int?>(null) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var libraryPool by remember { mutableStateOf<List<MangaGridSlot>?>(null) }
    var paletteColors by remember { mutableStateOf(DEFAULT_PALETTE_TOP to DEFAULT_PALETTE_BOTTOM) }
    var isExporting by remember { mutableStateOf(false) }

    val gridLayer = rememberGraphicsLayer()

    LaunchedEffect(editingSlotIndex) {
        if (editingSlotIndex != null && libraryPool == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { Injekt.get<GetLibraryManga>().await() }
                    .getOrDefault(emptyList())
                    .sortedWith(
                        compareByDescending<LibraryManga> { it.readCount }
                            .thenByDescending { it.lastRead }
                            .thenBy { it.manga.title },
                    )
                    .map { it.toGridSlot() }
            }
            libraryPool = loaded.ifEmpty { initialSlots }
        }
    }

    val performSave: () -> Unit = {
        if (!isExporting) {
            isExporting = true
            scope.launch {
                try {
                    saveGridToGallery(context, gridLayer, ratio, customTitle)
                    context.toast(KMR.strings.grid_saved_gallery)
                } catch (e: Exception) {
                    xLogE("Failed to save 3x3 manga grid", e)
                    context.toast(KMR.strings.grid_export_failed)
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
                    shareGridImage(context, gridLayer, ratio, customTitle)
                } catch (e: Exception) {
                    xLogE("Failed to share 3x3 manga grid", e)
                    context.toast(KMR.strings.grid_export_failed)
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val onTileTap: (Int) -> Unit = { index ->
        if (reorderMode) {
            when {
                firstSwapIndex == null -> {
                    if (index in slots.indices) {
                        firstSwapIndex = index
                    }
                }
                firstSwapIndex == index -> firstSwapIndex = null
                index in slots.indices -> {
                    slots = swapGridSlots(slots, firstSwapIndex!!, index)
                    firstSwapIndex = null
                }
            }
        } else if (slots.isNotEmpty() || libraryPool != null) {
            editingSlotIndex = index.coerceAtMost(slots.size)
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
                            text = stringResource(KMR.strings.grid_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                reorderMode = !reorderMode
                                firstSwapIndex = null
                                if (reorderMode) {
                                    context.toast(KMR.strings.grid_swap_hint)
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = stringResource(KMR.strings.grid_swap_hint),
                                tint = if (reorderMode) colors.primary else colors.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                slots = initialSlots
                                firstSwapIndex = null
                                reorderMode = false
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = stringResource(MR.strings.action_reset),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = onSaveClick,
                            enabled = !isExporting && slots.isNotEmpty(),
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

                // Live Preview Stage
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
                            .clip(RoundedCornerShape(16.dp))
                            .border(mochikuCardBorderStroke(), RoundedCornerShape(16.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    gridLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(gridLayer)
                                },
                        ) {
                            MangaGridExportCanvas(
                                slots = slots,
                                layoutMode = layoutMode,
                                ratio = ratio,
                                finish = finish,
                                paletteColors = paletteColors,
                                title = customTitle.ifBlank { TITLE_PRESETS.first() },
                                username = username,
                                showRanks = showRanks,
                                roundedCorners = roundedCorners,
                                hideUsername = hideUsername,
                                selectedSwapIndex = if (reorderMode) firstSwapIndex else null,
                                onHeroBitmapReady = { bitmap ->
                                    scope.launch(Dispatchers.Default) {
                                        extractHarmonizedPalette(bitmap)?.let { extracted ->
                                            paletteColors = extracted
                                        }
                                    }
                                },
                                onTileTap = onTileTap,
                            )
                        }
                    }
                }

                // Compact 3-Tab Controls Dock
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
                                0 to stringResource(KMR.strings.grid_tab_layout),
                                1 to stringResource(KMR.strings.grid_tab_style),
                                2 to stringResource(KMR.strings.grid_tab_title),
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
                            0 -> GridLayoutControlsTab(
                                layoutMode = layoutMode,
                                ratio = ratio,
                                onSelectLayout = { newLayout ->
                                    layoutMode = newLayout
                                    ratio = resolveEffectiveRatioForLayout(newLayout, ratio)
                                },
                                onSelectRatio = { ratio = it },
                            )
                            1 -> GridStyleControlsTab(
                                finish = finish,
                                showRanks = showRanks,
                                roundedCorners = roundedCorners,
                                hideUsername = hideUsername,
                                onSelectFinish = { finish = it },
                                onToggleRanks = { showRanks = !showRanks },
                                onToggleRounded = { roundedCorners = !roundedCorners },
                                onToggleHideUsername = { hideUsername = !hideUsername },
                            )
                            else -> GridTitleControlsTab(
                                title = customTitle,
                                onTitleChange = { customTitle = it.take(28) },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onSaveClick,
                                enabled = !isExporting && slots.isNotEmpty(),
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
                                    text = stringResource(KMR.strings.grid_save_png),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Button(
                                onClick = onShareClick,
                                enabled = !isExporting && slots.isNotEmpty(),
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
                                    text = stringResource(KMR.strings.grid_share),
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

    val targetSlot = editingSlotIndex
    if (targetSlot != null) {
        MangaGridPickerDialog(
            slotNumber = targetSlot + 1,
            libraryPool = libraryPool,
            onSelectManga = { replacement ->
                slots = if (targetSlot in slots.indices) {
                    replaceGridSlot(slots, targetSlot, replacement)
                } else {
                    (slots + replacement).take(MANGA_GRID_SLOT_COUNT)
                }
                editingSlotIndex = null
            },
            onDismiss = { editingSlotIndex = null },
        )
    }
}

@Composable
private fun MangaGridExportCanvas(
    slots: List<MangaGridSlot>,
    layoutMode: GridLayoutMode,
    ratio: GridAspectRatio,
    finish: GridFinish,
    paletteColors: Pair<Color, Color>,
    title: String,
    username: String,
    showRanks: Boolean,
    roundedCorners: Boolean,
    hideUsername: Boolean,
    selectedSwapIndex: Int?,
    onHeroBitmapReady: (Bitmap) -> Unit,
    onTileTap: (Int) -> Unit,
) {
    val bgColor: Color
    val inkColor: Color
    val mutedColor: Color
    when (finish) {
        GridFinish.INK_DARK -> {
            bgColor = Color(0xFF111216)
            inkColor = Color(0xFFF3F5F8)
            mutedColor = Color(0xFFA0A6B4)
        }
        GridFinish.PAPER_CREAM -> {
            bgColor = Color(0xFFF4EFE4)
            inkColor = Color(0xFF17181B)
            mutedColor = Color(0xFF5D6068)
        }
        GridFinish.COVER_PALETTE -> {
            bgColor = Color(0xFF101218)
            inkColor = Color(0xFFF6F7FA)
            mutedColor = Color(0xFFC0C6D4)
        }
    }
    val dotColor = mochikuDotColor(surfaceColor = bgColor, onBackgroundColor = inkColor)
    val baseModifier = Modifier
        .fillMaxSize()
        .background(bgColor)
        .then(
            if (finish == GridFinish.COVER_PALETTE) {
                Modifier.background(
                    Brush.radialGradient(
                        colors = listOf(paletteColors.first.copy(alpha = 0.72f), Color.Transparent),
                        center = Offset(120f, 140f),
                        radius = 750f,
                    ),
                ).background(
                    Brush.radialGradient(
                        colors = listOf(paletteColors.second.copy(alpha = 0.65f), Color.Transparent),
                        center = Offset(900f, 1200f),
                        radius = 850f,
                    ),
                )
            } else {
                Modifier.mochikuDotMatrix(dotColor = dotColor, spacing = 22.dp, radius = 1.1.dp)
            },
        )
        .padding(
            horizontal = 14.dp,
            vertical = if (ratio == GridAspectRatio.STORY_9_16) 16.dp else 12.dp,
        )

    Column(
        modifier = baseModifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = title.uppercase(),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!hideUsername && username.isNotBlank()) {
                Text(
                    text = "@${username.trim().uppercase()}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (slots.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(KMR.strings.grid_empty_library),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = mutedColor,
                )
            }
        } else {
            when (layoutMode) {
                GridLayoutMode.CLASSIC_3X3,
                GridLayoutMode.ARCHIVIST_INDEX,
                -> {
                    Matrix3x3Section(
                        slots = slots,
                        showRanks = showRanks,
                        roundedCorners = roundedCorners,
                        selectedSwapIndex = selectedSwapIndex,
                        inkColor = inkColor,
                        onHeroBitmapReady = onHeroBitmapReady,
                        onTileTap = onTileTap,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    if (layoutMode == GridLayoutMode.ARCHIVIST_INDEX) {
                        ArchivistIndexLegend(
                            slots = slots,
                            inkColor = inkColor,
                            mutedColor = mutedColor,
                        )
                    }
                }
                GridLayoutMode.HERO_1_PLUS_8 -> {
                    HeroOnePlusEightSection(
                        slots = slots,
                        showRanks = showRanks,
                        roundedCorners = roundedCorners,
                        selectedSwapIndex = selectedSwapIndex,
                        inkColor = inkColor,
                        mutedColor = mutedColor,
                        onHeroBitmapReady = onHeroBitmapReady,
                        onTileTap = onTileTap,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "餅ク MOCHIKU",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = mutedColor,
            )
            Text(
                text = ratio.label,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.5.sp,
                color = mutedColor,
            )
        }
    }
}

@Composable
private fun Matrix3x3Section(
    slots: List<MangaGridSlot>,
    showRanks: Boolean,
    roundedCorners: Boolean,
    selectedSwapIndex: Int?,
    inkColor: Color,
    onHeroBitmapReady: (Bitmap) -> Unit,
    onTileTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for (row in 0 until 3) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                for (col in 0 until 3) {
                    val index = row * 3 + col
                    GridTileCell(
                        slot = slots.getOrNull(index),
                        index = index,
                        showRank = showRanks,
                        roundedCorners = roundedCorners,
                        isSelectedForSwap = selectedSwapIndex == index,
                        inkColor = inkColor,
                        onBitmapReady = if (index == 0) onHeroBitmapReady else null,
                        onClick = { onTileTap(index) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroOnePlusEightSection(
    slots: List<MangaGridSlot>,
    showRanks: Boolean,
    roundedCorners: Boolean,
    selectedSwapIndex: Int?,
    inkColor: Color,
    mutedColor: Color,
    onHeroBitmapReady: (Bitmap) -> Unit,
    onTileTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tileShape = RoundedCornerShape(if (roundedCorners) 9.dp else 3.dp)
    val hero = slots.firstOrNull()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (hero != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(tileShape)
                    .background(inkColor.copy(alpha = 0.06f))
                    .border(
                        width = if (selectedSwapIndex == 0) 2.dp else 1.dp,
                        color = if (selectedSwapIndex == 0) MaterialTheme.colorScheme.primary else inkColor.copy(alpha = 0.16f),
                        shape = tileShape,
                    )
                    .clickable { onTileTap(0) }
                    .padding(7.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GridTileCell(
                    slot = hero,
                    index = 0,
                    showRank = showRanks,
                    roundedCorners = roundedCorners,
                    isSelectedForSwap = false,
                    inkColor = inkColor,
                    onBitmapReady = onHeroBitmapReady,
                    onClick = { onTileTap(0) },
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(2f / 3f),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#1 FAVORITE PICK",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = mutedColor,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = hero.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    hero.author?.takeIf { it.isNotBlank() }?.let { author ->
                        Text(
                            text = author,
                            fontSize = 10.sp,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (row in 0 until 2) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (col in 0 until 4) {
                        val index = 1 + row * 4 + col
                        GridTileCell(
                            slot = slots.getOrNull(index),
                            index = index,
                            showRank = showRanks,
                            roundedCorners = roundedCorners,
                            isSelectedForSwap = selectedSwapIndex == index,
                            inkColor = inkColor,
                            onBitmapReady = null,
                            onClick = { onTileTap(index) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GridTileCell(
    slot: MangaGridSlot?,
    index: Int,
    showRank: Boolean,
    roundedCorners: Boolean,
    isSelectedForSwap: Boolean,
    inkColor: Color,
    onBitmapReady: ((Bitmap) -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(if (roundedCorners) 7.dp else 2.dp)
    val borderColor = if (isSelectedForSwap) {
        MaterialTheme.colorScheme.primary
    } else {
        inkColor.copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(inkColor.copy(alpha = 0.08f))
            .border(if (isSelectedForSwap) 2.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick),
    ) {
        if (slot != null) {
            val request = remember(slot.cover, context) {
                ImageRequest.Builder(context)
                    .data(slot.cover)
                    .allowHardware(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = slot.title,
                contentScale = ContentScale.Crop,
                onSuccess = { result ->
                    if (onBitmapReady != null) {
                        result.result.image
                            .asDrawable(context.resources)
                            .getBitmapOrNull()
                            ?.let(onBitmapReady)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (showRank) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "${index + 1}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        } else {
            Text(
                text = "+",
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                color = inkColor.copy(alpha = 0.35f),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun ArchivistIndexLegend(
    slots: List<MangaGridSlot>,
    inkColor: Color,
    mutedColor: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val pairs = slots.take(MANGA_GRID_SLOT_COUNT).chunked(2)
        pairs.forEachIndexed { pairIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEachIndexed { offset, slot ->
                    val rank = pairIdx * 2 + offset + 1
                    Text(
                        text = "0$rank ${slot.title}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        color = if (offset == 0) inkColor else mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GridLayoutControlsTab(
    layoutMode: GridLayoutMode,
    ratio: GridAspectRatio,
    onSelectLayout: (GridLayoutMode) -> Unit,
    onSelectRatio: (GridAspectRatio) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                GridLayoutMode.CLASSIC_3X3 to stringResource(KMR.strings.grid_layout_classic),
                GridLayoutMode.ARCHIVIST_INDEX to stringResource(KMR.strings.grid_layout_index),
                GridLayoutMode.HERO_1_PLUS_8 to stringResource(KMR.strings.grid_layout_hero8),
            ).forEach { (mode, label) ->
                GridOptionChip(
                    label = label,
                    selected = layoutMode == mode,
                    onClick = { onSelectLayout(mode) },
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GridAspectRatio.entries.forEach { option ->
                GridOptionChip(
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
private fun GridStyleControlsTab(
    finish: GridFinish,
    showRanks: Boolean,
    roundedCorners: Boolean,
    hideUsername: Boolean,
    onSelectFinish: (GridFinish) -> Unit,
    onToggleRanks: () -> Unit,
    onToggleRounded: () -> Unit,
    onToggleHideUsername: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                GridFinish.INK_DARK to stringResource(KMR.strings.grid_finish_ink),
                GridFinish.PAPER_CREAM to stringResource(KMR.strings.grid_finish_paper),
                GridFinish.COVER_PALETTE to stringResource(KMR.strings.grid_finish_palette),
            ).forEach { (option, label) ->
                GridOptionChip(
                    label = label,
                    selected = finish == option,
                    onClick = { onSelectFinish(option) },
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GridOptionChip(
                label = stringResource(KMR.strings.grid_toggle_ranks),
                selected = showRanks,
                onClick = onToggleRanks,
            )
            GridOptionChip(
                label = stringResource(KMR.strings.grid_toggle_rounded),
                selected = roundedCorners,
                onClick = onToggleRounded,
            )
            GridOptionChip(
                label = stringResource(KMR.strings.grid_toggle_hide_user),
                selected = hideUsername,
                onClick = onToggleHideUsername,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GridTitleControlsTab(
    title: String,
    onTitleChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TITLE_PRESETS.forEach { preset ->
                GridOptionChip(
                    label = preset,
                    selected = title.equals(preset, ignoreCase = true),
                    onClick = { onTitleChange(preset) },
                )
            }
        }
    }
}

@Composable
private fun GridOptionChip(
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

@Composable
private fun MangaGridPickerDialog(
    slotNumber: Int,
    libraryPool: List<MangaGridSlot>?,
    onSelectManga: (MangaGridSlot) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(libraryPool, query) {
        val list = libraryPool.orEmpty()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            list
        } else {
            list.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.author?.contains(trimmed, ignoreCase = true) == true
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.grid_replace_slot, slotNumber)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(KMR.strings.grid_picker_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                if (libraryPool == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.mangaId }) { candidate ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectManga(candidate) },
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                AsyncImage(
                                    model = remember(candidate.cover, context) {
                                        ImageRequest.Builder(context)
                                            .data(candidate.cover)
                                            .build()
                                    },
                                    contentDescription = candidate.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(mochikuCardBorderStroke(), RoundedCornerShape(8.dp)),
                                )
                                Text(
                                    text = candidate.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_close))
            }
        },
    )
}

private fun extractHarmonizedPalette(bitmap: Bitmap): Pair<Color, Color>? {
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
    return darkenTint(Color(primaryInt)) to darkenTint(Color(secondaryInt))
}

private fun darkenTint(color: Color): Color {
    return Color(
        red = (color.red * 0.42f).coerceIn(0.05f, 0.42f),
        green = (color.green * 0.42f).coerceIn(0.05f, 0.42f),
        blue = (color.blue * 0.42f).coerceIn(0.05f, 0.42f),
        alpha = 1f,
    )
}

private suspend fun captureGridPngBitmap(
    layer: GraphicsLayer,
    ratio: GridAspectRatio,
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

private suspend fun saveGridToGallery(
    context: Context,
    layer: GraphicsLayer,
    ratio: GridAspectRatio,
    title: String,
) {
    val bitmap = captureGridPngBitmap(layer, ratio)
    val pngBytes = withContext(Dispatchers.IO) {
        ByteArrayOutputStream().use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                "Bitmap.compress returned false"
            }
            stream.toByteArray()
        }
    }
    val fileName = buildGridFilename(title, System.currentTimeMillis())
    withContext(Dispatchers.IO) {
        Injekt.get<ImageSaver>().save(
            Image.Page(
                inputStream = { ByteArrayInputStream(pngBytes) },
                name = fileName,
                location = Location.Pictures.create("Grids"),
            ),
        )
    }
}

private suspend fun shareGridImage(
    context: Context,
    layer: GraphicsLayer,
    ratio: GridAspectRatio,
    title: String,
) {
    val bitmap = captureGridPngBitmap(layer, ratio)
    val uri = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
        shareDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
        val outFile = File(shareDir, "${buildGridFilename(title, System.currentTimeMillis())}.png")
        FileOutputStream(outFile).use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                "Bitmap.compress returned false"
            }
        }
        outFile.getUriCompat(context)
    }
    context.startActivity(uri.toShareIntent(context, type = "image/png"))
}
