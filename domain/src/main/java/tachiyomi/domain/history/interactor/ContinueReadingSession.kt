package tachiyomi.domain.history.interactor

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.history.model.ContinueReadingItem
import tachiyomi.domain.history.repository.HistoryRepository

/**
 * Coordinates the Continue Reading session state machine across target resolution,
 * active re-read serialization/parsing, reader progress transitions, and history-removal
 * reconciliation.
 */
class ContinueReadingSession(
    private val historyRepository: HistoryRepository,
    private val getNextChapters: GetNextChapters,
    private val getChapter: GetChapter,
    preferenceStore: PreferenceStore,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val rereadStatePref: Preference<String> =
        preferenceStore.getString(REREAD_STATE_KEY, "")
    private val stateMutex = Mutex()

    sealed interface ProgressEvent {
        data class UnreadRead(val mangaId: Long, val chapterId: Long) : ProgressEvent
        data class Reread(
            val mangaId: Long,
            val chapterId: Long,
            val isCompleted: Boolean,
        ) : ProgressEvent
    }

    sealed interface Invalidation {
        data object All : Invalidation
        data class Manga(val mangaIds: Collection<Long>) : Invalidation
        data object Rows : Invalidation
    }

    fun subscribe(): Flow<ContinueReadingItem?> {
        return combine(
            historyRepository.getHistory(
                query = "",
                unfinishedManga = null,
                unfinishedChapter = null,
                nonLibraryEntries = null,
            ),
            rereadStatePref.changes(),
        ) { entries, rawRereadState ->
            val latest = entries.firstOrNull() ?: return@combine null
            val subsequentOrCurrent = getNextChapters.await(
                mangaId = latest.mangaId,
                fromChapterId = latest.chapterId,
                onlyUnread = false,
            )

            val firstUnread = subsequentOrCurrent.firstOrNull { !it.read }
            val (targetChapter, resumePage) = if (firstUnread != null) {
                firstUnread to null
            } else {
                val rereadState = parseRereadState(rawRereadState)
                    ?.takeIf { it.mangaId == latest.mangaId && it.chapterId == latest.chapterId }
                    ?: return@combine null

                if (!rereadState.isCompleted) {
                    val currentChapter = getChapter.await(latest.chapterId) ?: return@combine null
                    currentChapter to currentChapter.lastPageRead.toInt().coerceAtLeast(0)
                } else {
                    val nextChapter = subsequentOrCurrent.firstOrNull() ?: return@combine null
                    nextChapter.copy(lastPageRead = 0L) to 0
                }
            }

            ContinueReadingItem(
                mangaId = latest.mangaId,
                mangaTitle = latest.title,
                coverData = latest.coverData,
                chapter = targetChapter,
                lastReadAt = latest.readAt?.time ?: 0L,
                resumePage = resumePage,
            )
        }
            .distinctUntilChanged()
            .flowOn(dispatcher)
    }

    suspend fun recordProgress(event: ProgressEvent) {
        val (mangaId, chapterId) = when (event) {
            is ProgressEvent.UnreadRead -> event.mangaId to event.chapterId
            is ProgressEvent.Reread -> event.mangaId to event.chapterId
        }
        if (mangaId <= 0L || chapterId <= 0L) return

        stateMutex.withLock {
            when (event) {
                is ProgressEvent.UnreadRead -> clearRereadIfSet()
                is ProgressEvent.Reread -> {
                    val encoded = "${event.mangaId}:${event.chapterId}:${event.isCompleted}"
                    if (rereadStatePref.get() != encoded) {
                        rereadStatePref.set(encoded)
                    }
                }
            }
        }
    }

    suspend fun <T> invalidateAfter(scope: Invalidation, mutation: suspend () -> T): T {
        return stateMutex.withLock {
            when (scope) {
                Invalidation.All -> {
                    val result = mutation()
                    if (result as? Boolean != false) {
                        clearRereadIfSet()
                    }
                    result
                }
                Invalidation.Rows, is Invalidation.Manga -> {
                    val currentReread = parseRereadState(rereadStatePref.get()) ?: return@withLock mutation()
                    val latestBefore = historyRepository.getLastHistory()
                    val result = mutation()
                    val latestAfter = historyRepository.getLastHistory()

                    val latestUnchanged = latestBefore != null &&
                        latestAfter != null &&
                        latestBefore.id == latestAfter.id &&
                        latestAfter.mangaId == currentReread.mangaId &&
                        latestAfter.chapterId == currentReread.chapterId

                    val targetMangaReset = scope is Invalidation.Manga &&
                        currentReread.mangaId in scope.mangaIds &&
                        historyRepository.getHistoryByMangaId(currentReread.mangaId).none {
                            it.chapterId == currentReread.chapterId && (it.readAt?.time ?: 0L) > 0L
                        }

                    if (!latestUnchanged || targetMangaReset) {
                        clearRereadIfSet()
                    }
                    result
                }
            }
        }
    }

    private fun clearRereadIfSet() {
        if (rereadStatePref.get().isNotEmpty()) {
            rereadStatePref.set("")
        }
    }

    private data class RereadState(
        val mangaId: Long,
        val chapterId: Long,
        val isCompleted: Boolean,
    )

    private companion object {
        const val REREAD_STATE_KEY = "pref_continue_reading_reread_state"

        fun parseRereadState(raw: String): RereadState? {
            if (raw.isBlank()) return null
            val parts = raw.split(':')
            if (parts.size != 3) return null
            val mangaId = parts[0].toLongOrNull() ?: return null
            val chapterId = parts[1].toLongOrNull() ?: return null
            val isCompleted = parts[2].toBooleanStrictOrNull() ?: return null
            return RereadState(
                mangaId = mangaId,
                chapterId = chapterId,
                isCompleted = isCompleted,
            )
        }
    }
}
