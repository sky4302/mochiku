# Mochiku Architecture Glossary

Canonical domain and module names established across architectural deepening work in this repository.

## Library Spotlight

### `SpotlightCoordinator`
The single deepened module governing Library Spotlight (`eu.kanade.tachiyomi.ui.library.SpotlightCoordinator`).
- **Interface:** `state: StateFlow<SpotlightCoordinatorState>` and `dispatch(action: SpotlightAction)`.
- **Owns:** Library taste-genre ranking, offline unread pick curation, extension genre filter matching, instance-scoped extension feed caching (`SpotlightFeedCache`), de-duplicated item detail enrichment, favorite toggling via default category lookup, and single-writer projection of live favorite badges into UI state.
- **Replaces:** The retired `LibrarySpotlightEngine` global object cache, `LibrarySpotlightController`, and all Library ScreenModel pass-through forwarding methods.

### `SpotlightSettingsController`
The focused settings module shared between `SpotlightCoordinator` and Library settings dialogs (`eu.kanade.tachiyomi.ui.library.SpotlightSettingsController`).
- **Interface:** `state: StateFlow<SpotlightSettingsState>` and `dispatch(action: SpotlightAction.Settings)`.
- **Owns:** Observing initialized visible online sources ordered by pinned state, parsing and mutating pinned quick-bar source IDs, mode switching, and upgrading mode when an extension source is chosen.

### `SpotlightSourceCatalog`
The multi-adapter port abstracting extension discovery and catalog resolution across `SourceManager` / `SourcePreferences` in production (`KomikkuSpotlightSourceCatalog`) and in-memory test catalogs (`FakeSpotlightSourceCatalog`).

### `SpotlightLibraryPort`
The multi-adapter port consolidating `GetLibraryManga`, `NetworkToLocalManga`, `UpdateManga`, `GetCategories`, and `SetMangaCategories` for `SpotlightCoordinator` (`KomikkuSpotlightLibraryPort` in production, `FakeSpotlightLibraryPort` in JVM tests).
