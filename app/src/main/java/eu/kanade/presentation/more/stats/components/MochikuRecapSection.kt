package eu.kanade.presentation.more.stats.components

// KMK -->
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import eu.kanade.presentation.more.profile.MochikuEditProfileDialog
import eu.kanade.presentation.more.profile.MochikuIdCard
import eu.kanade.presentation.more.profile.MochikuStoryRecapDialog
import eu.kanade.presentation.more.profile.OtakuRankLadderDialog
import eu.kanade.presentation.more.profile.OtakuRankSummaryCard
import eu.kanade.presentation.more.profile.PassportDialog
import eu.kanade.presentation.more.profile.PassportPage
import eu.kanade.presentation.more.profile.PassportReceipt
import eu.kanade.presentation.more.profile.ReaderPassport
import eu.kanade.presentation.more.profile.RecapRangeMode
import eu.kanade.presentation.more.profile.SharePrivacy
import tachiyomi.domain.history.model.StampState
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

private enum class RecapAction { Verify, Story, Receipt, ShareReceipt, ShareId }

@Composable
fun MochikuRecapSection(
    passport: ReaderPassport,
    loadGridLibrary: suspend () -> List<MangaGridSlot>,
    passportStamps: List<StampState> = emptyList(),
) {
    val profile by passport.profile.collectAsState()
    val (username, photoPath, cardNumber, joinedDate) = profile
    val page by passport.page.collectAsState()
    val rangeMode = page.range
    val snapshot = (page as? PassportPage.Ready)?.snapshot
    val recapData = snapshot?.data
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showGridDialog by remember { mutableStateOf(false) }
    var showRankLadderDialog by remember { mutableStateOf(false) }
    var action by remember(rangeMode) { mutableStateOf<RecapAction?>(null) }
    val effectiveChapters = recapData?.monthChaptersRead ?: 0
    val minChaptersRequired = recapData?.chapterTarget ?: 1
    val unlockProgress = (effectiveChapters.toFloat() / minChaptersRequired).coerceIn(0f, 1f)
    val isUnlocked = effectiveChapters >= minChaptersRequired
    val isYearMode = rangeMode == RecapRangeMode.YEAR

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Section Header & Range Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = "Mochiku Manga Passport & Recap",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Adapted from Mochy-Music · 100% On-Device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }

            // Month / Year toggle pill
            Row(
                modifier = Modifier
                    .wrapContentWidth()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(2.dp),
            ) {
                listOf(RecapRangeMode.MONTH to "Month", RecapRangeMode.YEAR to "Year").forEach { (mode, label) ->
                    val selected = rangeMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { if (!selected) passport.recap(mode) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // The Signature Mochy 3D ID Card (tapping opens centered auto-flip + scratch stage)
        MochikuIdCard(
            username = username,
            photoPath = photoPath,
            cardNumber = cardNumber,
            joinedDate = joinedDate,
            onEditProfileClick = { showEditProfileDialog = true },
            onLaunchRecap = { action = RecapAction.Verify },
            // KMK -->
            recentStamps = passportStamps,
            rankBadge = recapData?.rankProgress?.idBadgeText,
            rankTier = recapData?.rankProgress?.tier,
            // KMK <--
        )

        if (page is PassportPage.Failed) {
            OutlinedButton(onClick = passport::retry) { Text(stringResource(KMR.strings.recap_retry)) }
        }

        // Barcode Unlock Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (!isYearMode) "Monthly Rewind Verification" else "Annual Rewind Verification",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val periodNoun = if (isYearMode) "year" else "month"
                        Text(
                            text = if (recapData == null) {
                                if (page is PassportPage.Failed) "—" else stringResource(MR.strings.loading)
                            } else if (isUnlocked) {
                                "Requirements met! Tap the card above to scan barcode, or launch recap below."
                            } else {
                                "Read at least $minChaptersRequired chapters this $periodNoun to unlock full story ($effectiveChapters / $minChaptersRequired completed)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // KMK -->
                    IconButton(onClick = { action = RecapAction.ShareId }) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(KMR.strings.action_share_recap),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    // KMK <--
                }

                // Unlock Progress Bar
                LinearProgressIndicator(
                    progress = { unlockProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                // Action Buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { action = RecapAction.Story },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Story Rewind",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RecapSecondaryButton(
                            label = "Receipt",
                            icon = Icons.Outlined.Receipt,
                            onClick = { action = RecapAction.Receipt },
                            modifier = Modifier.weight(1f),
                        )
                        RecapSecondaryButton(
                            label = "Edit Profile",
                            icon = Icons.Outlined.Edit,
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    RecapSecondaryButton(
                        label = stringResource(KMR.strings.action_manga_grid),
                        icon = Icons.Outlined.GridView,
                        onClick = { showGridDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (recapData == null) return@Column

        OtakuRankSummaryCard(
            rankProgress = recapData.rankProgress,
            onViewAllRanks = { showRankLadderDialog = true },
            readerStyle = recapData.readerStyle,
        )

        // Reading Activity Histogram (24-Hour Binge Distribution)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val hourlyBuckets = recapData.hourlyBuckets
                val peakHours = recapData.hourlyPeakHours
                val peakLabel = recapData.hourlyPeakRangeLabel
                val maxHourWeight = hourlyBuckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "24-Hour Reading Tempo",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = peakLabel?.let { "Peak: $it" } ?: "No reading activity yet",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 24 Hour Bar chart
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    hourlyBuckets.forEachIndexed { hr, value ->
                        val isPeak = hr in peakHours
                        val barHeight = if (value <= 0L) {
                            2.dp
                        } else {
                            (4f + 40f * (value.toFloat() / maxHourWeight.toFloat())).dp
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                .background(if (isPeak) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("00:00", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("06:00", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("12:00", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("18:00", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("23:00", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    // Set Up Profile Dialog
    if (showEditProfileDialog) {
        MochikuEditProfileDialog(passport) { showEditProfileDialog = false }
    }

    if (showGridDialog) {
        MangaGridDialog(
            initialCandidates = remember { recapData?.gridSeedCandidates.orEmpty() },
            loadGridLibrary = loadGridLibrary,
            username = username,
            onDismissRequest = { showGridDialog = false },
        )
    }

    val activeRank = recapData?.rankProgress
    if (showRankLadderDialog && activeRank != null) {
        OtakuRankLadderDialog(
            initialRangeMode = rangeMode,
            activeRankProgress = activeRank,
            onDismissRequest = { showRankLadderDialog = false },
        )
    }

    val selected = action ?: return
    val dismiss = { action = null }
    PassportDialog(page, passport::retry, dismiss) { opened ->
        when (selected) {
            RecapAction.Verify, RecapAction.Story -> MochikuStoryRecapDialog(
                recap = opened,
                onDismissRequest = dismiss,
                startWithCardVerify = selected == RecapAction.Verify,
            )
            RecapAction.Receipt -> ReceiptDialog(
                receipt = remember(opened) { opened.share(SharePrivacy.Visible).receipt },
                onDismiss = dismiss,
                onShare = { action = RecapAction.ShareReceipt },
            )
            RecapAction.ShareReceipt, RecapAction.ShareId -> RecapSharePreviewDialog(
                snapshot = opened,
                initialPage = if (selected == RecapAction.ShareReceipt) PAGE_RECEIPT else PAGE_READER_ID,
                onDismissRequest = dismiss,
            )
        }
    }
}

@Composable
private fun ReceiptDialog(receipt: PassportReceipt, onDismiss: () -> Unit, onShare: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        MochikuThermalReceiptPaper(
            receipt = receipt,
            modifier = Modifier.fillMaxWidth(0.92f),
        ) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.Black.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(MR.strings.action_close),
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(KMR.strings.action_share_recap),
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** Single-line outlined action button used below the primary Story Rewind CTA. */
@Composable
private fun RecapSecondaryButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
// KMK <--
