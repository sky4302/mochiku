package eu.kanade.presentation.more.stats.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import eu.kanade.presentation.components.mochikuCardBorderStroke
import eu.kanade.presentation.more.profile.ID_CARD_ASPECT
import eu.kanade.presentation.more.profile.MochikuIdCardBackContent
import eu.kanade.presentation.more.profile.MochikuIdCardFrontContent
import eu.kanade.presentation.more.profile.MochikuRecapData
import eu.kanade.presentation.more.profile.RecapRangeMode
import eu.kanade.presentation.more.profile.computePeakSharePercent
import eu.kanade.presentation.more.profile.mochikuDotColor
import eu.kanade.presentation.more.profile.mochikuDotMatrix
import eu.kanade.presentation.more.profile.resolveReadingTimePersona
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import tachiyomi.domain.history.model.PassportStamp
import tachiyomi.domain.history.model.StampState
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

data class RecapShareMangaRow(
    val title: String,
    val durationFormatted: String,
    val chaptersRead: Int,
    val author: String? = null,
    val cover: MangaCover? = null,
)

data class RecapShareAuthorRow(
    val author: String,
    val durationFormatted: String,
    val chaptersRead: Int,
)

data class RecapShareData(
    val monthLabel: String,
    val yearMonthCode: String,
    val username: String,
    val photoPath: String?,
    val cardNumber: String,
    val joinedDate: String,
    val chaptersRead: Int,
    val durationFormatted: String,
    val libraryCount: Int,
    val topMangaList: List<RecapShareMangaRow>,
    val topAuthorList: List<RecapShareAuthorRow> = emptyList(),
    val unlockedStamps: List<StampState> = emptyList(),
    val isYear: Boolean = false,
    val favoriteWeekday: String? = null,
    val peakRangeLabel: String? = null,
    val peakSharePct: Int = 0,
    val personaBadge: String? = null,
    val personaTagline: String? = null,
    val hourlyBuckets: List<Long> = emptyList(),
    val hourlyPeakHours: Set<Int> = emptySet(),
    val rankLabel: String? = null,
)

internal fun buildRecapShareData(
    recapData: MochikuRecapData?,
    rangeMode: RecapRangeMode,
    username: String,
    photoPath: String?,
    cardNumber: String,
    joinedDate: String,
    chaptersRead: Int,
    durationFormatted: String,
    libraryCount: Int,
    passportStamps: List<StampState>,
): RecapShareData {
    val isYearMode = rangeMode == RecapRangeMode.YEAR
    val now = LocalDate.now()
    val monthName = recapData?.monthName ?: now.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val year = recapData?.year ?: now.year
    val persona = recapData?.let { resolveReadingTimePersona(it.hourlyBuckets, it.hourlyPeakHours) }
    val peakSharePct = recapData?.let { computePeakSharePercent(it.hourlyBuckets, it.hourlyPeakHours) } ?: 0
    val rankLabel = when {
        chaptersRead >= 20 -> "S-RANK"
        chaptersRead >= 10 -> "A-RANK"
        else -> "ADVENTURER"
    }
    return RecapShareData(
        monthLabel = if (isYearMode) "$year Annual" else "$monthName $year",
        yearMonthCode = if (isYearMode) year.toString() else String.format(Locale.US, "%d-%02d", year, now.monthValue),
        username = username,
        photoPath = photoPath,
        cardNumber = cardNumber,
        joinedDate = joinedDate,
        chaptersRead = chaptersRead,
        durationFormatted = durationFormatted,
        libraryCount = libraryCount,
        topMangaList = recapData?.topMangaList?.map {
            RecapShareMangaRow(
                title = it.title,
                durationFormatted = it.durationFormatted,
                chaptersRead = it.chaptersRead,
                author = it.author,
                cover = it.cover,
            )
        }.orEmpty(),
        topAuthorList = recapData?.topAuthorList?.map {
            RecapShareAuthorRow(
                author = it.author,
                durationFormatted = it.durationFormatted,
                chaptersRead = it.chaptersRead,
            )
        }.orEmpty(),
        unlockedStamps = passportStamps.filter { it.isUnlocked },
        isYear = isYearMode,
        favoriteWeekday = recapData?.favoriteWeekday,
        peakRangeLabel = recapData?.hourlyPeakRangeLabel,
        peakSharePct = peakSharePct,
        personaBadge = persona?.badgeLabel,
        personaTagline = persona?.tagline,
        hourlyBuckets = recapData?.hourlyBuckets.orEmpty(),
        hourlyPeakHours = recapData?.hourlyPeakHours.orEmpty(),
        rankLabel = rankLabel,
    )
}

private fun RecapShareData.sanitized(hideDetails: Boolean): RecapShareData {
    if (!hideDetails) return this
    return copy(
        username = "Reader",
        photoPath = null,
        cardNumber = "••••••••••",
        topMangaList = topMangaList.mapIndexed { index, row ->
            row.copy(
                title = "Series ${index + 1}",
                author = row.author?.let { "Author ${index + 1}" },
                cover = null,
            )
        },
        topAuthorList = topAuthorList.mapIndexed { index, row ->
            row.copy(author = "Author ${index + 1}")
        },
    )
}

@Composable
fun TopFiveShareCard(
    data: RecapShareData,
    hideDetails: Boolean,
    modifier: Modifier = Modifier,
) {
    val effective = data.sanitized(hideDetails)
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val topFive = remember(effective.topMangaList) { effective.topMangaList.take(5) }
    val heroChapters = topFive.firstOrNull()?.chaptersRead?.coerceAtLeast(1) ?: 1

    StoryCardShell(
        monthLabel = effective.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainer,
                border = mochikuCardBorderStroke(),
            ) {
                Text(
                    text = "✦ ${effective.chaptersRead} CH · ${effective.rankLabel ?: "ARCHIVE"} ✦",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Text(
                text = "${effective.username}'s Top 5",
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                color = colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (topFive.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surfaceContainer,
                    border = mochikuCardBorderStroke(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Read chapters to build your Top 5 card.",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                topFive.forEachIndexed { idx, row ->
                    val isFirst = idx == 0
                    val ratio = (row.chaptersRead.toFloat() / heroChapters.toFloat()).coerceIn(0.08f, 1f)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isFirst) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainer,
                        border = if (isFirst) {
                            BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.6f))
                        } else {
                            mochikuCardBorderStroke()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 9.dp, vertical = if (isFirst) 8.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                fontSize = if (isFirst) 13.sp else 11.sp,
                                color = if (isFirst) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(20.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .width(if (isFirst) 30.dp else 24.dp)
                                    .height(if (isFirst) 42.dp else 33.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (row.cover != null) {
                                    val req = remember(row.cover) {
                                        ImageRequest.Builder(context)
                                            .data(row.cover)
                                            .size(240, 340)
                                            .allowHardware(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = req,
                                        contentDescription = row.title,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Book,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = row.title,
                                        fontSize = if (isFirst) 11.5.sp else 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isFirst) colorScheme.primary else colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp),
                                    )
                                    Text(
                                        text = "${row.chaptersRead} ch",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(colorScheme.surfaceContainerHighest),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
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
            }
        }
    }
}

@Composable
fun TempoShareCard(
    data: RecapShareData,
    hideDetails: Boolean,
    modifier: Modifier = Modifier,
) {
    val effective = data.sanitized(hideDetails)
    val colorScheme = MaterialTheme.colorScheme
    val buckets = remember(effective.hourlyBuckets) {
        if (effective.hourlyBuckets.size == 24) effective.hourlyBuckets else List(24) { 0L }
    }
    val maxWeight = buckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L

    StoryCardShell(
        monthLabel = effective.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            effective.favoriteWeekday?.let { day ->
                Text(
                    text = "PEAK DAY · ${day.uppercase(Locale.ENGLISH)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = effective.peakRangeLabel ?: "NO PEAK HOUR YET",
                fontFamily = FontFamily.Monospace,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = if (effective.peakRangeLabel != null) colorScheme.primary else colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                border = mochikuCardBorderStroke(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        for (hr in 0 until 24) {
                            val value = buckets[hr]
                            val isPeak = hr in effective.hourlyPeakHours
                            val barH = if (value <= 0L) 3.dp else (6f + 64f * (value.toFloat() / maxWeight.toFloat())).dp
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(barH)
                                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                    .background(if (isPeak) colorScheme.primary else colorScheme.surfaceContainerHighest),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf("00", "06", "12", "18", "23").forEach { lbl ->
                            Text(lbl, fontFamily = FontFamily.Monospace, fontSize = 8.sp, color = colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            effective.personaBadge?.let { badge ->
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainer,
                    border = mochikuCardBorderStroke(),
                ) {
                    Text(
                        text = "✦ $badge ✦",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            }

            if (effective.peakSharePct > 0) {
                Text(
                    text = "${effective.peakSharePct}% of reading happened here",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                )
            }

            StorySummaryStrip(
                chaptersRead = effective.chaptersRead,
                durationFormatted = effective.durationFormatted,
                libraryCount = effective.libraryCount,
            )
        }
    }
}

@Composable
fun ReceiptShareCard(
    data: RecapShareData,
    hideDetails: Boolean,
    modifier: Modifier = Modifier,
) {
    val effective = data.sanitized(hideDetails)
    StoryCardShell(
        monthLabel = effective.monthLabel,
        modifier = modifier,
    ) {
        MochikuThermalReceiptPaper(
            username = effective.username,
            cardNumberSuffix = if (hideDetails) "••••" else effective.cardNumber.takeLast(4),
            topMangaList = effective.topMangaList,
            topAuthorList = effective.topAuthorList,
            chaptersRead = effective.chaptersRead,
            durationFormatted = effective.durationFormatted,
            isYearMode = effective.isYear,
            modifier = Modifier.fillMaxWidth(0.92f),
        )
    }
}

@Composable
fun ReaderIdShareCard(
    data: RecapShareData,
    hideDetails: Boolean,
    modifier: Modifier = Modifier,
    onImageReadyChanged: (Boolean) -> Unit = {},
) {
    val effective = data.sanitized(hideDetails)
    val avatarPath = effective.photoPath
    var avatarLoaded by remember(avatarPath) { mutableStateOf(avatarPath == null) }

    LaunchedEffect(avatarPath, avatarLoaded) {
        onImageReadyChanged(avatarLoaded)
    }

    StoryCardShell(
        monthLabel = effective.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ID_CARD_ASPECT)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                MochikuIdCardFrontContent(
                    username = effective.username,
                    photoPath = avatarPath,
                    cardNumber = effective.cardNumber,
                    joinedDate = effective.joinedDate,
                    onEditProfileClick = null,
                    hintText = "MOCHIKU PASSPORT",
                    disableHardwareBitmap = true,
                    onAvatarSettled = { avatarLoaded = true },
                    recentStamps = effective.unlockedStamps,
                )
            }

            StorySummaryStrip(
                chaptersRead = effective.chaptersRead,
                durationFormatted = effective.durationFormatted,
                libraryCount = effective.libraryCount,
            )
        }
    }
}

@Composable
fun BarcodeShareCard(
    data: RecapShareData,
    hideDetails: Boolean,
    modifier: Modifier = Modifier,
) {
    val effective = data.sanitized(hideDetails)
    val barcodePayload = if (hideDetails) {
        "MKU-${effective.yearMonthCode}-MASKED"
    } else {
        "MFY${effective.yearMonthCode} ${effective.cardNumber}"
    }
    val barcodeLabel = if (hideDetails) {
        "MKU-${effective.yearMonthCode}-••••"
    } else {
        "MFY ${effective.yearMonthCode}  ${effective.cardNumber.takeLast(8).chunked(4).joinToString(" ")}"
    }

    StoryCardShell(
        monthLabel = effective.monthLabel,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ID_CARD_ASPECT)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                MochikuIdCardBackContent(
                    cardNumber = effective.cardNumber,
                    username = effective.username,
                    isScanning = false,
                    isVerified = false,
                    barcodePayload = barcodePayload,
                    barcodeLabel = barcodeLabel,
                    statusText = "${effective.chaptersRead} CHAPTERS VERIFIED",
                )
            }

            StorySummaryStrip(
                chaptersRead = effective.chaptersRead,
                durationFormatted = effective.durationFormatted,
                libraryCount = effective.libraryCount,
            )
        }
    }
}

@Composable
fun StampsShareCard(
    data: RecapShareData,
    hideDetails: Boolean,
    modifier: Modifier = Modifier,
) {
    val effective = data.sanitized(hideDetails)
    val earnedStamps = remember(effective.unlockedStamps) {
        effective.unlockedStamps.filter { it.isUnlocked }
    }
    val colorScheme = MaterialTheme.colorScheme

    StoryCardShell(
        monthLabel = effective.monthLabel,
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${effective.username.uppercase()}'S STAMPS",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${earnedStamps.size} / ${PassportStamp.entries.size} MILESTONES",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onSurface,
                    )
                }

                if (earnedStamps.isEmpty()) {
                    Text(
                        text = stringResource(KMR.strings.recap_share_stamps_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        earnedStamps.chunked(3).forEach { rowStamps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                rowStamps.forEach { state ->
                                    PassportStampBadge(
                                        state = state,
                                        size = 84.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryCardShell(
    monthLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val backgroundColor = colorScheme.background
    val dotColor = mochikuDotColor(surfaceColor = backgroundColor, onBackgroundColor = colorScheme.onBackground)
    val labelColor = colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
            .background(backgroundColor)
            .mochikuDotMatrix(dotColor = dotColor, spacing = 28.dp, radius = 1.3.dp)
            .padding(horizontal = 20.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = monthLabel.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = labelColor,
        )

        Spacer(Modifier.weight(1f))
        content()
        Spacer(Modifier.weight(1f))

        Text(
            text = "餅ク Mochiku",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = labelColor,
        )
    }
}

@Composable
private fun StorySummaryStrip(
    chaptersRead: Int,
    durationFormatted: String,
    libraryCount: Int,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            StoryStatMetric(value = durationFormatted, label = "TIME")
            StoryStatMetric(value = "$chaptersRead", label = "CHAPTERS")
            StoryStatMetric(value = "$libraryCount", label = "TITLES")
        }
    }
}

@Composable
private fun StoryStatMetric(value: String, label: String) {
    val colorScheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = colorScheme.onSurface,
        )
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            color = colorScheme.onSurfaceVariant,
        )
    }
}

/** Shared vintage serrated thermal receipt card reused by both the Stats dialog and 9:16 Share Card. */
@Composable
internal fun MochikuThermalReceiptPaper(
    username: String,
    cardNumberSuffix: String,
    topMangaList: List<RecapShareMangaRow>,
    chaptersRead: Int,
    durationFormatted: String,
    modifier: Modifier = Modifier,
    topAuthorList: List<RecapShareAuthorRow> = emptyList(),
    isYearMode: Boolean = false,
    footerContent: @Composable ColumnScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .drawBehind {
                val teethCount = 14
                val teethHeight = 12.dp.toPx()
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height - teethHeight)
                    val toothWidth = size.width / teethCount
                    for (i in teethCount downTo 1) {
                        val midX = (i - 0.5f) * toothWidth
                        val startX = (i - 1) * toothWidth
                        lineTo(midX, size.height)
                        lineTo(startX, size.height - teethHeight)
                    }
                    close()
                }
                drawPath(path, color = Color(0xFFF6F6F4))
                drawPath(path, color = Color(0x2B000000), style = Stroke(width = 1.dp.toPx()))
            }
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "MOCHIKU MANGA MART",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = Color.Black,
            )
            Text(
                text = "餅ク · FRESH STORIES DAILY",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF555555),
            )
            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("READER: $username", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color.Black)
                Text("TXN: #$cardNumberSuffix", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color.Black)
            }
            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )

            if (topAuthorList.isNotEmpty()) {
                Text(
                    text = "TOP AUTHORS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF444444),
                    modifier = Modifier.fillMaxWidth(),
                )
                topAuthorList.take(4).forEach { item ->
                    ReceiptItemRow(
                        label = "${item.chaptersRead}x ${item.author}",
                        trailing = "- ${item.durationFormatted}",
                    )
                }
                Text(
                    text = "TOP MANGA",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF444444),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (topMangaList.isNotEmpty()) {
                val maxMangaRows = if (topAuthorList.isNotEmpty()) 5 else 8
                topMangaList.take(maxMangaRows).forEach { item ->
                    ReceiptItemRow(
                        label = "${item.chaptersRead}x ${item.title}",
                        trailing = "- ${item.durationFormatted}",
                    )
                }
            } else {
                Text(
                    text = "No reading history recorded this ${if (isYearMode) "year" else "month"}.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF666666),
                )
            }

            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TOTAL CHAPTERS:", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.Black)
                Text("$chaptersRead", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color.Black)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("READ DURATION:", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.Black)
                Text(durationFormatted, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color.Black)
            }
            Text(
                text = "--------------------------------------",
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF888888),
            )
            Text(
                text = "END OF LINE",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                color = Color.Black,
            )
            Text(
                text = "||||||| | ||||| |||| | ||||||||",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
            )

            footerContent()
        }
    }
}

@Composable
private fun ReceiptItemRow(
    label: String,
    trailing: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            color = Color(0xFF222222),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = trailing,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF444444),
        )
    }
}

private val SampleShareData = RecapShareData(
    monthLabel = "November 2026",
    yearMonthCode = "2026-11",
    username = "Fify",
    photoPath = null,
    cardNumber = "61280033952",
    joinedDate = "10 Nov 2026",
    chaptersRead = 42,
    durationFormatted = "6h 18m",
    libraryCount = 128,
    topMangaList = listOf(
        RecapShareMangaRow("One Piece", "2h 10m", 15),
        RecapShareMangaRow("Sakamoto Days", "1h 45m", 12),
        RecapShareMangaRow("Kagurabachi", "1h 12m", 9),
    ),
    unlockedStamps = listOf(
        StampState(PassportStamp.FIRST_PAGE, 1, 1, unlockedAt = 1_794_300_000_000L, isSeen = true),
        StampState(PassportStamp.BOOKWORM_100, 100, 100, unlockedAt = 1_794_310_000_000L, isSeen = true),
        StampState(PassportStamp.STREAK_7, 7, 7, unlockedAt = 1_794_320_000_000L, isSeen = true),
    ),
)

@PreviewLightDark
@Composable
private fun ReceiptShareCardPreview() {
    TachiyomiPreviewTheme {
        ReceiptShareCard(data = SampleShareData, hideDetails = false)
    }
}

@PreviewLightDark
@Composable
private fun ReaderIdShareCardPreview() {
    TachiyomiPreviewTheme {
        ReaderIdShareCard(data = SampleShareData, hideDetails = false)
    }
}

@PreviewLightDark
@Composable
private fun BarcodeShareCardPreview() {
    TachiyomiPreviewTheme {
        BarcodeShareCard(data = SampleShareData, hideDetails = true)
    }
}

@PreviewLightDark
@Composable
private fun StampsShareCardPreview() {
    TachiyomiPreviewTheme {
        StampsShareCard(data = SampleShareData, hideDetails = false)
    }
}
