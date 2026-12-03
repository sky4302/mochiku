package eu.kanade.tachiyomi.ui.library

import androidx.compose.runtime.Immutable
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.copyFrom
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mihon.domain.manga.model.toDomainManga
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightFeedType
import tachiyomi.domain.library.service.LibraryPreferences.LibrarySpotlightMode
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

private const val DAY_MS = 24L * 60L * 60L * 1000L
private const val SPOTLIGHT_CACHE_TTL_MS = 4L * DAY_MS / 6L
private const val MAX_TASTE_GENRES = 5
private const val HERO_COUNT = 5
private const val PICKS_COUNT = 6

@Immutable
data class SpotlightSourceOption(
    val id: Long,
    val name: String,
    val lang: String,
)

@Immutable
data class SpotlightMangaItem(
    val manga: Manga,
    val badgeText: String,
    val subLabel: String,
)

@Immutable
data class LibrarySpotlightData(
    val mode: LibrarySpotlightMode,
    val sourceId: Long,
    val sourceName: String,
    val matchedGenre: String?,
    val shelfTitle: String,
    val heroes: ImmutableList<SpotlightMangaItem>,
    val picks: ImmutableList<SpotlightMangaItem>,
    val isTasteMatched: Boolean,
    val fetchedAtMs: Long,
)

@Immutable
sealed interface LibrarySpotlightUiState {
    data object Hidden : LibrarySpotlightUiState
    data class Loading(
        val sourceName: String,
        val previous: LibrarySpotlightData? = null,
    ) : LibrarySpotlightUiState

    data class Ready(val data: LibrarySpotlightData) : LibrarySpotlightUiState
    data class Error(
        val sourceName: String,
        val message: String,
        val cached: LibrarySpotlightData? = null,
    ) : LibrarySpotlightUiState
}

@Immutable
data class SpotlightCoordinatorState(
    val mode: LibrarySpotlightMode = LibrarySpotlightMode.OFF,
    val sourceId: Long = -1L,
    val feedType: LibrarySpotlightFeedType = LibrarySpotlightFeedType.TASTE_POPULAR,
    val sources: ImmutableList<SpotlightSourceOption> = persistentListOf(),
    val pinnedBarSourceIds: ImmutableSet<Long> = persistentSetOf(),
    val availableTasteGenres: ImmutableList<String> = persistentListOf(),
    val selectedMoodGenre: String? = null,
    val favoriteIds: ImmutableSet<Long> = persistentSetOf(),
    val uiState: LibrarySpotlightUiState = LibrarySpotlightUiState.Hidden,
)

internal fun buildVisibleSpotlightChips(
    sources: List<SpotlightSourceOption>,
    selectedSourceId: Long,
    pinnedBarIds: Set<Long> = emptySet(),
    limit: Int = 4,
): List<SpotlightSourceOption> {
    if (sources.isEmpty() || limit <= 0) return emptyList()
    val pinned = if (pinnedBarIds.isNotEmpty()) {
        sources.filter { it.id in pinnedBarIds }
    } else {
        emptyList()
    }
    val base = if (pinned.isNotEmpty()) pinned else sources.take(limit)
    val selected = sources.firstOrNull { it.id == selectedSourceId }
    return when {
        selected == null -> base
        base.any { it.id == selected.id } -> base
        pinned.isNotEmpty() -> listOf(selected) + pinned
        else -> listOf(selected) + base.take(limit - 1)
    }
}

internal fun resolveSpotlightSources(
    sourceManager: SourceManager,
    enabledLangs: Set<String>,
    disabledIds: Set<String>,
    pinnedIds: Set<String>,
): ImmutableList<SpotlightSourceOption> {
    return sourceManager.getVisibleOnlineSources()
        .asSequence()
        .filter { it.lang in enabledLangs || it.lang == "all" }
        .filterNot { it.id.toString() in disabledIds }
        .sortedWith(
            compareByDescending<CatalogueSource> { it.id.toString() in pinnedIds }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
        .map { SpotlightSourceOption(id = it.id, name = it.name, lang = it.lang) }
        .toImmutableList()
}

internal fun observeSpotlightSources(
    sourceManager: SourceManager,
    sourcePreferences: SourcePreferences,
): Flow<ImmutableList<SpotlightSourceOption>> {
    return combine(
        sourceManager.isInitialized,
        sourcePreferences.enabledLanguages().changes(),
        sourcePreferences.disabledSources().changes(),
        sourcePreferences.pinnedSources().changes(),
    ) { initialized, enabledLangs, disabledIds, pinnedIds ->
        if (!initialized) {
            persistentListOf()
        } else {
            resolveSpotlightSources(sourceManager, enabledLangs, disabledIds, pinnedIds)
        }
    }
}

/**
 * Extracts ranked genre tastes from library entries using hybrid recency (`lastRead`) + read progress (`readCount`).
 */
internal fun computeLibraryTasteGenresFromManga(
    favorites: List<LibraryManga>,
    limit: Int = MAX_TASTE_GENRES,
    nowMs: Long = System.currentTimeMillis(),
): List<String> {
    if (favorites.isEmpty() || limit <= 0) return emptyList()
    val weights = LinkedHashMap<String, Int>()
    val displayNames = LinkedHashMap<String, String>()

    for (entry in favorites) {
        val genres = entry.manga.genre.orEmpty()
        if (genres.isEmpty()) continue
        val baseReadWeight = 1 + entry.readCount.coerceIn(0L, 12L).toInt()
        val ageMs = if (entry.lastRead > 0L) (nowMs - entry.lastRead).coerceAtLeast(0L) else Long.MAX_VALUE
        val recencyBonus = when {
            entry.lastRead <= 0L -> 0
            ageMs <= 7L * DAY_MS -> 18
            ageMs <= 30L * DAY_MS -> 10
            ageMs <= 90L * DAY_MS -> 4
            else -> 0
        }
        val itemWeight = baseReadWeight + recencyBonus
        for (raw in genres) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val key = trimmed.lowercase()
            weights[key] = (weights[key] ?: 0) + itemWeight
            displayNames.putIfAbsent(key, trimmed)
        }
    }

    return weights.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(limit)
        .mapNotNull { displayNames[it.key] }
}

internal fun computeLibraryTasteGenres(
    favorites: List<LibraryItem>,
    limit: Int = MAX_TASTE_GENRES,
    nowMs: Long = System.currentTimeMillis(),
): List<String> = computeLibraryTasteGenresFromManga(favorites.map { it.libraryManga }, limit, nowMs)

private fun flattenFilters(filters: List<Filter<*>>): List<Filter<*>> {
    val result = ArrayList<Filter<*>>()
    for (filter in filters) {
        when (filter) {
            is Filter.Group<*> -> {
                val children = filter.state.filterIsInstance<Filter<*>>()
                result.addAll(flattenFilters(children))
            }
            is Filter.Header, is Filter.Separator -> Unit
            else -> result.add(filter)
        }
    }
    return result
}

private fun isGenreSelectFilter(select: Filter.Select<*>): Boolean {
    val lower = select.name.lowercase()
    return lower.contains("genre") || lower.contains("tag") || lower.contains("category") || lower.contains("theme")
}

private fun tryApplyGenreTarget(
    leafFilters: List<Filter<*>>,
    target: String,
    allowPartial: Boolean,
): Boolean {
    val targetLower = target.lowercase()
    for (filter in leafFilters) {
        when (filter) {
            is Filter.TriState -> {
                val nameLower = filter.name.trim().lowercase()
                val matched = nameLower == targetLower ||
                    (allowPartial && targetLower.length >= 4 && nameLower.contains(targetLower))
                if (matched) {
                    filter.state = Filter.TriState.STATE_INCLUDE
                    return true
                }
            }
            is Filter.CheckBox -> {
                val nameLower = filter.name.trim().lowercase()
                val matched = nameLower == targetLower ||
                    (allowPartial && targetLower.length >= 4 && nameLower.contains(targetLower))
                if (matched) {
                    filter.state = true
                    return true
                }
            }
            is Filter.Select<*> -> {
                if (!isGenreSelectFilter(filter)) continue
                val idx = filter.values.indexOfFirst { option ->
                    val optLower = option?.toString()?.trim()?.lowercase().orEmpty()
                    optLower == targetLower || (allowPartial && targetLower.length >= 4 && optLower.contains(targetLower))
                }
                if (idx >= 0) {
                    filter.state = idx
                    return true
                }
            }
            else -> Unit
        }
    }
    return false
}

private fun preferPopularSort(leafFilters: List<Filter<*>>) {
    val sortFilter = leafFilters.filterIsInstance<Filter.Sort>().firstOrNull() ?: return
    val keywords = listOf("popular", "view", "follow", "rating", "trending", "top")
    val popularIdx = sortFilter.values.indexOfFirst { label ->
        val lower = label.lowercase()
        keywords.any { lower.contains(it) }
    }
    if (popularIdx >= 0) {
        sortFilter.state = Filter.Sort.Selection(index = popularIdx, ascending = false)
    }
}

/**
 * Matches and activates the highest-priority genre filter inside [filters] for an untouched public extension.
 * Returns the matched genre label, or `null` when the extension exposes no matching genre filter.
 */
internal fun applyTasteGenreFilter(
    filters: FilterList,
    targetGenres: List<String>,
): String? {
    if (targetGenres.isEmpty() || filters.isEmpty()) return null
    val leaves = flattenFilters(filters)

    // Pass 1: exact name match across top taste genres; Pass 2: safe substring match
    val matched = targetGenres.firstOrNull { tryApplyGenreTarget(leaves, it, allowPartial = false) }
        ?: targetGenres.firstOrNull { tryApplyGenreTarget(leaves, it, allowPartial = true) }

    if (matched != null) {
        preferPopularSort(leaves)
    }
    return matched
}

internal fun statusLabel(status: Long): String? = when (status.toInt()) {
    SManga.ONGOING -> "Ongoing"
    SManga.COMPLETED, SManga.PUBLISHING_FINISHED -> "Completed"
    SManga.ON_HIATUS -> "On Hiatus"
    else -> null
}

/**
 * Selects unread highlights from the user's own Library scored by top genres and daily rotation.
 */
internal fun buildOfflineLibrarySpotlightFromManga(
    favorites: List<LibraryManga>,
    daySeed: Long = LocalDate.now().toEpochDay(),
    moodOverride: String? = null,
    nowMs: Long = System.currentTimeMillis(),
): LibrarySpotlightData? {
    val unreadPool = favorites.filter { it.unreadCount > 0L }
    if (unreadPool.isEmpty()) return null

    val baseTopGenres = computeLibraryTasteGenresFromManga(favorites, nowMs = nowMs)
    val normalizedMood = moodOverride?.trim()?.takeIf { it.isNotEmpty() }
    val normalizedMoodKey = normalizedMood?.lowercase()
    val effectiveGenres = if (normalizedMood != null) {
        listOf(normalizedMood) + baseTopGenres.filterNot { it.equals(normalizedMood, ignoreCase = true) }
    } else {
        baseTopGenres
    }
    val topGenreKeys = effectiveGenres.map { it.lowercase() }

    val ranked = unreadPool.sortedWith(
        compareByDescending<LibraryManga> { entry ->
            val genres = entry.manga.genre.orEmpty().map { it.trim().lowercase() }.toSet()
            var score = 0
            if (normalizedMoodKey != null && normalizedMoodKey in genres) {
                score += 12
            }
            topGenreKeys.take(3).forEachIndexed { idx, g ->
                if (g in genres) score += (6 - idx * 2)
            }
            if (entry.readCount == 0L) score += 3
            val jitter = ((entry.id xor daySeed).hashCode() and 0x7fffffff) % 4
            score * 10 + jitter
        }
            .thenByDescending { it.unreadCount }
            .thenBy { it.id },
    )

    val mapped = ranked.map { entry ->
        val manga = entry.manga
        val unread = entry.unreadCount
        val badge = if (entry.readCount == 0L) "UNSTARTED" else "$unread UNREAD"
        val genrePreview = manga.genre.orEmpty().take(2).joinToString(" · ")
        val sub = genrePreview.ifEmpty { "$unread ch left" }
        SpotlightMangaItem(manga = manga, badgeText = badge, subLabel = sub)
    }

    val heroes = mapped.take(HERO_COUNT).toImmutableList()
    val picks = mapped.drop(heroes.size).ifEmpty { mapped }.take(PICKS_COUNT).toImmutableList()

    return LibrarySpotlightData(
        mode = LibrarySpotlightMode.LIBRARY_PICKS,
        sourceId = -1L,
        sourceName = "Your Library",
        matchedGenre = normalizedMood ?: baseTopGenres.firstOrNull(),
        shelfTitle = if (normalizedMood != null) "Unread Picks · $normalizedMood" else "Unread Picks in Library",
        heroes = heroes,
        picks = picks,
        isTasteMatched = effectiveGenres.isNotEmpty(),
        fetchedAtMs = System.currentTimeMillis(),
    )
}

internal fun buildOfflineLibrarySpotlight(
    favorites: List<LibraryItem>,
    daySeed: Long = LocalDate.now().toEpochDay(),
): LibrarySpotlightData? = buildOfflineLibrarySpotlightFromManga(favorites.map { it.libraryManga }, daySeed)

internal object LibrarySpotlightEngine {

    private data class CacheKey(
        val sourceId: Long,
        val feedType: LibrarySpotlightFeedType,
        val genreKey: String,
    )

    private val cache = ConcurrentHashMap<CacheKey, LibrarySpotlightData>()

    fun getCachedExtensionSpotlight(
        sourceId: Long,
        favorites: List<LibraryItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): LibrarySpotlightData? = getCachedExtensionSpotlightForManga(
        sourceId = sourceId,
        favorites = favorites.map { it.libraryManga },
        nowMs = nowMs,
    )

    fun getCachedExtensionSpotlightForManga(
        sourceId: Long,
        favorites: List<LibraryManga>,
        feedType: LibrarySpotlightFeedType = LibrarySpotlightFeedType.TASTE_POPULAR,
        moodOverride: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): LibrarySpotlightData? {
        val exact = when (feedType) {
            LibrarySpotlightFeedType.LATEST -> cache[CacheKey(sourceId, feedType, "")]
            LibrarySpotlightFeedType.TASTE_POPULAR -> {
                val explicitMood = moodOverride?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                if (explicitMood != null) {
                    cache[CacheKey(sourceId, feedType, explicitMood)]
                } else {
                    val topGenreKey = computeLibraryTasteGenresFromManga(favorites, nowMs = nowMs)
                        .firstOrNull()?.lowercase().orEmpty()
                    cache[CacheKey(sourceId, feedType, topGenreKey)]
                        ?: cache.entries.firstOrNull {
                            it.key.sourceId == sourceId && it.key.feedType == feedType
                        }?.value
                }
            }
        } ?: return null
        return exact.takeIf { nowMs - it.fetchedAtMs <= SPOTLIGHT_CACHE_TTL_MS }
    }

    fun invalidateSource(sourceId: Long) {
        cache.keys.removeIf { it.sourceId == sourceId }
    }

    suspend fun loadExtensionSpotlight(
        source: CatalogueSource,
        favorites: List<LibraryItem>,
        networkToLocalManga: NetworkToLocalManga,
        forceRefresh: Boolean = false,
    ): LibrarySpotlightData = loadExtensionSpotlightForManga(
        source = source,
        favorites = favorites.map { it.libraryManga },
        networkToLocalManga = networkToLocalManga,
        forceRefresh = forceRefresh,
    )

    suspend fun loadExtensionSpotlightForManga(
        source: CatalogueSource,
        favorites: List<LibraryManga>,
        networkToLocalManga: NetworkToLocalManga,
        feedType: LibrarySpotlightFeedType = LibrarySpotlightFeedType.TASTE_POPULAR,
        moodOverride: String? = null,
        forceRefresh: Boolean = false,
    ): LibrarySpotlightData = loadExtensionSpotlightFromSource(
        source = source,
        favorites = favorites,
        feedType = feedType,
        moodOverride = moodOverride,
        forceRefresh = forceRefresh,
        localizeMangas = { domainMangas -> networkToLocalManga(domainMangas, updateInfo = false) },
    )

    internal suspend fun loadExtensionSpotlightFromSource(
        source: CatalogueSource,
        favorites: List<LibraryManga>,
        feedType: LibrarySpotlightFeedType = LibrarySpotlightFeedType.TASTE_POPULAR,
        moodOverride: String? = null,
        forceRefresh: Boolean = false,
        localizeMangas: suspend (List<Manga>) -> List<Manga> = { domainMangas ->
            domainMangas.mapIndexed { idx, manga -> manga.copy(id = idx.toLong() + 1L) }
        },
    ): LibrarySpotlightData = withIOContext {
        val normalizedMood = moodOverride?.trim()?.takeIf { it.isNotEmpty() }
        val topGenres = computeLibraryTasteGenresFromManga(favorites)
        val effectiveGenres = if (normalizedMood != null) listOf(normalizedMood) else topGenres
        val usesLatest = feedType == LibrarySpotlightFeedType.LATEST && source.supportsLatest
        val keyGenre = if (usesLatest) {
            ""
        } else {
            effectiveGenres.firstOrNull()?.lowercase().orEmpty()
        }
        val key = CacheKey(source.id, feedType, keyGenre)

        if (!forceRefresh) {
            val cached = cache[key]
            if (cached != null && System.currentTimeMillis() - cached.fetchedAtMs <= SPOTLIGHT_CACHE_TTL_MS) {
                return@withIOContext cached
            }
        }

        var matchedGenre: String? = null
        var usedLatestFeed = false
        val rawMangas = if (usesLatest) {
            usedLatestFeed = true
            source.getLatestUpdates(1).mangas
        } else {
            val filters = runCatching { source.getFilterList() }.getOrDefault(FilterList())
            matchedGenre = applyTasteGenreFilter(filters, effectiveGenres)

            val genreResults = if (matchedGenre != null) {
                runCatching { source.getSearchManga(1, "", filters).mangas }.getOrNull().orEmpty()
            } else {
                emptyList()
            }

            if (genreResults.size >= 4) {
                genreResults
            } else {
                matchedGenre = null
                source.getPopularManga(1).mangas
            }
        }

        val domainMangas = rawMangas
            .distinctBy { it.url }
            .take(HERO_COUNT + PICKS_COUNT + 4)
            .map { it.toDomainManga(source.id) }

        val localMangas = if (domainMangas.isNotEmpty()) {
            localizeMangas(domainMangas)
        } else {
            emptyList()
        }

        val favoriteIds = favorites.map { it.manga.id }.toSet()
        val heroPool = localMangas.take(HERO_COUNT)
        val heroes = heroPool.mapIndexed { idx, manga ->
            val rankPrefix = "#${idx + 1}"
            val badge = when {
                usedLatestFeed -> "$rankPrefix LATEST"
                matchedGenre != null -> "$rankPrefix ${matchedGenre.uppercase()}"
                else -> "$rankPrefix POPULAR"
            }
            SpotlightMangaItem(
                manga = manga,
                badgeText = badge,
                subLabel = buildSubLabel(manga, source.name),
            )
        }.toImmutableList()

        val heroIds = heroPool.map { it.id }.toSet()
        val nonHeroCandidates = localMangas.filterNot { it.id in heroIds }
        val discoveryPreferred = nonHeroCandidates.sortedBy { if (it.id in favoriteIds) 1 else 0 }
        val picks = discoveryPreferred
            .ifEmpty { localMangas }
            .take(PICKS_COUNT)
            .mapIndexed { idx, manga ->
                val badge = if (manga.id in favoriteIds) "SAVED" else ""
                SpotlightMangaItem(
                    manga = manga,
                    badgeText = badge,
                    subLabel = matchedGenre ?: statusLabel(manga.status) ?: "#${heroPool.size + idx + 1} Pick",
                )
            }
            .toImmutableList()

        val data = LibrarySpotlightData(
            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
            sourceId = source.id,
            sourceName = source.name,
            matchedGenre = matchedGenre,
            shelfTitle = when {
                usedLatestFeed -> "Latest on ${source.name}"
                matchedGenre != null -> "Best Picks · $matchedGenre"
                else -> "Popular on ${source.name}"
            },
            heroes = heroes,
            picks = picks,
            isTasteMatched = matchedGenre != null,
            fetchedAtMs = System.currentTimeMillis(),
        )
        cache[key] = data
        data
    }

    /** Lazily fetches full metadata (genres and synopsis) when inline list data omits them. */
    suspend fun enrichItemDetails(
        source: CatalogueSource,
        manga: Manga,
    ): Manga = withIOContext {
        if (!manga.genre.isNullOrEmpty() && !manga.description.isNullOrBlank()) return@withIOContext manga
        val updated = runCatching {
            source.getMangaUpdate(
                manga = manga.toSManga(),
                chapters = emptyList(),
                fetchDetails = true,
                fetchChapters = false,
            ).manga
        }.getOrNull() ?: return@withIOContext manga

        val enriched = manga.copyFrom(updated)
        updateCachedItem(source.id, enriched)
        enriched
    }

    private fun updateCachedItem(sourceId: Long, enriched: Manga) {
        cache.entries.forEach { (key, data) ->
            if (key.sourceId == sourceId) {
                val updated = applyItemDetails(data, enriched)
                if (updated !== data) {
                    cache[key] = updated
                }
            }
        }
    }

    fun applyHeroDetails(data: LibrarySpotlightData, enriched: Manga): LibrarySpotlightData =
        applyItemDetails(data, enriched)

    fun applyItemDetails(data: LibrarySpotlightData, enriched: Manga): LibrarySpotlightData {
        val inHeroes = data.heroes.any { it.manga.id == enriched.id }
        val inPicks = data.picks.any { it.manga.id == enriched.id }
        if (!inHeroes && !inPicks) return data
        return data.copy(
            heroes = if (inHeroes) {
                data.heroes.map { hero ->
                    if (hero.manga.id == enriched.id) {
                        hero.copy(manga = enriched, subLabel = buildSubLabel(enriched, data.sourceName))
                    } else {
                        hero
                    }
                }.toImmutableList()
            } else {
                data.heroes
            },
            picks = if (inPicks) {
                data.picks.map { pick ->
                    if (pick.manga.id == enriched.id) {
                        val updatedSubLabel = if (
                            data.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT &&
                            !enriched.genre.isNullOrEmpty()
                        ) {
                            buildSubLabel(enriched, data.sourceName)
                        } else {
                            pick.subLabel
                        }
                        pick.copy(manga = enriched, subLabel = updatedSubLabel)
                    } else {
                        pick
                    }
                }.toImmutableList()
            } else {
                data.picks
            },
        )
    }

    private fun buildSubLabel(manga: Manga, sourceName: String): String {
        val genres = manga.genre.orEmpty().take(3).joinToString(", ")
        if (genres.isNotEmpty()) return genres
        return statusLabel(manga.status)?.let { "$sourceName · $it" } ?: sourceName
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class LibrarySpotlightController(
    private val scope: CoroutineScope,
    private val libraryPreferences: LibraryPreferences,
    private val sourceManager: SourceManager,
    private val sourcePreferences: SourcePreferences,
    private val getLibraryManga: GetLibraryManga,
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
) {
    private val mutableState = MutableStateFlow(SpotlightCoordinatorState())
    val state: StateFlow<SpotlightCoordinatorState> = mutableState.asStateFlow()

    private val latestFavorites = MutableStateFlow<List<LibraryManga>>(emptyList())
    private val latestPinnedBarIds = MutableStateFlow(
        parsePinnedSourceIds(libraryPreferences.librarySpotlightPinnedSources().get()),
    )
    private val selectedMoodFlow = MutableStateFlow<String?>(null)
    private val refreshTick = MutableStateFlow(0L)
    private var forceNextExtensionFetch = false

    private fun parsePinnedSourceIds(raw: Set<String>): ImmutableSet<Long> =
        raw.mapNotNull { it.toLongOrNull() }.toImmutableSet()

    init {
        scope.launchIO {
            libraryPreferences.librarySpotlightMode().changes()
                .distinctUntilChanged()
                .flatMapLatest { mode ->
                    when (mode) {
                        LibrarySpotlightMode.OFF -> flowOf(SpotlightCoordinatorState(mode = LibrarySpotlightMode.OFF))
                        LibrarySpotlightMode.LIBRARY_PICKS -> observeOfflinePicks()
                        LibrarySpotlightMode.EXTENSION_SPOTLIGHT -> observeExtensionSpotlight()
                    }
                }
                .collect { next ->
                    mutableState.value = next
                }
        }
    }

    private fun observeOfflinePicks(): Flow<SpotlightCoordinatorState> {
        return combine(
            getLibraryManga.subscribe(),
            observeSpotlightSources(sourceManager, sourcePreferences),
            libraryPreferences.librarySpotlightPinnedSources().changes(),
            selectedMoodFlow,
            refreshTick,
        ) { favorites, sources, rawPinnedIds, selectedMood, tick ->
            latestFavorites.value = favorites
            val pinnedIds = parsePinnedSourceIds(rawPinnedIds)
            latestPinnedBarIds.value = pinnedIds
            val favIds = favorites.map { it.manga.id }.toImmutableSet()
            val tasteGenres = computeLibraryTasteGenresFromManga(favorites).toImmutableList()
            val data = buildOfflineLibrarySpotlightFromManga(
                favorites = favorites,
                daySeed = LocalDate.now().toEpochDay() + tick,
                moodOverride = selectedMood,
            )
            val uiState = if (data != null) {
                LibrarySpotlightUiState.Ready(data)
            } else {
                LibrarySpotlightUiState.Error(
                    sourceName = "Your Library",
                    message = "No unread chapters left in your library right now.",
                )
            }
            SpotlightCoordinatorState(
                mode = LibrarySpotlightMode.LIBRARY_PICKS,
                sourceId = -1L,
                feedType = libraryPreferences.librarySpotlightFeedType().get(),
                sources = sources,
                pinnedBarSourceIds = pinnedIds,
                availableTasteGenres = tasteGenres,
                selectedMoodGenre = selectedMood,
                favoriteIds = favIds,
                uiState = uiState,
            )
        }
    }

    private fun observeExtensionSpotlight(): Flow<SpotlightCoordinatorState> {
        return channelFlow {
            if (latestFavorites.value.isEmpty()) {
                latestFavorites.value = runCatching { getLibraryManga.await() }.getOrDefault(emptyList())
            }
            latestPinnedBarIds.value = parsePinnedSourceIds(libraryPreferences.librarySpotlightPinnedSources().get())
            launch {
                libraryPreferences.librarySpotlightPinnedSources().changes()
                    .map(::parsePinnedSourceIds)
                    .distinctUntilChanged()
                    .collect { pinnedIds ->
                        latestPinnedBarIds.value = pinnedIds
                        mutableState.update { current ->
                            if (current.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
                                current.copy(pinnedBarSourceIds = pinnedIds)
                            } else {
                                current
                            }
                        }
                    }
            }
            launch {
                getLibraryManga.subscribe()
                    .map { favorites ->
                        latestFavorites.value = favorites
                        favorites.map { it.manga.id }.toImmutableSet() to
                            computeLibraryTasteGenresFromManga(favorites).toImmutableList()
                    }
                    .distinctUntilChanged()
                    .collect { (favIds, tasteGenres) ->
                        mutableState.update { current ->
                            if (current.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
                                current.copy(
                                    favoriteIds = favIds,
                                    availableTasteGenres = tasteGenres,
                                )
                            } else {
                                current
                            }
                        }
                    }
            }

            combine(
                combine(sourceManager.isInitialized, observeSpotlightSources(sourceManager, sourcePreferences)) { a, b ->
                    a to b
                },
                libraryPreferences.librarySpotlightSourceId().changes(),
                libraryPreferences.librarySpotlightFeedType().changes(),
                selectedMoodFlow,
                refreshTick,
            ) { (initialized, sources), configuredSourceId, feedType, selectedMood, _ ->
                ExtensionQueryParams(initialized, sources, configuredSourceId, feedType, selectedMood)
            }.collectLatest { (initialized, sources, configuredSourceId, feedType, selectedMood) ->
                val favorites = latestFavorites.value
                val favIds = favorites.map { it.manga.id }.toImmutableSet()
                val pinnedIds = latestPinnedBarIds.value
                val tasteGenres = computeLibraryTasteGenresFromManga(favorites).toImmutableList()

                if (!initialized) {
                    send(
                        SpotlightCoordinatorState(
                            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                            sourceId = configuredSourceId,
                            feedType = feedType,
                            sources = sources,
                            pinnedBarSourceIds = pinnedIds,
                            availableTasteGenres = tasteGenres,
                            selectedMoodGenre = selectedMood,
                            favoriteIds = favIds,
                            uiState = LibrarySpotlightUiState.Loading("Extensions"),
                        ),
                    )
                    return@collectLatest
                }

                val activeOption = sources.firstOrNull { it.id == configuredSourceId } ?: sources.firstOrNull()
                if (activeOption == null) {
                    send(
                        SpotlightCoordinatorState(
                            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                            sourceId = -1L,
                            feedType = feedType,
                            sources = sources,
                            pinnedBarSourceIds = pinnedIds,
                            availableTasteGenres = tasteGenres,
                            selectedMoodGenre = selectedMood,
                            favoriteIds = favIds,
                            uiState = LibrarySpotlightUiState.Error(
                                sourceName = "Extensions",
                                message = "No enabled online extensions available.",
                            ),
                        ),
                    )
                    return@collectLatest
                }

                val catalogueSource = sourceManager.get(activeOption.id) as? CatalogueSource
                if (catalogueSource == null) {
                    send(
                        SpotlightCoordinatorState(
                            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                            sourceId = activeOption.id,
                            feedType = feedType,
                            sources = sources,
                            pinnedBarSourceIds = pinnedIds,
                            availableTasteGenres = tasteGenres,
                            selectedMoodGenre = selectedMood,
                            favoriteIds = favIds,
                            uiState = LibrarySpotlightUiState.Error(
                                sourceName = activeOption.name,
                                message = "Selected extension does not support browsing.",
                            ),
                        ),
                    )
                    return@collectLatest
                }

                val force = forceNextExtensionFetch
                forceNextExtensionFetch = false

                val cached = if (!force) {
                    LibrarySpotlightEngine.getCachedExtensionSpotlightForManga(
                        sourceId = catalogueSource.id,
                        favorites = favorites,
                        feedType = feedType,
                        moodOverride = selectedMood,
                    )
                } else {
                    null
                }
                if (cached != null) {
                    send(
                        SpotlightCoordinatorState(
                            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                            sourceId = activeOption.id,
                            feedType = feedType,
                            sources = sources,
                            pinnedBarSourceIds = latestPinnedBarIds.value,
                            availableTasteGenres = tasteGenres,
                            selectedMoodGenre = selectedMood,
                            favoriteIds = favIds,
                            uiState = LibrarySpotlightUiState.Ready(cached),
                        ),
                    )
                    return@collectLatest
                }

                val previousReady = (mutableState.value.uiState as? LibrarySpotlightUiState.Ready)?.data
                send(
                    SpotlightCoordinatorState(
                        mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                        sourceId = activeOption.id,
                        feedType = feedType,
                        sources = sources,
                        pinnedBarSourceIds = latestPinnedBarIds.value,
                        availableTasteGenres = tasteGenres,
                        selectedMoodGenre = selectedMood,
                        favoriteIds = favIds,
                        uiState = LibrarySpotlightUiState.Loading(
                            sourceName = activeOption.name,
                            previous = previousReady?.takeIf { it.sourceId == activeOption.id },
                        ),
                    ),
                )

                try {
                    val data = LibrarySpotlightEngine.loadExtensionSpotlightForManga(
                        source = catalogueSource,
                        favorites = favorites,
                        networkToLocalManga = networkToLocalManga,
                        feedType = feedType,
                        moodOverride = selectedMood,
                        forceRefresh = force,
                    )
                    send(
                        SpotlightCoordinatorState(
                            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                            sourceId = activeOption.id,
                            feedType = feedType,
                            sources = sources,
                            pinnedBarSourceIds = latestPinnedBarIds.value,
                            availableTasteGenres = computeLibraryTasteGenresFromManga(latestFavorites.value)
                                .toImmutableList(),
                            selectedMoodGenre = selectedMood,
                            favoriteIds = latestFavorites.value.map { it.manga.id }.toImmutableSet(),
                            uiState = LibrarySpotlightUiState.Ready(data),
                        ),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val fallbackCache = LibrarySpotlightEngine.getCachedExtensionSpotlightForManga(
                        sourceId = catalogueSource.id,
                        favorites = favorites,
                        feedType = feedType,
                        moodOverride = selectedMood,
                    )
                    send(
                        SpotlightCoordinatorState(
                            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
                            sourceId = activeOption.id,
                            feedType = feedType,
                            sources = sources,
                            pinnedBarSourceIds = latestPinnedBarIds.value,
                            availableTasteGenres = tasteGenres,
                            selectedMoodGenre = selectedMood,
                            favoriteIds = latestFavorites.value.map { it.manga.id }.toImmutableSet(),
                            uiState = LibrarySpotlightUiState.Error(
                                sourceName = activeOption.name,
                                message = e.message ?: "Failed to load spotlight",
                                cached = fallbackCache,
                            ),
                        ),
                    )
                }
            }
        }
    }

    fun setMode(mode: LibrarySpotlightMode) {
        libraryPreferences.librarySpotlightMode().set(mode)
    }

    fun selectSource(sourceId: Long) {
        libraryPreferences.librarySpotlightSourceId().set(sourceId)
        if (libraryPreferences.librarySpotlightMode().get() != LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
            libraryPreferences.librarySpotlightMode().set(LibrarySpotlightMode.EXTENSION_SPOTLIGHT)
        }
    }

    fun toggleBarSource(sourceId: Long) {
        val pref = libraryPreferences.librarySpotlightPinnedSources()
        val key = sourceId.toString()
        val updated = pref.get().toMutableSet().apply {
            if (!add(key)) remove(key)
        }
        pref.set(updated)
    }

    fun setFeedType(feedType: LibrarySpotlightFeedType) {
        libraryPreferences.librarySpotlightFeedType().set(feedType)
    }

    fun setMoodGenre(genre: String?) {
        selectedMoodFlow.value = genre?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun refresh() {
        val current = mutableState.value
        if (current.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT && current.sourceId > 0L) {
            LibrarySpotlightEngine.invalidateSource(current.sourceId)
            forceNextExtensionFetch = true
        }
        refreshTick.value += 1L
    }

    fun enrichHero(manga: Manga) {
        if ((!manga.genre.isNullOrEmpty() && !manga.description.isNullOrBlank()) || manga.source <= 0L) return
        val source = sourceManager.get(manga.source) as? CatalogueSource ?: return
        scope.launchIO {
            val enriched = LibrarySpotlightEngine.enrichItemDetails(source, manga)
            if (enriched == manga) return@launchIO
            mutableState.update { current ->
                val ready = current.uiState as? LibrarySpotlightUiState.Ready ?: return@update current
                current.copy(
                    uiState = LibrarySpotlightUiState.Ready(
                        LibrarySpotlightEngine.applyItemDetails(ready.data, enriched),
                    ),
                )
            }
        }
    }

    private data class ExtensionQueryParams(
        val initialized: Boolean,
        val sources: ImmutableList<SpotlightSourceOption>,
        val configuredSourceId: Long,
        val feedType: LibrarySpotlightFeedType,
        val selectedMood: String?,
    )

    fun toggleFavorite(manga: Manga) {
        scope.launchIO {
            val currentlyFav = manga.id in mutableState.value.favoriteIds || manga.favorite
            if (currentlyFav) {
                updateManga.awaitUpdateFavorite(manga.id, false)
            } else {
                val updated = updateManga.awaitUpdateFavorite(manga.id, true)
                if (!updated) return@launchIO
                val categories = getCategories.await().filterNot { it.isSystemCategory }
                val defaultCatId = libraryPreferences.defaultCategory().get().toLong()
                val targetCategories = if (defaultCatId > 0L && categories.any { it.id == defaultCatId }) {
                    listOf(defaultCatId)
                } else {
                    emptyList()
                }
                setMangaCategories.await(manga.id, targetCategories)
            }
        }
    }
}
