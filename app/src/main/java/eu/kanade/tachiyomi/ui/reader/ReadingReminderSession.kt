// KMK -->
package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.min

internal enum class ReminderPhase {
    Inactive,
    Monitoring,
    EarlyCapsule,
    BedtimeModal,
    FinishingChapter,
}

internal enum class BedtimeModalKind {
    Standard,
    ExtendedTwice,
    LateEntry,
    ChapterComplete,
}

internal data class EarlyReminderBanner(
    val minutesUntilBedtime: Int,
    val nightId: LocalDate,
)

internal data class BedtimeModal(
    val kind: BedtimeModalKind,
    val displayTime: LocalTime,
    val chapterLabel: String,
    val pageNumber: Int,
    val totalPages: Int,
    val snoozeCount: Int,
    val snoozeMinutes: Int,
    val canFinishCurrentChapter: Boolean,
    val incognito: Boolean,
    val alertSequence: Long,
)

internal data class ReadingReminderState(
    val phase: ReminderPhase = ReminderPhase.Inactive,
    val earlyCapsule: EarlyReminderBanner? = null,
    val modal: BedtimeModal? = null,
    val pausesMotion: Boolean = false,
    val shouldVibrateOnAlert: Boolean = false,
)

internal sealed interface ReminderEvent {
    data class ChapterReady(
        val chapterId: Long,
        val chapterLabel: String,
        val pageNumber: Int,
        val totalPages: Int,
    ) : ReminderEvent

    data class PageChanged(
        val pageNumber: Int,
        val totalPages: Int,
    ) : ReminderEvent

    data class ChapterTransitionReached(
        val completedChapterId: Long,
        val chapterLabel: String,
    ) : ReminderEvent

    data class ActiveChapterChanged(
        val chapterId: Long,
        val chapterLabel: String,
        val pageNumber: Int,
        val totalPages: Int,
    ) : ReminderEvent

    data class ForegroundChanged(val isForeground: Boolean) : ReminderEvent
    data class BlockingDialogChanged(val hasBlockingDialog: Boolean) : ReminderEvent
    data object DismissEarlyCapsule : ReminderEvent
    data object StopForTonight : ReminderEvent
    data object FinishCurrentChapter : ReminderEvent
    data object Snooze : ReminderEvent
    data object SkipTonight : ReminderEvent
}

internal sealed interface ReminderEffect {
    data object ExitReader : ReminderEffect
}

/**
 * Coordinates bedtime monitoring, chapter grace, snoozing, and per-night dismissal for one reader session.
 * Persists non-identifying per-night flags via [ReaderPreferences], staying memory-only in incognito mode.
 */
internal class ReadingReminderSession(
    private val scope: CoroutineScope,
    private val preferences: ReaderPreferences,
    private val incognito: Boolean,
    private val localNow: () -> LocalDateTime = LocalDateTime::now,
    private val elapsedNow: () -> Long = android.os.SystemClock::elapsedRealtime,
) {
    private val _state = MutableStateFlow(ReadingReminderState())
    val state: StateFlow<ReadingReminderState> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<ReminderEffect>(extraBufferCapacity = 4)
    val effects: SharedFlow<ReminderEffect> = _effects.asSharedFlow()

    private var config: BedtimeConfig = readConfig()
    private var memoryRecord: NightReminderRecord? = if (incognito) {
        null
    } else {
        NightReminderRecord.decodeOrNull(preferences.oneLastChapterNightState().get())
    }

    private var isForeground: Boolean = false
    private var hasReadyChapter: Boolean = false
    private var hasEvaluatedInitialWindow: Boolean = false
    private var hasBlockingDialog: Boolean = false
    private var currentChapterId: Long = -1L
    private var currentChapterLabel: String = ""
    private var currentPageNumber: Int = 0
    private var currentTotalPages: Int = 0

    private var wasMonitoringBeforeBedtime: Boolean = false
    private var openedInsideNightWindow: Boolean = false
    private var alertSequence: Long = 0L

    private var graceActive: Boolean = false
    private var graceChapterId: Long = -1L
    private var graceChapterLabel: String = ""
    private var graceStartedElapsedMs: Long = 0L
    private var graceUntilElapsedMs: Long = 0L

    private var activeModal: BedtimeModal? = null
    private var pendingModal: PendingModal? = null
    private var activeEarlyCapsule: EarlyReminderBanner? = null
    private var earlyCapsuleStartedElapsedMs: Long = 0L
    private var earlyCapsuleUntilElapsedMs: Long = 0L

    private var scheduleJob: Job? = null
    private var capsuleJob: Job? = null

    private data class PendingModal(
        val nightId: LocalDate,
        val fromGraceCompletion: Boolean,
        val completedChapterLabel: String?,
    )

    init {
        merge(
            preferences.oneLastChapterEnabled().changes(),
            preferences.oneLastChapterBedtime().changes(),
            preferences.oneLastChapterMorningReset().changes(),
            preferences.oneLastChapterEarlyMinutes().changes(),
            preferences.oneLastChapterSnoozeMinutes().changes(),
            preferences.oneLastChapterFinishCurrent().changes(),
            preferences.oneLastChapterMaxGraceMinutes().changes(),
            preferences.oneLastChapterPauseAutoScroll().changes(),
            preferences.oneLastChapterVibration().changes(),
        )
            .drop(0)
            .onEach {
                config = readConfig()
                reconcile()
            }
            .launchIn(scope)
    }

    fun dispatch(event: ReminderEvent) {
        when (event) {
            is ReminderEvent.ChapterReady -> {
                hasReadyChapter = true
                currentChapterId = event.chapterId
                currentChapterLabel = event.chapterLabel
                currentPageNumber = event.pageNumber
                currentTotalPages = event.totalPages
                reconcile()
            }

            is ReminderEvent.PageChanged -> {
                currentPageNumber = event.pageNumber
                currentTotalPages = event.totalPages
                activeModal?.let { modal ->
                    activeModal = modal.copy(pageNumber = event.pageNumber, totalPages = event.totalPages)
                    publishState()
                }
            }

            is ReminderEvent.ChapterTransitionReached -> {
                if (graceActive && event.completedChapterId == graceChapterId) {
                    completeGrace(event.chapterLabel)
                }
            }

            is ReminderEvent.ActiveChapterChanged -> {
                currentChapterId = event.chapterId
                currentChapterLabel = event.chapterLabel
                currentPageNumber = event.pageNumber
                currentTotalPages = event.totalPages
                if (graceActive && event.chapterId != graceChapterId) {
                    completeGrace(graceChapterLabel)
                } else {
                    activeModal?.let { modal ->
                        activeModal = modal.copy(
                            chapterLabel = event.chapterLabel,
                            pageNumber = event.pageNumber,
                            totalPages = event.totalPages,
                        )
                        publishState()
                    }
                }
            }

            is ReminderEvent.ForegroundChanged -> {
                if (isForeground == event.isForeground) return
                isForeground = event.isForeground
                if (!isForeground) {
                    cancelTimers()
                } else {
                    reconcile()
                }
            }

            is ReminderEvent.BlockingDialogChanged -> {
                if (hasBlockingDialog == event.hasBlockingDialog) return
                hasBlockingDialog = event.hasBlockingDialog
                if (!hasBlockingDialog) {
                    val pending = pendingModal
                    if (pending != null && activeModal == null) {
                        pendingModal = null
                        presentModal(
                            nightId = pending.nightId,
                            fromGraceCompletion = pending.fromGraceCompletion,
                            completedChapterLabel = pending.completedChapterLabel,
                        )
                        return
                    }
                }
                publishState()
            }

            ReminderEvent.DismissEarlyCapsule -> {
                capsuleJob?.cancel()
                capsuleJob = null
                activeEarlyCapsule = null
                publishState()
            }

            ReminderEvent.StopForTonight -> {
                activeModal = null
                pendingModal = null
                graceActive = false
                cancelTimers()
                publishState()
                _effects.tryEmit(ReminderEffect.ExitReader)
            }

            ReminderEvent.FinishCurrentChapter -> {
                val modal = activeModal ?: return
                if (!modal.canFinishCurrentChapter) return
                val context = currentNightWindow() ?: return
                val record = ensureRecordForNight(context.nightId)
                val nowElapsed = elapsedNow()
                saveRecord(record.copy(graceUsed = true, snoozeStartedElapsedMs = null, snoozeUntilElapsedMs = null))
                activeModal = null
                pendingModal = null
                graceActive = true
                graceChapterId = currentChapterId
                graceChapterLabel = currentChapterLabel
                graceStartedElapsedMs = nowElapsed
                graceUntilElapsedMs = nowElapsed + config.maxGraceMinutes.coerceAtLeast(1) * MILLIS_PER_MINUTE
                publishState()
                scheduleNextCheck()
            }

            ReminderEvent.Snooze -> {
                if (activeModal == null) return
                val context = currentNightWindow() ?: return
                val record = ensureRecordForNight(context.nightId)
                val nowElapsed = elapsedNow()
                val snoozeMs = config.snoozeMinutes.coerceAtLeast(1) * MILLIS_PER_MINUTE
                saveRecord(
                    record.copy(
                        snoozeCount = record.snoozeCount + 1,
                        snoozeStartedElapsedMs = nowElapsed,
                        snoozeUntilElapsedMs = nowElapsed + snoozeMs,
                    ),
                )
                activeModal = null
                pendingModal = null
                graceActive = false
                publishState()
                scheduleNextCheck()
            }

            ReminderEvent.SkipTonight -> {
                val context = currentNightWindow()
                if (context != null) {
                    val record = ensureRecordForNight(context.nightId)
                    saveRecord(
                        record.copy(
                            skipped = true,
                            snoozeStartedElapsedMs = null,
                            snoozeUntilElapsedMs = null,
                        ),
                    )
                }
                activeModal = null
                pendingModal = null
                activeEarlyCapsule = null
                graceActive = false
                cancelTimers()
                publishState()
                scheduleNextCheck()
            }
        }
    }

    private fun completeGrace(completedLabel: String) {
        graceActive = false
        val context = currentNightWindow()
        if (context == null) {
            reconcile()
            return
        }
        val record = ensureRecordForNight(context.nightId)
        if (record.skipped) {
            publishState()
            return
        }
        showOrQueueModal(
            nightId = context.nightId,
            fromGraceCompletion = true,
            completedChapterLabel = completedLabel,
        )
    }

    private fun reconcile() {
        if (!config.enabled || !config.isValidSchedule) {
            clearTransientState()
            cancelTimers()
            publishState()
            return
        }
        if (!hasReadyChapter) {
            publishState()
            return
        }

        val now = localNow()
        val context = BedtimePolicy.resolveNightContext(
            now = now,
            bedtime = config.bedtime,
            morningReset = config.morningReset,
            earlyMinutes = config.earlyReminderMinutes,
        ) ?: run {
            clearTransientState()
            cancelTimers()
            publishState()
            return
        }

        if (!hasEvaluatedInitialWindow) {
            hasEvaluatedInitialWindow = true
            if (context is NightContext.InNightWindow) {
                openedInsideNightWindow = true
            } else {
                wasMonitoringBeforeBedtime = true
            }
        }

        when (context) {
            is NightContext.Idle -> {
                wasMonitoringBeforeBedtime = true
                openedInsideNightWindow = false
                if (memoryRecord != null) {
                    clearRecord()
                }
                clearTransientState()
                publishState()
                scheduleNextCheck()
            }

            is NightContext.InEarlyWindow -> {
                wasMonitoringBeforeBedtime = true
                openedInsideNightWindow = false
                val record = ensureRecordForNight(context.nightId)
                if (activeModal != null) {
                    activeModal = null
                    pendingModal = null
                }
                if (!record.earlyShown && !record.skipped && !record.isSnoozeActive(elapsedNow())) {
                    saveRecord(record.copy(earlyShown = true))
                    val nowElapsed = elapsedNow()
                    earlyCapsuleStartedElapsedMs = nowElapsed
                    earlyCapsuleUntilElapsedMs = nowElapsed + EARLY_CAPSULE_DURATION_MS
                    activeEarlyCapsule = EarlyReminderBanner(
                        minutesUntilBedtime = context.minutesUntilBedtime,
                        nightId = context.nightId,
                    )
                    scheduleEarlyCapsuleTimeout(EARLY_CAPSULE_DURATION_MS)
                } else if (activeEarlyCapsule != null) {
                    val nowElapsed = elapsedNow()
                    if (nowElapsed >= earlyCapsuleUntilElapsedMs || nowElapsed < earlyCapsuleStartedElapsedMs) {
                        activeEarlyCapsule = null
                    } else {
                        scheduleEarlyCapsuleTimeout(earlyCapsuleUntilElapsedMs - nowElapsed)
                    }
                }
                publishState()
                scheduleNextCheck()
            }

            is NightContext.InNightWindow -> {
                activeEarlyCapsule = null
                capsuleJob?.cancel()
                capsuleJob = null

                var record = ensureRecordForNight(context.nightId)
                val nowElapsed = elapsedNow()
                if (record.hasSnoozeExpired(nowElapsed)) {
                    record = record.copy(snoozeStartedElapsedMs = null, snoozeUntilElapsedMs = null)
                    saveRecord(record)
                }

                if (record.skipped) {
                    activeModal = null
                    pendingModal = null
                    graceActive = false
                    publishState()
                    scheduleNextCheck()
                    return
                }

                if (graceActive) {
                    val graceExpired = nowElapsed >= graceUntilElapsedMs || nowElapsed < graceStartedElapsedMs
                    if (graceExpired) {
                        graceActive = false
                        showOrQueueModal(
                            nightId = context.nightId,
                            fromGraceCompletion = false,
                            completedChapterLabel = null,
                        )
                    } else {
                        publishState()
                        scheduleNextCheck()
                    }
                    return
                }

                if (record.isSnoozeActive(nowElapsed)) {
                    activeModal = null
                    pendingModal = null
                    publishState()
                    scheduleNextCheck()
                    return
                }

                if (activeModal == null && pendingModal == null) {
                    showOrQueueModal(
                        nightId = context.nightId,
                        fromGraceCompletion = false,
                        completedChapterLabel = null,
                    )
                } else {
                    publishState()
                    scheduleNextCheck()
                }
            }
        }
    }

    private fun showOrQueueModal(
        nightId: LocalDate,
        fromGraceCompletion: Boolean,
        completedChapterLabel: String?,
    ) {
        if (hasBlockingDialog) {
            pendingModal = PendingModal(nightId, fromGraceCompletion, completedChapterLabel)
            publishState()
            return
        }
        presentModal(nightId, fromGraceCompletion, completedChapterLabel)
    }

    private fun presentModal(
        nightId: LocalDate,
        fromGraceCompletion: Boolean,
        completedChapterLabel: String?,
    ) {
        val record = ensureRecordForNight(nightId)
        val kind = BedtimePolicy.resolveModalKind(
            openedInsideNightWindow = openedInsideNightWindow,
            wasMonitoringBeforeBedtime = wasMonitoringBeforeBedtime,
            record = record,
            fromGraceCompletion = fromGraceCompletion,
        )
        val canFinish = config.finishCurrentChapterEnabled &&
            !record.graceUsed &&
            kind != BedtimeModalKind.LateEntry &&
            kind != BedtimeModalKind.ChapterComplete

        alertSequence += 1L
        activeModal = BedtimeModal(
            kind = kind,
            displayTime = localNow().toLocalTime(),
            chapterLabel = completedChapterLabel ?: currentChapterLabel,
            pageNumber = currentPageNumber,
            totalPages = currentTotalPages,
            snoozeCount = record.snoozeCount,
            snoozeMinutes = config.snoozeMinutes.coerceAtLeast(1),
            canFinishCurrentChapter = canFinish,
            incognito = incognito,
            alertSequence = alertSequence,
        )
        publishState()
        scheduleNextCheck()
    }

    private fun scheduleEarlyCapsuleTimeout(remainingMs: Long) {
        capsuleJob?.cancel()
        if (!isForeground) return
        capsuleJob = scope.launch {
            delay(remainingMs.coerceAtLeast(1L))
            activeEarlyCapsule = null
            publishState()
        }
    }

    private fun scheduleNextCheck() {
        scheduleJob?.cancel()
        if (!isForeground || !config.enabled || !config.isValidSchedule || !hasReadyChapter) return

        val now = localNow()
        val context = BedtimePolicy.resolveNightContext(
            now = now,
            bedtime = config.bedtime,
            morningReset = config.morningReset,
            earlyMinutes = config.earlyReminderMinutes,
        ) ?: return

        val nowElapsed = elapsedNow()
        val record = memoryRecord?.takeIf { context is NightContext.InNightWindow && it.nightId == context.nightId }

        val elapsedDelayMs: Long? = when {
            graceActive -> (graceUntilElapsedMs - nowElapsed).coerceAtLeast(1L)
            record != null && record.isSnoozeActive(nowElapsed) ->
                ((record.snoozeUntilElapsedMs ?: nowElapsed) - nowElapsed).coerceAtLeast(1L)
            else -> null
        }

        val wallTarget = when (context) {
            is NightContext.Idle -> context.nextWakeAt
            is NightContext.InEarlyWindow -> context.bedtimeAt
            is NightContext.InNightWindow -> context.resetAt
        }
        val wallDelayMs = Duration.between(now, wallTarget).toMillis().coerceAtLeast(1L)

        val waitMs = if (elapsedDelayMs != null) {
            min(elapsedDelayMs, min(wallDelayMs, MAX_WALL_WAIT_SLICE_MS))
        } else {
            min(wallDelayMs, MAX_WALL_WAIT_SLICE_MS)
        }

        scheduleJob = scope.launch {
            delay(waitMs)
            reconcile()
        }
    }

    private fun currentNightWindow(): NightContext.InNightWindow? {
        return BedtimePolicy.resolveNightContext(
            now = localNow(),
            bedtime = config.bedtime,
            morningReset = config.morningReset,
            earlyMinutes = config.earlyReminderMinutes,
        ) as? NightContext.InNightWindow
    }

    private fun ensureRecordForNight(nightId: LocalDate): NightReminderRecord {
        val current = memoryRecord
        if (current != null && current.nightId == nightId) {
            return current
        }
        val fresh = NightReminderRecord(nightId = nightId)
        saveRecord(fresh)
        return fresh
    }

    private fun saveRecord(record: NightReminderRecord) {
        memoryRecord = record
        if (!incognito) {
            preferences.oneLastChapterNightState().set(record.encode())
        }
    }

    private fun clearRecord() {
        memoryRecord = null
        if (!incognito) {
            preferences.oneLastChapterNightState().set("")
        }
    }

    private fun clearTransientState() {
        activeEarlyCapsule = null
        activeModal = null
        pendingModal = null
        graceActive = false
    }

    private fun cancelTimers() {
        scheduleJob?.cancel()
        scheduleJob = null
        capsuleJob?.cancel()
        capsuleJob = null
    }

    private fun publishState() {
        val visibleModal = activeModal?.takeUnless { hasBlockingDialog }
        val phase = when {
            !config.enabled || !config.isValidSchedule -> ReminderPhase.Inactive
            visibleModal != null -> ReminderPhase.BedtimeModal
            graceActive -> ReminderPhase.FinishingChapter
            activeEarlyCapsule != null -> ReminderPhase.EarlyCapsule
            else -> ReminderPhase.Monitoring
        }
        _state.value = ReadingReminderState(
            phase = phase,
            earlyCapsule = activeEarlyCapsule,
            modal = visibleModal,
            pausesMotion = visibleModal != null && config.pauseAutoScroll,
            shouldVibrateOnAlert = config.vibration,
        )
    }

    private fun readConfig(): BedtimeConfig = BedtimeConfig(
        enabled = preferences.oneLastChapterEnabled().get(),
        bedtime = preferences.oneLastChapterBedtime().get(),
        morningReset = preferences.oneLastChapterMorningReset().get(),
        earlyReminderMinutes = preferences.oneLastChapterEarlyMinutes().get(),
        snoozeMinutes = preferences.oneLastChapterSnoozeMinutes().get(),
        finishCurrentChapterEnabled = preferences.oneLastChapterFinishCurrent().get(),
        maxGraceMinutes = preferences.oneLastChapterMaxGraceMinutes().get(),
        pauseAutoScroll = preferences.oneLastChapterPauseAutoScroll().get(),
        vibration = preferences.oneLastChapterVibration().get(),
    )

    companion object {
        private const val MILLIS_PER_MINUTE = 60_000L
        private const val EARLY_CAPSULE_DURATION_MS = 5_000L
        private const val MAX_WALL_WAIT_SLICE_MS = 60_000L
    }
}
// KMK <--
