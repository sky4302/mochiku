// KMK -->
package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingReminderSessionTest {

    private class TestPreferenceStore : PreferenceStore {
        private val values = mutableMapOf<String, Any?>()
        private val keyFlow = MutableSharedFlow<String?>(extraBufferCapacity = 64)

        override fun getString(key: String, defaultValue: String) = pref(key, defaultValue)
        override fun getLong(key: String, defaultValue: Long) = pref(key, defaultValue)
        override fun getInt(key: String, defaultValue: Int) = pref(key, defaultValue)
        override fun getFloat(key: String, defaultValue: Float) = pref(key, defaultValue)
        override fun getBoolean(key: String, defaultValue: Boolean) = pref(key, defaultValue)
        override fun getStringSet(key: String, defaultValue: Set<String>) = pref(key, defaultValue)
        override fun <T> getObjectFromString(
            key: String,
            defaultValue: T,
            serializer: (T) -> String,
            deserializer: (String) -> T,
        ): Preference<T> = object : Preference<T> {
            override fun key(): String = key
            override fun get(): T = (values[key] as? String)?.let {
                try {
                    deserializer(it)
                } catch (_: Exception) {
                    defaultValue
                }
            } ?: defaultValue
            override fun set(value: T) {
                values[key] = serializer(value)
                keyFlow.tryEmit(key)
            }
            override fun isSet(): Boolean = key in values
            override fun delete() {
                values.remove(key)
                keyFlow.tryEmit(key)
            }
            override fun defaultValue(): T = defaultValue
            override fun changes(): Flow<T> = keyFlow
                .filter { it == key || it == null }
                .onStart { emit("ignition") }
                .map { get() }
                .conflate()
            override fun stateIn(scope: CoroutineScope): StateFlow<T> =
                changes().stateIn(scope, SharingStarted.Eagerly, get())
        }

        override fun <T> getObjectFromInt(
            key: String,
            defaultValue: T,
            serializer: (T) -> Int,
            deserializer: (Int) -> T,
        ): Preference<T> = throw UnsupportedOperationException()

        override fun getAll(): Map<String, *> = values.toMap()

        @Suppress("UNCHECKED_CAST")
        private fun <T> pref(key: String, defaultValue: T): Preference<T> = object : Preference<T> {
            override fun key(): String = key
            override fun get(): T = (values[key] as? T) ?: defaultValue
            override fun set(value: T) {
                values[key] = value
                keyFlow.tryEmit(key)
            }
            override fun isSet(): Boolean = key in values
            override fun delete() {
                values.remove(key)
                keyFlow.tryEmit(key)
            }
            override fun defaultValue(): T = defaultValue
            override fun changes(): Flow<T> = keyFlow
                .filter { it == key || it == null }
                .onStart { emit("ignition") }
                .map { get() }
                .conflate()
            override fun stateIn(scope: CoroutineScope): StateFlow<T> =
                changes().stateIn(scope, SharingStarted.Eagerly, get())
        }
    }

    private class Harness(
        private val scope: TestScope,
        startAt: LocalDateTime = LocalDateTime.of(2026, 12, 23, 23, 15),
        val preferences: ReaderPreferences = ReaderPreferences(TestPreferenceStore()),
        enabled: Boolean = true,
        private val incognito: Boolean = false,
    ) {
        private val baseTime = startAt
        var clockOffsetMs: Long = 0L
        var elapsedOffsetMs: Long = 10_000L

        init {
            preferences.oneLastChapterEnabled().set(enabled)
        }

        fun localNow(): LocalDateTime = baseTime.plus(
            scope.testScheduler.currentTime + clockOffsetMs,
            ChronoUnit.MILLIS,
        )

        fun elapsedNow(): Long = scope.testScheduler.currentTime + elapsedOffsetMs

        fun createSession(
            isIncognito: Boolean = incognito,
        ): ReadingReminderSession = ReadingReminderSession(
            scope = scope.backgroundScope,
            preferences = preferences,
            incognito = isIncognito,
            localNow = ::localNow,
            elapsedNow = ::elapsedNow,
        )

        fun openChapter(
            session: ReadingReminderSession,
            chapterId: Long = 87L,
            chapterLabel: String = "Chapter 87",
            pageNumber: Int = 24,
            totalPages: Int = 48,
        ) {
            session.dispatch(ReminderEvent.ForegroundChanged(true))
            session.dispatch(ReminderEvent.ChapterReady(chapterId, chapterLabel, pageNumber, totalPages))
            scope.runCurrent()
        }
    }

    @Test
    fun `disabled reminder emits no early capsule or bedtime modal`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29), enabled = false)
        val session = harness.createSession()
        harness.openChapter(session)

        advanceTimeBy(15 * 60_000L)
        runCurrent()

        session.state.value.phase shouldBe ReminderPhase.Inactive
        session.state.value.earlyCapsule shouldBe null
        session.state.value.modal shouldBe null
        session.state.value.pausesMotion shouldBe false
    }

    @Test
    fun `reading before early reminder window stays silent until 10 minutes before bedtime`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 15))
        val session = harness.createSession()
        harness.openChapter(session)

        session.state.value.phase shouldBe ReminderPhase.Monitoring
        session.state.value.earlyCapsule shouldBe null
        session.state.value.modal shouldBe null

        // Advance 5 minutes to 23:20 -> early reminder appears once, without pausing motion
        advanceTimeBy(5 * 60_000L)
        runCurrent()

        session.state.value.phase shouldBe ReminderPhase.EarlyCapsule
        session.state.value.earlyCapsule?.minutesUntilBedtime shouldBe 10
        session.state.value.pausesMotion shouldBe false

        // Early capsule auto-dismisses after 5 seconds and does not reappear on rotation/resume
        advanceTimeBy(5_000L)
        runCurrent()

        session.state.value.earlyCapsule shouldBe null
        session.state.value.phase shouldBe ReminderPhase.Monitoring

        session.dispatch(ReminderEvent.ForegroundChanged(false))
        session.dispatch(ReminderEvent.ForegroundChanged(true))
        runCurrent()
        session.state.value.earlyCapsule shouldBe null
    }

    @Test
    fun `bedtime reached shows standard sheet and pauses motion`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 25))
        val session = harness.createSession()
        harness.openChapter(session)

        advanceTimeBy(5 * 60_000L)
        runCurrent()

        val modal = session.state.value.modal!!
        modal.kind shouldBe BedtimeModalKind.Standard
        modal.displayTime shouldBe LocalTime.of(23, 30)
        modal.chapterLabel shouldBe "Chapter 87"
        modal.pageNumber shouldBe 24
        modal.totalPages shouldBe 48
        modal.canFinishCurrentChapter shouldBe true
        session.state.value.pausesMotion shouldBe true
    }

    @Test
    fun `starting after midnight triggers late entry prompt once chapter is ready`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 24, 1, 30))
        val session = harness.createSession()

        session.dispatch(ReminderEvent.ForegroundChanged(true))
        runCurrent()
        session.state.value.modal shouldBe null

        session.dispatch(ReminderEvent.ChapterReady(12L, "Chapter 12", 1, 32))
        runCurrent()

        val modal = session.state.value.modal!!
        modal.kind shouldBe BedtimeModalKind.LateEntry
        modal.displayTime shouldBe LocalTime.of(1, 30)
        modal.canFinishCurrentChapter shouldBe false
        session.state.value.pausesMotion shouldBe true
    }

    @Test
    fun `snoozing across midnight expires after 15 minutes and switches copy after two snoozes`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 30))
        val session = harness.createSession()
        harness.openChapter(session)

        // First prompt at 23:30 (late-entry or standard): start at 23:29 and hit 23:30 so Standard fires
        val harness2 = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val s2 = harness2.createSession()
        harness2.openChapter(s2)
        advanceTimeBy(60_000L)
        runCurrent()

        s2.state.value.modal?.kind shouldBe BedtimeModalKind.Standard

        // Snooze 1 at 23:30 -> expires at 23:45
        s2.dispatch(ReminderEvent.Snooze)
        runCurrent()
        s2.state.value.modal shouldBe null
        s2.state.value.pausesMotion shouldBe false

        advanceTimeBy(14 * 60_000L)
        runCurrent()
        s2.state.value.modal shouldBe null

        advanceTimeBy(60_000L)
        runCurrent()
        s2.state.value.modal?.kind shouldBe BedtimeModalKind.Standard
        s2.state.value.modal?.snoozeCount shouldBe 1

        // Snooze 2 at 23:45 -> expires at 00:00 (midnight) with ExtendedTwice
        s2.dispatch(ReminderEvent.Snooze)
        runCurrent()
        advanceTimeBy(15 * 60_000L)
        runCurrent()

        val midnightModal = s2.state.value.modal!!
        midnightModal.kind shouldBe BedtimeModalKind.ExtendedTwice
        midnightModal.displayTime shouldBe LocalTime.MIDNIGHT
        midnightModal.snoozeCount shouldBe 2
        session.state.value.modal?.kind shouldBe BedtimeModalKind.LateEntry
    }

    @Test
    fun `switching manga preserves active snooze across sessions`() = runTest {
        val prefs = ReaderPreferences(TestPreferenceStore())
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29), preferences = prefs)
        val firstMangaSession = harness.createSession()
        harness.openChapter(firstMangaSession, chapterId = 10L)
        advanceTimeBy(60_000L)
        runCurrent()
        firstMangaSession.dispatch(ReminderEvent.Snooze)
        runCurrent()

        // 5 minutes later, user switches to another manga (new session sharing ReaderPreferences)
        advanceTimeBy(5 * 60_000L)
        runCurrent()
        val secondMangaSession = harness.createSession()
        harness.openChapter(secondMangaSession, chapterId = 200L, chapterLabel = "Chapter 1")
        secondMangaSession.state.value.modal shouldBe null

        // Remaining 10 minutes expire at 23:45
        advanceTimeBy(9 * 60_000L)
        runCurrent()
        secondMangaSession.state.value.modal shouldBe null

        advanceTimeBy(60_000L)
        runCurrent()
        secondMangaSession.state.value.modal?.kind shouldBe BedtimeModalKind.Standard
    }

    @Test
    fun `finish current chapter triggers on completion transition and blocks second grace after manga switch`() = runTest {
        val prefs = ReaderPreferences(TestPreferenceStore())
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29), preferences = prefs)
        val session = harness.createSession()
        harness.openChapter(session, chapterId = 87L, chapterLabel = "Chapter 87", pageNumber = 24, totalPages = 48)
        advanceTimeBy(60_000L)
        runCurrent()

        session.dispatch(ReminderEvent.FinishCurrentChapter)
        runCurrent()
        session.state.value.phase shouldBe ReminderPhase.FinishingChapter
        session.state.value.modal shouldBe null

        // Double-page / last spread update does not fire prematurely before transition
        session.dispatch(ReminderEvent.PageChanged(47, 48))
        runCurrent()
        session.state.value.modal shouldBe null

        // Transition reached at end of Chapter 87 -> final reminder
        advanceTimeBy(8 * 60_000L)
        session.dispatch(ReminderEvent.ChapterTransitionReached(87L, "Chapter 87"))
        runCurrent()

        val completeModal = session.state.value.modal!!
        completeModal.kind shouldBe BedtimeModalKind.ChapterComplete
        completeModal.chapterLabel shouldBe "Chapter 87"
        completeModal.canFinishCurrentChapter shouldBe false

        // Opening another manga tonight cannot reset the grace period
        val secondSession = harness.createSession()
        harness.openChapter(secondSession, chapterId = 99L, chapterLabel = "Chapter 99")
        val nextModal = secondSession.state.value.modal!!
        nextModal.canFinishCurrentChapter shouldBe false
    }

    @Test
    fun `webtoon chapter change during grace triggers chapter complete prompt`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val session = harness.createSession()
        harness.openChapter(session, chapterId = 87L, chapterLabel = "Chapter 87")
        advanceTimeBy(60_000L)
        runCurrent()

        session.dispatch(ReminderEvent.FinishCurrentChapter)
        runCurrent()

        // Webtoon scrolls straight into Chapter 88 when transitions are disabled
        session.dispatch(ReminderEvent.ActiveChapterChanged(88L, "Chapter 88", 1, 50))
        runCurrent()

        val modal = session.state.value.modal!!
        modal.kind shouldBe BedtimeModalKind.ChapterComplete
        modal.chapterLabel shouldBe "Chapter 87"
        modal.canFinishCurrentChapter shouldBe false
    }

    @Test
    fun `extremely long chapter hits 15 minute grace cap without resetting`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val session = harness.createSession()
        harness.openChapter(session, chapterId = 87L, chapterLabel = "Chapter 87")
        advanceTimeBy(60_000L)
        runCurrent()

        session.dispatch(ReminderEvent.FinishCurrentChapter)
        runCurrent()
        advanceTimeBy(14 * 60_000L)
        runCurrent()
        session.state.value.modal shouldBe null

        advanceTimeBy(60_000L)
        runCurrent()
        val modal = session.state.value.modal!!
        modal.kind shouldBe BedtimeModalKind.Standard
        modal.canFinishCurrentChapter shouldBe false
    }

    @Test
    fun `skip tonight suppresses until 6 AM morning reset`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val session = harness.createSession()
        harness.openChapter(session)
        advanceTimeBy(60_000L)
        runCurrent()

        session.dispatch(ReminderEvent.SkipTonight)
        runCurrent()
        session.state.value.modal shouldBe null
        session.state.value.phase shouldBe ReminderPhase.Monitoring

        // At 02:00 AM (same night), reopening stays silent
        harness.clockOffsetMs = 2 * 60 * 60_000L + 30 * 60_000L
        val overnightSession = harness.createSession()
        harness.openChapter(overnightSession)
        overnightSession.state.value.modal shouldBe null

        // At 06:00 AM (morning reset), night resets; next bedtime at 23:30 triggers again
        harness.clockOffsetMs = 6 * 60 * 60_000L + 30 * 60_000L
        val morningSession = harness.createSession()
        harness.openChapter(morningSession)
        morningSession.state.value.modal shouldBe null

        morningSession.dispatch(ReminderEvent.ForegroundChanged(false))
        harness.clockOffsetMs = 24 * 60 * 60_000L
        morningSession.dispatch(ReminderEvent.ForegroundChanged(true))
        runCurrent()
        morningSession.state.value.modal?.kind shouldBe BedtimeModalKind.Standard
    }

    @Test
    fun `backgrounding suspends monitoring and foregrounding fires overdue reminder`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val session = harness.createSession()
        harness.openChapter(session)
        advanceTimeBy(60_000L)
        runCurrent()

        session.dispatch(ReminderEvent.Snooze)
        runCurrent()
        session.dispatch(ReminderEvent.ForegroundChanged(false))
        runCurrent()

        // 20 minutes pass in background
        advanceTimeBy(20 * 60_000L)
        runCurrent()
        session.state.value.modal shouldBe null

        // Returning to foreground immediately shows the overdue reminder
        session.dispatch(ReminderEvent.ForegroundChanged(true))
        runCurrent()
        session.state.value.modal?.kind shouldBe BedtimeModalKind.Standard
    }

    @Test
    fun `rotation preserves visible modal without duplicate alert sequence`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val session = harness.createSession()
        harness.openChapter(session)
        advanceTimeBy(60_000L)
        runCurrent()

        val initialSeq = session.state.value.modal!!.alertSequence
        session.dispatch(ReminderEvent.ForegroundChanged(false))
        session.dispatch(ReminderEvent.ForegroundChanged(true))
        runCurrent()

        session.state.value.modal?.alertSequence shouldBe initialSeq
    }

    @Test
    fun `blocking dialog defers modal until dialog closes`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29))
        val session = harness.createSession()
        harness.openChapter(session)
        session.dispatch(ReminderEvent.BlockingDialogChanged(true))
        advanceTimeBy(60_000L)
        runCurrent()

        session.state.value.modal shouldBe null
        session.state.value.pausesMotion shouldBe false

        session.dispatch(ReminderEvent.BlockingDialogChanged(false))
        runCurrent()

        session.state.value.modal?.kind shouldBe BedtimeModalKind.Standard
        session.state.value.pausesMotion shouldBe true
    }

    @Test
    fun `incognito keeps decisions in memory and leaves preferences untouched`() = runTest {
        val prefs = ReaderPreferences(TestPreferenceStore())
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29), preferences = prefs, incognito = true)
        val session = harness.createSession()
        harness.openChapter(session)
        advanceTimeBy(60_000L)
        runCurrent()

        session.state.value.modal?.incognito shouldBe true
        session.dispatch(ReminderEvent.SkipTonight)
        runCurrent()

        prefs.oneLastChapterNightState().get() shouldBe ""
    }

    @Test
    fun `stop for tonight emits exit effect and disables pause auto scroll option is respected`() = runTest {
        val prefs = ReaderPreferences(TestPreferenceStore())
        prefs.oneLastChapterPauseAutoScroll().set(false)
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 29), preferences = prefs)
        val session = harness.createSession()
        val effects = mutableListOf<ReminderEffect>()
        val job = backgroundScope.launch { session.effects.collect { effects.add(it) } }
        harness.openChapter(session)
        advanceTimeBy(60_000L)
        runCurrent()

        session.state.value.modal?.kind shouldBe BedtimeModalKind.Standard
        session.state.value.pausesMotion shouldBe false

        session.dispatch(ReminderEvent.StopForTonight)
        runCurrent()

        session.state.value.modal shouldBe null
        effects.single().shouldBeInstanceOf<ReminderEffect.ExitReader>()
        job.cancel()
    }

    @Test
    fun `early capsule completes its 5 second timeout across rotation`() = runTest {
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 20))
        val session = harness.createSession()
        harness.openChapter(session)

        session.state.value.earlyCapsule?.minutesUntilBedtime shouldBe 10

        advanceTimeBy(2_000L)
        session.dispatch(ReminderEvent.ForegroundChanged(false))
        session.dispatch(ReminderEvent.ForegroundChanged(true))
        runCurrent()
        session.state.value.earlyCapsule?.minutesUntilBedtime shouldBe 10

        advanceTimeBy(3_000L)
        runCurrent()
        session.state.value.earlyCapsule shouldBe null
    }

    @Test
    fun `identical bedtime and morning reset stays safely inactive and corrupt night state falls back`() = runTest {
        val prefs = ReaderPreferences(TestPreferenceStore())
        prefs.oneLastChapterBedtime().set(LocalTime.of(23, 30))
        prefs.oneLastChapterMorningReset().set(LocalTime.of(23, 30))
        prefs.oneLastChapterNightState().set("corrupt|data")
        val harness = Harness(this, startAt = LocalDateTime.of(2026, 12, 23, 23, 30), preferences = prefs)
        val session = harness.createSession()
        harness.openChapter(session)

        session.state.value.phase shouldBe ReminderPhase.Inactive
        session.state.value.modal shouldBe null

        prefs.oneLastChapterMorningReset().set(LocalTime.of(6, 0))
        runCurrent()
        session.state.value.modal?.kind shouldBe BedtimeModalKind.LateEntry
    }
}
// KMK <--
