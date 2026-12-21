package tachiyomi.domain.history.interactor

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.ContinueReadingSession.ProgressEvent
import tachiyomi.domain.history.model.History
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.history.model.MonthlyHistoryEntry
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetCustomMangaInfo
import tachiyomi.domain.manga.model.CustomMangaInfo
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.repository.CustomMangaRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class ContinueReadingSessionTest {

    companion object {
        @JvmStatic
        @BeforeAll
        fun registerDomainTestFactories() {
            if (runCatching { Injekt.get<GetCustomMangaInfo>() }.isFailure) {
                Injekt.addSingletonFactory {
                    GetCustomMangaInfo(
                        object : CustomMangaRepository {
                            override fun get(mangaId: Long): CustomMangaInfo? = null
                            override fun set(mangaInfo: CustomMangaInfo) = Unit
                        },
                    )
                }
            }
        }
    }

    private lateinit var historyRepository: FakeHistoryRepository
    private lateinit var getNextChapters: GetNextChapters
    private lateinit var getChapter: GetChapter
    private lateinit var preferenceStore: FakePreferenceStore
    private lateinit var testDispatcher: TestDispatcher
    private lateinit var session: ContinueReadingSession
    private lateinit var removeHistory: RemoveHistory

    @BeforeEach
    fun beforeEach() {
        historyRepository = FakeHistoryRepository()
        getNextChapters = mockk()
        getChapter = mockk()
        preferenceStore = FakePreferenceStore()
        testDispatcher = UnconfinedTestDispatcher()
        session = ContinueReadingSession(
            historyRepository = historyRepository,
            getNextChapters = getNextChapters,
            getChapter = getChapter,
            preferenceStore = preferenceStore,
            dispatcher = testDispatcher,
        )
        removeHistory = RemoveHistory(
            repository = historyRepository,
            continueReadingSession = session,
        )
    }

    @Test
    fun `empty history emits null`() = runTest(testDispatcher) {
        val result = session.subscribe().first()

        result shouldBe null
    }

    @Test
    fun `unfinished latest chapter emits current chapter`() = runTest(testDispatcher) {
        val cover = MangaCover(
            mangaId = 10L,
            sourceId = 1L,
            isMangaFavorite = false,
            ogUrl = "https://example.com/csm.jpg",
            lastModified = 100L,
        )
        historyRepository.putEntry(
            id = 1L,
            mangaId = 10L,
            chapterId = 101L,
            title = "Chainsaw Man",
            readAtMs = 5_000L,
            cover = cover,
        )
        val currentChapter = Chapter.create().copy(
            id = 101L,
            mangaId = 10L,
            chapterNumber = 12.0,
            read = false,
            lastPageRead = 14L,
        )
        val nextChapter = Chapter.create().copy(
            id = 102L,
            mangaId = 10L,
            chapterNumber = 13.0,
            read = false,
        )
        coEvery { getNextChapters.await(10L, 101L, onlyUnread = false) } returns listOf(currentChapter, nextChapter)

        val result = session.subscribe().first()

        result?.mangaId shouldBe 10L
        result?.mangaTitle shouldBe "Chainsaw Man"
        result?.coverData shouldBe cover
        result?.chapter shouldBe currentChapter
        result?.lastReadAt shouldBe 5_000L
        result?.resumePage shouldBe null
    }

    @Test
    fun `finished latest chapter advances to first unread chapter`() = runTest(testDispatcher) {
        historyRepository.putEntry(
            id = 1L,
            mangaId = 20L,
            chapterId = 201L,
            title = "Dandadan",
            readAtMs = 9_000L,
        )
        val alreadyReadNext = Chapter.create().copy(
            id = 202L,
            mangaId = 20L,
            chapterNumber = 2.0,
            read = true,
        )
        val targetUnread = Chapter.create().copy(
            id = 203L,
            mangaId = 20L,
            chapterNumber = 3.0,
            read = false,
            lastPageRead = 0L,
        )
        coEvery { getNextChapters.await(20L, 201L, onlyUnread = false) } returns listOf(alreadyReadNext, targetUnread)

        val result = session.subscribe().first()

        result?.mangaId shouldBe 20L
        result?.chapter shouldBe targetUnread
        result?.lastReadAt shouldBe 9_000L
        result?.resumePage shouldBe null
    }

    @Test
    fun `finished latest chapter with no unread left and no active reread emits null`() = runTest(testDispatcher) {
        historyRepository.putEntry(
            id = 1L,
            mangaId = 30L,
            chapterId = 305L,
            title = "Monster",
            readAtMs = 12_000L,
        )
        val trailingRead = Chapter.create().copy(
            id = 306L,
            mangaId = 30L,
            chapterNumber = 162.0,
            read = true,
        )
        coEvery { getNextChapters.await(30L, 305L, onlyUnread = false) } returns listOf(trailingRead)

        val result = session.subscribe().first()

        result shouldBe null
    }

    @Test
    fun `mid-chapter reread emits current read chapter with resumePage`() = runTest(testDispatcher) {
        historyRepository.putEntry(
            id = 1L,
            mangaId = 40L,
            chapterId = 405L,
            title = "Solo Leveling",
            readAtMs = 15_000L,
        )
        val currentReadChapter = Chapter.create().copy(
            id = 405L,
            mangaId = 40L,
            chapterNumber = 5.0,
            read = true,
            lastPageRead = 11L,
        )
        val nextReadChapter = Chapter.create().copy(
            id = 406L,
            mangaId = 40L,
            chapterNumber = 6.0,
            read = true,
            lastPageRead = 24L,
        )
        coEvery { getNextChapters.await(40L, 405L, onlyUnread = false) } returns listOf(nextReadChapter)
        coEvery { getChapter.await(405L) } returns currentReadChapter

        session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))

        val result = session.subscribe().first()

        result?.mangaId shouldBe 40L
        result?.chapter shouldBe currentReadChapter
        result?.resumePage shouldBe 11
    }

    @Test
    fun `completed reread advances to next chapter starting at page 0, or null on final chapter`() =
        runTest(testDispatcher) {
            historyRepository.putEntry(
                id = 1L,
                mangaId = 40L,
                chapterId = 405L,
                title = "Solo Leveling",
                readAtMs = 16_000L,
            )
            val nextReadChapter = Chapter.create().copy(
                id = 406L,
                mangaId = 40L,
                chapterNumber = 6.0,
                read = true,
                lastPageRead = 24L,
            )
            coEvery { getNextChapters.await(40L, 405L, onlyUnread = false) } returns listOf(nextReadChapter)

            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = true))

            val nextResult = session.subscribe().first()
            nextResult?.mangaId shouldBe 40L
            nextResult?.chapter?.id shouldBe 406L
            nextResult?.chapter?.lastPageRead shouldBe 0L
            nextResult?.resumePage shouldBe 0

            // Completing reread on final chapter emits null
            historyRepository.putEntry(
                id = 2L,
                mangaId = 40L,
                chapterId = 500L,
                title = "Solo Leveling",
                readAtMs = 17_000L,
            )
            coEvery { getNextChapters.await(40L, 500L, onlyUnread = false) } returns emptyList()
            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 500L, isCompleted = true))

            session.subscribe().first() shouldBe null
        }

    @Test
    fun `completing an unread chapter on a manga with prior reread clears reread instead of advancing read chapters`() =
        runTest(testDispatcher) {
            // Prior active reread on manga 40 ch 405
            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))

            // User finishes newly released unread ch 410 on same manga 40; trailing ch 411 was already read
            historyRepository.putEntry(
                id = 2L,
                mangaId = 40L,
                chapterId = 410L,
                title = "Solo Leveling",
                readAtMs = 20_000L,
            )
            val trailingAlreadyRead = Chapter.create().copy(
                id = 411L,
                mangaId = 40L,
                chapterNumber = 11.0,
                read = true,
            )
            coEvery { getNextChapters.await(40L, 410L, onlyUnread = false) } returns listOf(trailingAlreadyRead)

            session.recordProgress(ProgressEvent.UnreadRead(mangaId = 40L, chapterId = 410L))

            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe ""
            session.subscribe().first() shouldBe null
        }

    @Test
    fun `reading an unread chapter midway clears any prior reread state across manga and chapters`() =
        runTest(testDispatcher) {
            val rereadChapter = Chapter.create().copy(
                id = 405L,
                mangaId = 40L,
                chapterNumber = 5.0,
                read = true,
                lastPageRead = 8L,
            )
            val readManga50Latest = Chapter.create().copy(
                id = 501L,
                mangaId = 50L,
                chapterNumber = 1.0,
                read = true,
            )
            historyRepository.putEntry(id = 1L, mangaId = 40L, chapterId = 405L, title = "Series A", readAtMs = 10_000L)
            historyRepository.putEntry(id = 2L, mangaId = 50L, chapterId = 501L, title = "Series B", readAtMs = 20_000L)
            coEvery { getNextChapters.await(40L, 405L, onlyUnread = false) } returns listOf(rereadChapter)
            coEvery { getNextChapters.await(50L, 501L, onlyUnread = false) } returns listOf(readManga50Latest)
            coEvery { getChapter.await(405L) } returns rereadChapter

            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))
            session.recordProgress(ProgressEvent.UnreadRead(mangaId = 50L, chapterId = 501L))

            // Even if Series B history is removed leaving Series A latest, stale reread must NOT resurrect
            historyRepository.resetHistory(listOf(2L))
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe ""
            session.subscribe().first() shouldBe null
        }

    @Test
    fun `invalid IDs and malformed preference strings degrade safely`() = runTest(testDispatcher) {
        historyRepository.putEntry(id = 1L, mangaId = 40L, chapterId = 405L, title = "Series A", readAtMs = 10_000L)
        coEvery { getNextChapters.await(40L, 405L, onlyUnread = false) } returns emptyList()

        session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))
        session.recordProgress(ProgressEvent.UnreadRead(mangaId = -1L, chapterId = 405L))
        session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 0L, isCompleted = true))
        preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe "40:405:false"

        preferenceStore.getString("pref_continue_reading_reread_state", "").set("corrupt:value")
        session.subscribe().first() shouldBe null
    }

    @Test
    fun `removeHistory reconciles active reread on row reset, manga reset, and clear all`() =
        runTest(testDispatcher) {
            val rereadChapter = Chapter.create().copy(
                id = 405L,
                mangaId = 40L,
                chapterNumber = 5.0,
                read = true,
                lastPageRead = 4L,
            )
            coEvery { getNextChapters.await(40L, 405L, onlyUnread = false) } returns listOf(rereadChapter)
            coEvery { getChapter.await(405L) } returns rereadChapter

            // 1. Removing an older unrelated row preserves active reread
            historyRepository.putEntry(id = 1L, mangaId = 10L, chapterId = 101L, title = "Old Series", readAtMs = 5_000L)
            historyRepository.putEntry(id = 2L, mangaId = 40L, chapterId = 405L, title = "Active Reread", readAtMs = 10_000L)
            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))

            removeHistory.await(listOf(1L))
            session.subscribe().first()?.chapter shouldBe rereadChapter

            // 2. Removing an unrelated manga preserves active reread
            historyRepository.putEntry(id = 3L, mangaId = 20L, chapterId = 201L, title = "Other Series", readAtMs = 8_000L)
            removeHistory.awaitManga(listOf(20L))
            session.subscribe().first()?.chapter shouldBe rereadChapter

            // 3. Removing the active reread row clears reread state immediately
            removeHistory.await(listOf(2L))
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe ""
            session.subscribe().first() shouldBe null

            // 4. Resetting by manga ID clears active reread for that manga
            historyRepository.putEntry(id = 4L, mangaId = 40L, chapterId = 405L, title = "Active Reread", readAtMs = 15_000L)
            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))
            removeHistory.awaitManga(listOf(40L))
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe ""

            // 5. Failed deleteAllHistory preserves state; successful deleteAllHistory clears state
            historyRepository.putEntry(id = 5L, mangaId = 40L, chapterId = 405L, title = "Active Reread", readAtMs = 20_000L)
            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))
            historyRepository.failNextDeleteAll = true
            removeHistory.awaitAll() shouldBe false
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe "40:405:false"

            removeHistory.awaitAll() shouldBe true
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe ""
            session.subscribe().first() shouldBe null
        }

    @Test
    fun `removeHistory preserves active reread if row reset fails silently and clears stale exposure`() =
        runTest(testDispatcher) {
            val rereadChapter = Chapter.create().copy(
                id = 405L,
                mangaId = 40L,
                chapterNumber = 5.0,
                read = true,
                lastPageRead = 4L,
            )
            coEvery { getNextChapters.await(40L, 405L, onlyUnread = false) } returns listOf(rereadChapter)
            coEvery { getChapter.await(405L) } returns rereadChapter

            historyRepository.putEntry(id = 2L, mangaId = 40L, chapterId = 405L, title = "Active Reread", readAtMs = 10_000L)
            session.recordProgress(ProgressEvent.Reread(mangaId = 40L, chapterId = 405L, isCompleted = false))

            // Silent DB failure leaves row intact -> reread must remain intact
            historyRepository.failNextReset = true
            removeHistory.await(listOf(2L))
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe "40:405:false"

            // If another manga was newer while stale state remained, deleting newer manga resets stale state
            historyRepository.putEntry(id = 9L, mangaId = 99L, chapterId = 999L, title = "Newer", readAtMs = 30_000L)
            removeHistory.await(listOf(9L))
            preferenceStore.getString("pref_continue_reading_reread_state", "").get() shouldBe ""
        }

    private class FakePreferenceStore : PreferenceStore {
        private val flows = mutableMapOf<String, MutableStateFlow<Any?>>()

        @Suppress("UNCHECKED_CAST")
        private fun <T> createPref(key: String, defaultValue: T): Preference<T> {
            val flow = flows.getOrPut(key) { MutableStateFlow(defaultValue) } as MutableStateFlow<T>
            return object : Preference<T> {
                override fun key(): String = key
                override fun get(): T = flow.value
                override fun set(value: T) {
                    flow.value = value
                }
                override fun isSet(): Boolean = flow.value != defaultValue
                override fun delete() {
                    flow.value = defaultValue
                }
                override fun defaultValue(): T = defaultValue
                override fun changes(): Flow<T> = flow
                override fun stateIn(scope: CoroutineScope): StateFlow<T> =
                    flow.stateIn(scope, SharingStarted.Eagerly, flow.value)
            }
        }

        override fun getString(key: String, defaultValue: String) = createPref(key, defaultValue)
        override fun getLong(key: String, defaultValue: Long) = createPref(key, defaultValue)
        override fun getInt(key: String, defaultValue: Int) = createPref(key, defaultValue)
        override fun getFloat(key: String, defaultValue: Float) = createPref(key, defaultValue)
        override fun getBoolean(key: String, defaultValue: Boolean) = createPref(key, defaultValue)
        override fun getStringSet(key: String, defaultValue: Set<String>) = createPref(key, defaultValue)
        override fun <T> getObjectFromString(
            key: String,
            defaultValue: T,
            serializer: (T) -> String,
            deserializer: (String) -> T,
        ) = createPref(key, defaultValue)

        override fun <T> getObjectFromInt(
            key: String,
            defaultValue: T,
            serializer: (T) -> Int,
            deserializer: (Int) -> T,
        ) = createPref(key, defaultValue)

        override fun getAll(): Map<String, *> = flows.mapValues { it.value.value }
    }

    private class FakeHistoryRepository : HistoryRepository {
        private val entriesFlow = MutableStateFlow<List<HistoryWithRelations>>(emptyList())
        var failNextDeleteAll = false
        var failNextReset = false

        fun putEntry(
            id: Long,
            mangaId: Long,
            chapterId: Long,
            title: String,
            readAtMs: Long,
            cover: MangaCover = MangaCover(
                mangaId = mangaId,
                sourceId = 1L,
                isMangaFavorite = false,
                ogUrl = null,
                lastModified = 0L,
            ),
        ) {
            val entry = HistoryWithRelations(
                id = id,
                chapterId = chapterId,
                mangaId = mangaId,
                ogTitle = title,
                chapterNumber = 1.0,
                read = false,
                lastPageRead = 0L,
                totalCountCalculated = 10L,
                readCountCalculated = 1L,
                readAt = Date(readAtMs),
                readDuration = 1_000L,
                coverData = cover,
            )
            entriesFlow.value = (entriesFlow.value.filterNot { it.id == id } + entry)
        }

        private fun sortedActiveEntries(entries: List<HistoryWithRelations>): List<HistoryWithRelations> {
            return entries
                .filter { (it.readAt?.time ?: 0L) > 0L }
                .sortedByDescending { it.readAt?.time ?: 0L }
                .distinctBy { it.mangaId }
        }

        override fun getHistory(
            query: String,
            unfinishedManga: Boolean?,
            unfinishedChapter: Boolean?,
            nonLibraryEntries: Boolean?,
        ): Flow<List<HistoryWithRelations>> = entriesFlow.map(::sortedActiveEntries)

        override suspend fun getLastHistory(): HistoryWithRelations? =
            sortedActiveEntries(entriesFlow.value).firstOrNull()

        override suspend fun getTotalReadDuration(): Long =
            entriesFlow.value.sumOf { it.readDuration }

        override fun getAllHistory(): Flow<List<History>> = entriesFlow.map { list ->
            list.map { History(id = it.id, chapterId = it.chapterId, readAt = it.readAt, readDuration = it.readDuration) }
        }

        override suspend fun getHistoryInRange(sinceEpochMs: Long, untilEpochMs: Long): List<MonthlyHistoryEntry> =
            emptyList()

        override suspend fun getHistoryByMangaId(mangaId: Long): List<History> =
            entriesFlow.value
                .filter { it.mangaId == mangaId }
                .map { History(id = it.id, chapterId = it.chapterId, readAt = it.readAt, readDuration = it.readDuration) }

        override suspend fun resetHistory(historyIds: List<Long>) {
            if (failNextReset) {
                failNextReset = false
                return
            }
            val idSet = historyIds.toSet()
            entriesFlow.value = entriesFlow.value.map { entry ->
                if (entry.id in idSet) entry.copy(readAt = Date(0L)) else entry
            }
        }

        override suspend fun resetHistoryByMangaIds(mangaIds: List<Long>) {
            if (failNextReset) {
                failNextReset = false
                return
            }
            val idSet = mangaIds.toSet()
            entriesFlow.value = entriesFlow.value.map { entry ->
                if (entry.mangaId in idSet) entry.copy(readAt = Date(0L)) else entry
            }
        }

        override suspend fun deleteAllHistory(): Boolean {
            if (failNextDeleteAll) {
                failNextDeleteAll = false
                return false
            }
            entriesFlow.value = emptyList()
            return true
        }

        override suspend fun upsertHistory(historyUpdate: HistoryUpdate) = Unit
        override suspend fun upsertHistory(historyUpdates: List<HistoryUpdate>) = Unit
    }
}
