// KMK -->
package eu.kanade.presentation.reader

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.CapsuleStyle
import eu.kanade.presentation.components.FrostedCapsule
import eu.kanade.tachiyomi.ui.reader.BedtimeModal
import eu.kanade.tachiyomi.ui.reader.BedtimeModalKind
import eu.kanade.tachiyomi.ui.reader.EarlyReminderBanner
import eu.kanade.tachiyomi.ui.reader.ReadingReminderState
import eu.kanade.tachiyomi.ui.reader.ReminderEvent
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.format.DateTimeFormatter

@Composable
internal fun rememberLocalTimeFormatter(): DateTimeFormatter {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val use24Hour = DateFormat.is24HourFormat(context)
    return remember(locale, use24Hour) {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (use24Hour) "Hm" else "hm")
        DateTimeFormatter.ofPattern(pattern, locale)
    }
}

@Composable
internal fun OneLastChapterOverlay(
    state: ReadingReminderState,
    onEvent: (ReminderEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = context.animatorDurationScale == 0f
    var lastVibratedSequence by rememberSaveable { mutableLongStateOf(0L) }

    val modal = state.modal
    if (state.shouldVibrateOnAlert && modal != null && modal.alertSequence > lastVibratedSequence) {
        LaunchedEffect(modal.alertSequence) {
            lastVibratedSequence = modal.alertSequence
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = state.earlyCapsule != null && modal == null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            enter = if (reducedMotion) EnterTransition.None else fadeIn() + slideInVertically { it / 3 },
            exit = if (reducedMotion) ExitTransition.None else fadeOut() + slideOutVertically { it / 3 },
        ) {
            state.earlyCapsule?.let { banner ->
                EarlyReminderCapsule(
                    banner = banner,
                    onDismiss = { onEvent(ReminderEvent.DismissEarlyCapsule) },
                )
            }
        }

        if (modal != null) {
            BackHandler {
                onEvent(ReminderEvent.StopForTonight)
            }
            BedtimeBottomSheet(
                modal = modal,
                onEvent = onEvent,
            )
        }
    }
}

@Composable
private fun EarlyReminderCapsule(
    banner: EarlyReminderBanner,
    onDismiss: () -> Unit,
) {
    FrostedCapsule(
        hazeState = null,
        style = CapsuleStyle.ContinueReading,
        modifier = Modifier.widthIn(max = 360.dp),
        onClick = onDismiss,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.DarkMode,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = pluralStringResource(
                    KMR.plurals.reminder_bedtime_in,
                    banner.minutesUntilBedtime,
                    banner.minutesUntilBedtime,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(KMR.strings.reminder_dismiss),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun BedtimeBottomSheet(
    modal: BedtimeModal,
    onEvent: (ReminderEvent) -> Unit,
) {
    val formatter = rememberLocalTimeFormatter()
    val formattedTime = remember(modal.displayTime, formatter) {
        modal.displayTime.format(formatter)
    }
    val isMidnight = modal.displayTime.hour == 0 && modal.displayTime.minute == 0
    val stopLabel = when {
        modal.incognito -> stringResource(KMR.strings.reminder_action_stop_reading)
        modal.kind == BedtimeModalKind.ChapterComplete -> stringResource(KMR.strings.reminder_action_stop_tonight)
        else -> stringResource(KMR.strings.reminder_action_save_and_stop)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = when (modal.kind) {
                        BedtimeModalKind.Standard -> stringResource(KMR.strings.reminder_title_standard)
                        BedtimeModalKind.ExtendedTwice,
                        BedtimeModalKind.LateEntry,
                        -> if (isMidnight) {
                            stringResource(KMR.strings.reminder_title_midnight)
                        } else {
                            stringResource(KMR.strings.reminder_title_late_time, formattedTime)
                        }
                        BedtimeModalKind.ChapterComplete -> stringResource(
                            KMR.strings.reminder_title_chapter_complete,
                            modal.chapterLabel,
                        )
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )

                if (modal.kind == BedtimeModalKind.Standard || modal.kind == BedtimeModalKind.ExtendedTwice) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = when (modal.kind) {
                        BedtimeModalKind.Standard -> stringResource(KMR.strings.reminder_body_standard)
                        BedtimeModalKind.ExtendedTwice -> stringResource(KMR.strings.reminder_body_extended_twice)
                        BedtimeModalKind.LateEntry -> stringResource(KMR.strings.reminder_body_late_entry)
                        BedtimeModalKind.ChapterComplete -> stringResource(KMR.strings.reminder_body_chapter_complete)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                if (
                    (modal.kind == BedtimeModalKind.Standard || modal.kind == BedtimeModalKind.ExtendedTwice) &&
                    modal.chapterLabel.isNotBlank()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val progressText = if (modal.totalPages > 0 && modal.pageNumber > 0) {
                        stringResource(
                            KMR.strings.reminder_chapter_page_progress,
                            modal.chapterLabel,
                            modal.pageNumber,
                            modal.totalPages,
                        )
                    } else {
                        modal.chapterLabel
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = progressText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (modal.kind == BedtimeModalKind.LateEntry) {
                    Button(
                        onClick = { onEvent(ReminderEvent.Snooze) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            pluralStringResource(
                                KMR.plurals.reminder_read_for_minutes,
                                modal.snoozeMinutes,
                                modal.snoozeMinutes,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FilledTonalButton(
                        onClick = { onEvent(ReminderEvent.StopForTonight) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stopLabel)
                    }
                } else {
                    Button(
                        onClick = { onEvent(ReminderEvent.StopForTonight) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stopLabel)
                    }

                    if (modal.canFinishCurrentChapter) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = { onEvent(ReminderEvent.FinishCurrentChapter) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(KMR.strings.reminder_action_finish_chapter))
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = { onEvent(ReminderEvent.Snooze) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            pluralStringResource(
                                KMR.plurals.reminder_more_minutes,
                                modal.snoozeMinutes,
                                modal.snoozeMinutes,
                            ),
                        )
                    }
                }

                TextButton(
                    onClick = { onEvent(ReminderEvent.SkipTonight) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(KMR.strings.reminder_action_skip_tonight),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
// KMK <--
