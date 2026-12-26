package eu.kanade.tachiyomi.ui.library

import androidx.compose.runtime.Immutable
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.copyFrom
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.getFilterListOrEmpty
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import exh.log.xLogE
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.domain.manga.model.toDomainManga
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
data class SpotlightSourceSnapshot(
    val isInitialized: Boolean = false,
    val sources: ImmutableList<SpotlightSourceOption> = persistentListOf(),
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
data class SpotlightSettingsState(
    val mode: LibrarySpotlightMode = LibrarySpotlightMode.OFF,
    val sourceId: Long = -1L,
    val sources: ImmutableList<SpotlightSourceOption> = persistentListOf(),
    val pinnedBarSourceIds: ImmutableSet<Long> = persistentSetOf(),
    val isSourcesInitialized: Boolean = false,
)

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
    val enrichingMangaIds: ImmutableSet<Long> = persistentSetOf(),
)

sealed interface SpotlightAction {
    sealed interface Settings : SpotlightAction {
        data class SetMode(val mode: LibrarySpotlightMode) : Settings
        data class SelectSource(val sourceId: Long) : Settings
        data class TogglePinnedSource(val sourceId: Long) : Settings
    }

    data class SetFeedType(val feedType: LibrarySpotlightFeedType) : SpotlightAction
    data class SetMoodGenre(val genre: String?) : SpotlightAction
    data object Refresh : SpotlightAction
    data class EnrichManga(val manga: Manga) : SpotlightAction
    data class ToggleFavorite(val manga: Manga) : SpotlightAction
}

internal interface SpotlightSourceCatalog {
    fun observeSources(): Flow<SpotlightSourceSnapshot>
    fun getCatalogueSource(sourceId: Long): CatalogueSource?
}

internal interface SpotlightLibraryPort {
    fun observeFavorites(): Flow<List<LibraryManga>>
    suspend fun localizeManga(mangas: List<Manga>): List<Manga>
    suspend fun setFavorite(mangaId: Long, favorite: Boolean, defaultCategoryId: Long)
}

internal class KomikkuSpotlightSourceCatalog(
    private val sourceManager: SourceManager,
    private val sourcePreferences: SourcePreferences,
) : SpotlightSourceCatalog {

    override fun observeSources(): Flow<SpotlightSourceSnapshot> {
        return combine(
            sourceManager.isInitialized,
            sourcePreferences.enabledLanguages().changes(),
            sourcePreferences.disabledSources().changes(),
            sourcePreferences.pinnedSources().changes(),
        ) { initialized, enabledLangs, disabledIds, pinnedIds ->
            if (!initialized) {
                SpotlightSourceSnapshot(isInitialized = false, sources = persistentListOf())
            } else {
                SpotlightSourceSnapshot(
                    isInitialized = true,
                    sources = resolveSpotlightSources(sourceManager, enabledLangs, disabledIds, pinnedIds),
                )
            }
        }
    }

    override fun getCatalogueSource(sourceId: Long): CatalogueSource? {
        return sourceManager.get(sourceId) as? CatalogueSource
    }
}

internal class KomikkuSpotlightLibraryPort(
    private val getLibraryManga: GetLibraryManga,
    private val networkToLocalManga: NetworkToLocalManga,
    private val updateManga: UpdateManga,
    private val getCategories: GetCategories,
    private val setMangaCategories: SetMangaCategories,
) : SpotlightLibraryPort {

    override fun observeFavorites(): Flow<List<LibraryManga>> = getLibraryManga.subscribe()

    override suspend fun localizeManga(mangas: List<Manga>): List<Manga> {
        return networkToLocalManga(mangas, updateInfo = false)
    }

    override suspend fun setFavorite(mangaId: Long, favorite: Boolean, defaultCategoryId: Long) {
        if (!favorite) {
            updateManga.awaitUpdateFavorite(mangaId, false)
            return
        }
        val updated = updateManga.awaitUpdateFavorite(mangaId, true)
        if (!updated) return
        val categories = getCategories.await().filterNot { it.isSystemCategory }
        val targetCategories = if (defaultCategoryId > 0L && categories.any { it.id == defaultCategoryId }) {
            listOf(defaultCategoryId)
        } else {
            emptyList()
        }
        setMangaCategories.await(mangaId, targetCategories)
    }
}

internal fun statusLabel(status: Long): String? = when (status.toInt()) {
    SManga.ONGOING -> "Ongoing"
    SManga.COMPLETED, SManga.PUBLISHING_FINISHED -> "Completed"
    SManga.ON_HIATUS -> "On Hiatus"
    else -> null
}

private fun resolveSpotlightSources(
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

private fun parsePinnedSourceIds(raw: Set<String>): ImmutableSet<Long> =
    raw.mapNotNull { it.toLongOrNull() }.toImmutableSet()

/**
 * Shared Spotlight preferences and source-catalog handle used by both settings panels and [SpotlightCoordinator].
 */
internal class SpotlightSettingsController(
    scope: CoroutineScope,
    private val libraryPreferences: LibraryPreferences,
    sourceCatalog: SpotlightSourceCatalog,
) {
    val state: StateFlow<SpotlightSettingsState> = combine(
        libraryPreferences.librarySpotlightMode().changes(),
        libraryPreferences.librarySpotlightSourceId().changes(),
        libraryPreferences.librarySpotlightPinnedSources().changes().map(::parsePinnedSourceIds),
        sourceCatalog.observeSources(),
    ) { mode, sourceId, pinnedIds, snapshot ->
        SpotlightSettingsState(
            mode = mode,
            sourceId = sourceId,
            sources = snapshot.sources,
            pinnedBarSourceIds = pinnedIds,
            isSourcesInitialized = snapshot.isInitialized,
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SpotlightSettingsState(
            mode = libraryPreferences.librarySpotlightMode().get(),
            sourceId = libraryPreferences.librarySpotlightSourceId().get(),
            pinnedBarSourceIds = parsePinnedSourceIds(libraryPreferences.librarySpotlightPinnedSources().get()),
        ),
    )

    fun dispatch(action: SpotlightAction.Settings) {
        when (action) {
            is SpotlightAction.Settings.SetMode -> {
                libraryPreferences.librarySpotlightMode().set(action.mode)
            }
            is SpotlightAction.Settings.SelectSource -> {
                libraryPreferences.librarySpotlightSourceId().set(action.sourceId)
                if (libraryPreferences.librarySpotlightMode().get() != LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
                    libraryPreferences.librarySpotlightMode().set(LibrarySpotlightMode.EXTENSION_SPOTLIGHT)
                }
            }
            is SpotlightAction.Settings.TogglePinnedSource -> {
                val pref = libraryPreferences.librarySpotlightPinnedSources()
                val key = action.sourceId.toString()
                val updated = pref.get().toMutableSet().apply {
                    if (!add(key)) remove(key)
                }
                pref.set(updated)
            }
        }
    }
}

/**
 * Coordinates Library Spotlight feed discovery, ranking, caching, detail enrichment, and favorite state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SpotlightCoordinator(
    private val scope: CoroutineScope,
    private val settingsController: SpotlightSettingsController,
    private val libraryPreferences: LibraryPreferences,
    private val sourceCatalog: SpotlightSourceCatalog,
    private val libraryPort: SpotlightLibraryPort,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val todayEpochDay: () -> Long = { LocalDate.now().toEpochDay() },
) {
    private val mutableState = MutableStateFlow(SpotlightCoordinatorState())
    val state: StateFlow<SpotlightCoordinatorState> = mutableState.asStateFlow()

    private val feedCache = SpotlightFeedCache()
    private val selectedMoodFlow = MutableStateFlow<String?>(null)
    private val refreshRequestFlow = MutableStateFlow(RefreshRequest())
    private var lastConsumedRefreshToken = 0L

    private val inFlightEnrichIds = MutableStateFlow<ImmutableSet<Long>>(persistentSetOf())
    private val attemptedEnrichIds = ConcurrentHashMap.newKeySet<Long>()
    private val enrichedMangasFlow = MutableStateFlow<Map<Long, Manga>>(emptyMap())

    private val favoritesState: StateFlow<List<LibraryManga>?> = libraryPort.observeFavorites()
        .map<List<LibraryManga>, List<LibraryManga>?> { it }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

    init {
        val activeUiSlotFlow: Flow<Pair<SpotlightSlotMeta, LibrarySpotlightUiState>> =
            settingsController.state
                .map { it.mode }
                .distinctUntilChanged()
                .flatMapLatest { mode ->
                    when (mode) {
                        LibrarySpotlightMode.OFF -> {
                            flowOf(SpotlightSlotMeta() to LibrarySpotlightUiState.Hidden)
                        }
                        LibrarySpotlightMode.LIBRARY_PICKS -> observeOfflineSlot()
                        LibrarySpotlightMode.EXTENSION_SPOTLIGHT -> observeExtensionSlot()
                    }
                }

        scope.launch(ioDispatcher) {
            combine(
                combine(
                    settingsController.state,
                    libraryPreferences.librarySpotlightFeedType().changes(),
                    selectedMoodFlow,
                    ::Triple,
                ),
                combine(
                    favoritesState.map { it.orEmpty() },
                    enrichedMangasFlow,
                    inFlightEnrichIds,
                    ::Triple,
                ),
                activeUiSlotFlow,
            ) { (settings, feedType, selectedMood), (favorites, enrichedMap, enrichingIds), (slotMeta, rawUiState) ->
                val favIds = favorites.map { it.manga.id }.toImmutableSet()
                val tasteGenres = if (settings.mode == LibrarySpotlightMode.OFF) {
                    persistentListOf()
                } else {
                    computeTasteGenres(favorites, nowMs = nowMs()).toImmutableList()
                }
                val resolvedUiState = rawUiState.projectEnrichmentsAndFavorites(
                    enrichedMap = enrichedMap,
                    favoriteIds = favIds,
                )
                SpotlightCoordinatorState(
                    mode = settings.mode,
                    sourceId = slotMeta.resolvedSourceId ?: settings.sourceId,
                    feedType = feedType,
                    sources = settings.sources,
                    pinnedBarSourceIds = settings.pinnedBarSourceIds,
                    availableTasteGenres = tasteGenres,
                    selectedMoodGenre = selectedMood,
                    favoriteIds = favIds,
                    uiState = resolvedUiState,
                    enrichingMangaIds = enrichingIds,
                )
            }.collect { next ->
                mutableState.value = next
            }
        }
    }

    fun dispatch(action: SpotlightAction) {
        when (action) {
            is SpotlightAction.Settings -> {
                if (action is SpotlightAction.Settings.SelectSource) {
                    attemptedEnrichIds.clear()
                }
                settingsController.dispatch(action)
            }
            is SpotlightAction.SetFeedType -> {
                libraryPreferences.librarySpotlightFeedType().set(action.feedType)
            }
            is SpotlightAction.SetMoodGenre -> {
                selectedMoodFlow.value = action.genre?.trim()?.takeIf { it.isNotEmpty() }
            }
            SpotlightAction.Refresh -> handleRefresh()
            is SpotlightAction.EnrichManga -> handleEnrichManga(action.manga)
            is SpotlightAction.ToggleFavorite -> handleToggleFavorite(action.manga)
        }
    }

    private fun observeOfflineSlot(): Flow<Pair<SpotlightSlotMeta, LibrarySpotlightUiState>> {
        return combine(
            favoritesState.filterNotNull(),
            selectedMoodFlow,
            refreshRequestFlow.map { it.token },
        ) { favorites, selectedMood, tick ->
            val currentNowMs = nowMs()
            val data = buildOfflineSpotlight(
                favorites = favorites,
                daySeed = todayEpochDay() + tick,
                moodOverride = selectedMood,
                nowMs = currentNowMs,
            )
            val uiState = if (data != null) {
                LibrarySpotlightUiState.Ready(data)
            } else {
                LibrarySpotlightUiState.Error(
                    sourceName = "Your Library",
                    message = "No unread chapters left in your library right now.",
                )
            }
            SpotlightSlotMeta(resolvedSourceId = -1L) to uiState
        }
    }

    private fun observeExtensionSlot(): Flow<Pair<SpotlightSlotMeta, LibrarySpotlightUiState>> {
        val extensionSlotFlow = MutableStateFlow<Pair<SpotlightSlotMeta, LibrarySpotlightUiState>>(
            SpotlightSlotMeta() to LibrarySpotlightUiState.Loading("Extensions"),
        )
        return flow {
            kotlinx.coroutines.coroutineScope {
                launch {
                    combine(
                        settingsController.state.map { Triple(it.isSourcesInitialized, it.sources, it.sourceId) }
                            .distinctUntilChanged(),
                        libraryPreferences.librarySpotlightFeedType().changes().distinctUntilChanged(),
                        selectedMoodFlow,
                        refreshRequestFlow,
                    ) { (initialized, sources, configuredSourceId), feedType, selectedMood, refreshRequest ->
                        ExtensionFetchInput(
                            initialized = initialized,
                            sources = sources,
                            configuredSourceId = configuredSourceId,
                            feedType = feedType,
                            selectedMood = selectedMood,
                            refreshToken = refreshRequest.token,
                            refreshTargetSourceId = refreshRequest.targetSourceId,
                        )
                    }
                        .distinctUntilChanged()
                        .collectLatest { input ->
                            if (!input.initialized) {
                                extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = input.configuredSourceId) to
                                    LibrarySpotlightUiState.Loading("Extensions")
                                return@collectLatest
                            }

                            val activeOption = input.sources.firstOrNull { it.id == input.configuredSourceId }
                                ?: input.sources.firstOrNull()
                            if (activeOption == null) {
                                extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = -1L) to
                                    LibrarySpotlightUiState.Error(
                                        sourceName = "Extensions",
                                        message = "No enabled online extensions available.",
                                    )
                                return@collectLatest
                            }

                            val catalogueSource = sourceCatalog.getCatalogueSource(activeOption.id)
                            if (catalogueSource == null) {
                                extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = activeOption.id) to
                                    LibrarySpotlightUiState.Error(
                                        sourceName = activeOption.name,
                                        message = "Selected extension does not support browsing.",
                                    )
                                return@collectLatest
                            }

                            val favorites = favoritesState.filterNotNull().first()
                            val currentTimeMs = nowMs()
                            val query = resolveExtensionQuery(
                                source = catalogueSource,
                                requestedFeedType = input.feedType,
                                favorites = favorites,
                                moodOverride = input.selectedMood,
                                nowMs = currentTimeMs,
                            )
                            val forceRefresh = input.refreshToken != lastConsumedRefreshToken &&
                                (input.refreshTargetSourceId <= 0L || input.refreshTargetSourceId == activeOption.id)

                            val cached = if (!forceRefresh) {
                                feedCache.getFresh(query.cacheKey, currentTimeMs)
                            } else {
                                null
                            }
                            if (cached != null) {
                                extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = activeOption.id) to
                                    LibrarySpotlightUiState.Ready(cached)
                                return@collectLatest
                            }

                            val previousReady = (mutableState.value.uiState as? LibrarySpotlightUiState.Ready)?.data
                                ?: (extensionSlotFlow.value.second as? LibrarySpotlightUiState.Ready)?.data
                            extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = activeOption.id) to
                                LibrarySpotlightUiState.Loading(
                                    sourceName = activeOption.name,
                                    previous = previousReady?.takeIf { it.sourceId == activeOption.id },
                                )

                            try {
                                val data = fetchExtensionSpotlight(
                                    source = catalogueSource,
                                    query = query,
                                    favorites = favorites,
                                    nowMs = nowMs(),
                                )
                                feedCache.put(query.cacheKey, data)
                                if (forceRefresh) {
                                    lastConsumedRefreshToken = input.refreshToken
                                }
                                extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = activeOption.id) to
                                    LibrarySpotlightUiState.Ready(data)
                            } catch (e: Throwable) {
                                // Propagate only genuine outer cancellation (query switch / scope disposal).
                                // Extension-thrown CancellationException (e.g. its internal timeout) or Error
                                // must transition to Error instead of hanging in Loading or crashing the app.
                                currentCoroutineContext().ensureActive()
                                if (e is Error) {
                                    xLogE(
                                        "Spotlight failed in ${activeOption.name} (${catalogueSource.lang}, ${activeOption.id})",
                                        e,
                                    )
                                }
                                if (forceRefresh) {
                                    lastConsumedRefreshToken = input.refreshToken
                                }
                                val fallbackCache = feedCache.getFresh(query.cacheKey, nowMs())
                                extensionSlotFlow.value = SpotlightSlotMeta(resolvedSourceId = activeOption.id) to
                                    LibrarySpotlightUiState.Error(
                                        sourceName = activeOption.name,
                                        message = e.message ?: "Failed to load spotlight",
                                        cached = fallbackCache,
                                    )
                            }
                        }
                }
                extensionSlotFlow.collect { emit(it) }
            }
        }
    }

    private fun handleRefresh() {
        val current = mutableState.value
        if (current.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT && current.sourceId > 0L) {
            attemptedEnrichIds.clear()
            enrichedMangasFlow.update { existing ->
                existing.filterValues { it.source != current.sourceId }
            }
            val nextToken = refreshRequestFlow.value.token + 1L
            refreshRequestFlow.value = RefreshRequest(token = nextToken, targetSourceId = current.sourceId)
        } else {
            attemptedEnrichIds.clear()
            enrichedMangasFlow.update { emptyMap() }
            val nextToken = refreshRequestFlow.value.token + 1L
            refreshRequestFlow.value = RefreshRequest(token = nextToken, targetSourceId = -1L)
        }
    }

    private fun handleEnrichManga(manga: Manga) {
        if ((!manga.genre.isNullOrEmpty() && !manga.description.isNullOrBlank()) || manga.source <= 0L) return
        val source = sourceCatalog.getCatalogueSource(manga.source) ?: return
        if (!attemptedEnrichIds.add(manga.id)) return

        inFlightEnrichIds.update { (it + manga.id).toImmutableSet() }
        scope.launch(ioDispatcher) {
            try {
                val updated = runExtensionCatching(source, "manga enrichment") {
                    source.getMangaUpdate(
                        manga = manga.toSManga(),
                        chapters = emptyList(),
                        fetchDetails = true,
                        fetchChapters = false,
                    ).manga
                } ?: return@launch

                val enriched = manga.copyFrom(updated)
                feedCache.updateItem(source.id, enriched)
                enrichedMangasFlow.update { it + (enriched.id to enriched) }
            } finally {
                inFlightEnrichIds.update { (it - manga.id).toImmutableSet() }
            }
        }
    }

    private fun handleToggleFavorite(manga: Manga) {
        scope.launch(ioDispatcher) {
            val currentlyFav = manga.id in mutableState.value.favoriteIds
            val defaultCatId = libraryPreferences.defaultCategory().get().toLong()
            libraryPort.setFavorite(
                mangaId = manga.id,
                favorite = !currentlyFav,
                defaultCategoryId = defaultCatId,
            )
        }
    }

    private fun resolveExtensionQuery(
        source: CatalogueSource,
        requestedFeedType: LibrarySpotlightFeedType,
        favorites: List<LibraryManga>,
        moodOverride: String?,
        nowMs: Long,
    ): ResolvedExtensionQuery {
        val usesLatest = requestedFeedType == LibrarySpotlightFeedType.LATEST && source.supportsLatest
        if (usesLatest) {
            return ResolvedExtensionQuery(
                cacheKey = ExtensionCacheKey(source.id, LibrarySpotlightFeedType.LATEST, ""),
                usesLatest = true,
                effectiveGenres = emptyList(),
            )
        }
        val normalizedMood = moodOverride?.trim()?.takeIf { it.isNotEmpty() }
        val topGenres = computeTasteGenres(favorites, nowMs = nowMs)
        val effectiveGenres = if (normalizedMood != null) listOf(normalizedMood) else topGenres
        val keyGenre = effectiveGenres.firstOrNull()?.lowercase().orEmpty()
        return ResolvedExtensionQuery(
            cacheKey = ExtensionCacheKey(source.id, LibrarySpotlightFeedType.TASTE_POPULAR, keyGenre),
            usesLatest = false,
            effectiveGenres = effectiveGenres,
        )
    }

    private suspend fun fetchExtensionSpotlight(
        source: CatalogueSource,
        query: ResolvedExtensionQuery,
        favorites: List<LibraryManga>,
        nowMs: Long,
    ): LibrarySpotlightData = withContext(ioDispatcher) {
        var matchedGenre: String? = null
        val rawMangas = if (query.usesLatest) {
            source.getLatestUpdates(1).mangas
        } else {
            val filters = source.getFilterListOrEmpty()
            matchedGenre = applyTasteGenreFilter(filters, query.effectiveGenres)

            val genreResults = if (matchedGenre != null) {
                runExtensionCatching(source, "genre search") {
                    source.getSearchManga(1, "", filters).mangas
                }.orEmpty()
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
            libraryPort.localizeManga(domainMangas)
        } else {
            emptyList()
        }

        val favoriteIds = favorites.map { it.manga.id }.toSet()
        val heroPool = localMangas.take(HERO_COUNT)
        val heroes = heroPool.mapIndexed { idx, manga ->
            val rankPrefix = "#${idx + 1}"
            val badge = when {
                query.usesLatest -> "$rankPrefix LATEST"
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
                SpotlightMangaItem(
                    manga = manga,
                    badgeText = "",
                    subLabel = matchedGenre ?: statusLabel(manga.status) ?: "#${heroPool.size + idx + 1} Pick",
                )
            }
            .toImmutableList()

        LibrarySpotlightData(
            mode = LibrarySpotlightMode.EXTENSION_SPOTLIGHT,
            sourceId = source.id,
            sourceName = source.name,
            matchedGenre = matchedGenre,
            shelfTitle = when {
                query.usesLatest -> "Latest on ${source.name}"
                matchedGenre != null -> "Best Picks · $matchedGenre"
                else -> "Popular on ${source.name}"
            },
            heroes = heroes,
            picks = picks,
            isTasteMatched = matchedGenre != null,
            fetchedAtMs = nowMs,
        )
    }

    /**
     * Runs an optional extension [block], propagating genuine coroutine cancellation while logging any
     * extension [Error] before returning `null` so a faulty extension degrades instead of crashing.
     */
    private suspend fun <T> runExtensionCatching(
        source: CatalogueSource,
        action: String,
        block: suspend () -> T,
    ): T? = try {
        block()
    } catch (e: Throwable) {
        currentCoroutineContext().ensureActive()
        if (e is Error) {
            xLogE("Spotlight $action failed in ${source.name} (${source.lang}, ${source.id})", e)
        }
        null
    }

    private fun LibrarySpotlightUiState.projectEnrichmentsAndFavorites(
        enrichedMap: Map<Long, Manga>,
        favoriteIds: Set<Long>,
    ): LibrarySpotlightUiState {
        return when (this) {
            LibrarySpotlightUiState.Hidden -> this
            is LibrarySpotlightUiState.Ready -> copy(
                data = data.applyEnrichmentsAndFavorites(enrichedMap, favoriteIds),
            )
            is LibrarySpotlightUiState.Loading -> copy(
                previous = previous?.applyEnrichmentsAndFavorites(enrichedMap, favoriteIds),
            )
            is LibrarySpotlightUiState.Error -> copy(
                cached = cached?.applyEnrichmentsAndFavorites(enrichedMap, favoriteIds),
            )
        }
    }

    private fun LibrarySpotlightData.applyEnrichmentsAndFavorites(
        enrichedMap: Map<Long, Manga>,
        favoriteIds: Set<Long>,
    ): LibrarySpotlightData {
        var result = this
        if (enrichedMap.isNotEmpty()) {
            val idsInData = buildSet {
                heroes.forEach { add(it.manga.id) }
                picks.forEach { add(it.manga.id) }
            }
            for (id in idsInData) {
                val enriched = enrichedMap[id] ?: continue
                result = applyItemDetails(result, enriched)
            }
        }
        if (result.mode == LibrarySpotlightMode.EXTENSION_SPOTLIGHT) {
            val projectedPicks = result.picks.map { pick ->
                val expectedBadge = if (pick.manga.id in favoriteIds) "SAVED" else ""
                if (pick.badgeText != expectedBadge) pick.copy(badgeText = expectedBadge) else pick
            }.toImmutableList()
            if (projectedPicks != result.picks) {
                result = result.copy(picks = projectedPicks)
            }
        }
        return result
    }

    private data class ExtensionCacheKey(
        val sourceId: Long,
        val feedType: LibrarySpotlightFeedType,
        val genreKey: String,
    )

    private data class ResolvedExtensionQuery(
        val cacheKey: ExtensionCacheKey,
        val usesLatest: Boolean,
        val effectiveGenres: List<String>,
    )

    private data class ExtensionFetchInput(
        val initialized: Boolean,
        val sources: ImmutableList<SpotlightSourceOption>,
        val configuredSourceId: Long,
        val feedType: LibrarySpotlightFeedType,
        val selectedMood: String?,
        val refreshToken: Long,
        val refreshTargetSourceId: Long,
    )

    private data class RefreshRequest(
        val token: Long = 0L,
        val targetSourceId: Long = -1L,
    )

    private data class SpotlightSlotMeta(
        val resolvedSourceId: Long? = null,
    )

    private class SpotlightFeedCache {
        private val entries = ConcurrentHashMap<ExtensionCacheKey, LibrarySpotlightData>()

        fun getFresh(key: ExtensionCacheKey, nowMs: Long): LibrarySpotlightData? {
            return entries[key]?.takeIf { nowMs - it.fetchedAtMs <= SPOTLIGHT_CACHE_TTL_MS }
        }

        fun put(key: ExtensionCacheKey, data: LibrarySpotlightData) {
            entries[key] = data
        }

        fun updateItem(sourceId: Long, enriched: Manga) {
            entries.entries.forEach { (key, data) ->
                if (key.sourceId == sourceId) {
                    val updated = applyItemDetails(data, enriched)
                    if (updated !== data) {
                        entries[key] = updated
                    }
                }
            }
        }
    }
}

private fun computeTasteGenres(
    favorites: List<LibraryManga>,
    nowMs: Long,
    limit: Int = MAX_TASTE_GENRES,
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

private fun buildOfflineSpotlight(
    favorites: List<LibraryManga>,
    daySeed: Long,
    moodOverride: String?,
    nowMs: Long,
): LibrarySpotlightData? {
    val unreadPool = favorites.filter { it.unreadCount > 0L }
    if (unreadPool.isEmpty()) return null

    val baseTopGenres = computeTasteGenres(favorites, nowMs = nowMs)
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
        fetchedAtMs = nowMs,
    )
}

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

private fun applyTasteGenreFilter(
    filters: FilterList,
    targetGenres: List<String>,
): String? {
    if (targetGenres.isEmpty() || filters.isEmpty()) return null
    val leaves = flattenFilters(filters)

    val matched = targetGenres.firstOrNull { tryApplyGenreTarget(leaves, it, allowPartial = false) }
        ?: targetGenres.firstOrNull { tryApplyGenreTarget(leaves, it, allowPartial = true) }

    if (matched != null) {
        preferPopularSort(leaves)
    }
    return matched
}

private fun applyItemDetails(data: LibrarySpotlightData, enriched: Manga): LibrarySpotlightData {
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
