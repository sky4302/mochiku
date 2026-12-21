package tachiyomi.domain.history.interactor

import tachiyomi.domain.history.interactor.ContinueReadingSession.Invalidation
import tachiyomi.domain.history.repository.HistoryRepository

class RemoveHistory(
    private val repository: HistoryRepository,
    // KMK -->
    private val continueReadingSession: ContinueReadingSession,
    // KMK <--
) {

    suspend fun awaitAll(): Boolean {
        return continueReadingSession.invalidateAfter(Invalidation.All) {
            repository.deleteAllHistory()
        }
    }

    // KMK -->
    suspend fun await(historyIds: List<Long>) {
        if (historyIds.isEmpty()) return
        continueReadingSession.invalidateAfter(Invalidation.Rows) {
            repository.resetHistory(historyIds)
        }
    }

    suspend fun awaitManga(mangaIds: List<Long>) {
        if (mangaIds.isEmpty()) return
        continueReadingSession.invalidateAfter(Invalidation.Manga(mangaIds)) {
            repository.resetHistoryByMangaIds(mangaIds)
        }
    }
    // KMK <--
}
