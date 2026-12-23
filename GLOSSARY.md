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

## Continue Reading

### `ContinueReadingSession`
The single deepened `:domain` module coordinating Continue Reading and re-read session state (`tachiyomi.domain.history.interactor.ContinueReadingSession`).
- **Interface:** `subscribe(): Flow<ContinueReadingItem?>`, `recordProgress(event: ProgressEvent)`, and `invalidateAfter(scope: Invalidation, mutation: suspend () -> T)`.
- **Owns:** Target chapter resolution across reading history and upcoming chapters, private re-read state encoding/parsing (`pref_continue_reading_reread_state`), `UnreadRead` vs `Reread` state transitions under a mutex, and pre/post history-reset reconciliation invoked by `RemoveHistory`.
- **Replaces:** `GetContinueReading`, serialized re-read helpers on `HistoryPreferences`, and inline re-read branching in `ReaderViewModel`.
- **Peers:** `ContinueReadingBarScreenModel` (`:app`) adapts `ContinueReadingSession.subscribe()` to `UiPreferences.showContinueReadingBar()`, `ContinueReadingBarState`, and session swipe dismissal.

## Creative exports

### `ExportSession`
One session per open studio. Its interface exposes `save()`, `share()`, `active`, and `enabled`. It accepts a single action through permission, capture, and delivery. Only Save requests legacy write access. Denial, failure, and cancellation release the session for retry.

### `ExportSnapshot`
An immutable preview revision with the target dimensions, Pictures folder, and filename prefixes. Each editor supplies a new revision when its visible inputs change and no revision while unavailable. The session discards stale captures, including changes to privacy settings, even when the filename stays the same.

### `ExportCovers`
Tracks visible cover requests in Manga Grid and the Top Five share card. Each request settles on success, failure, or disposal. A late result from a replaced cover cannot mark its replacement ready.

### `PanelArtwork`
Keeps the decoded Panel Print preview separate from the temporary high-resolution artwork. A capture releases its temporary artwork even when cancelled, revealing the latest preview.

### `ExportOutput`
The PNG delivery seam. `AndroidExportOutput` saves through ImageSaver or shares a cached PNG. The in-memory gallery adapter records the resulting names and artwork in session tests.

### `StudioScaffold`
Shared Compose dialog, header, action buttons, and controls for Panel Print, Manga Grid, and Recap. Each editor owns its preview and readiness. Panel Print overlays temporary high-resolution artwork during capture so the latest preview survives cancellation.

## Reader passport

### `ReaderPassport`
The More and Stats screen models each own their selected recap. `recap()` selects Month by default, `recap(RecapRangeMode.YEAR)` selects Year, and `retry()` reloads the current selection. Its `page` distinguishes loading, failure, and a ready snapshot, including a successful empty period. Only the latest selection can publish a reading. The `PassportReadingSource` adapters supply history for a half-open local calendar interval, library metadata, and lifetime reading time.

### `PassportSnapshot`
A ready reading with a captured local date, profile, immutable `RankProgress` (evaluated via `RankLadder` with separate monthly and annual chapter-only thresholds from `Unranked` and `E` through `EX`), immutable `ReaderStyleResult?` (evaluated via `ReaderStylePolicy` alongside `ReadingTimePersona`), and unlocked stamps (`12` milestones total). Profile edits and stamp updates can issue a new snapshot from the same reading. Story, verification and nested sharing retain the snapshot they opened. Rank is independent of the monthly (`10`) and annual (`100`) progress targets. Top-series rankings deduplicate same-title migrated/duplicate entries while keeping raw period chapter counts intact. The selected period determines the barcode, calendar progress, rank progression, reading style, and labels.

### `PassportShare` and `PassportReceipt`
`PassportSnapshot.share(privacy)` supplies only the values allowed on all seven share cards (`Top 5`, `Tempo`, `Receipt`, `Reader ID`, `Barcode`, `Stamps`, and `Otaku Rank`). Hidden shares mask the name, avatar, card number, barcode, series, authors and artwork. The joined date, aggregate rank progress, reading style, and earned stamps remain visible. Story displays full receipt rows. Stats and Share use compact rows with the same totals. `ExportSession` continues to own capture and delivery.

### `MochikuProfileStore`
Shared local identity in `mochiku_profile_prefs`. A `ProfileDraft` holds uncommitted name and photo choices. Saving imports the selected photo through `ProfilePhotos` before replacing the stored identity. Dismissing a draft has no storage effects.

## Capsule controls

### `FrostedCapsule`
Home navigation and Continue Reading share the frosted surface and its tinted fallback. Home supplies the Haze source. Continue Reading owns its swipe dismissal, manga click and resume action.

### `SpringCapsuleSelector`
A drag previews a logical tab through immutable `CapsuleMotion` snapshots. The selector mirrors input and highlight bounds for right-to-left layouts. A change in tab order, width or direction cancels the preview. Navigation accepts a drag back to the selected tab for reselect. Text tabs suppress that release. Both accept direct taps.

## Scheduled appearance

### `AppThemeController`
Applies the selected System, Light or Dark mode, or resolves Scheduled from the current local time. A `LocalTimeWindow` includes the light start and excludes the dark start, including across midnight. The default light window is 07:00 to 19:00. Scheduled switches wait until readers and exports finish, then use the current clock. An explicit manual mode takes effect immediately.

## Reading reminders

### `ReadingReminderSession`
Owns the optional One Last Chapter bedtime reminder per reader session (`eu.kanade.tachiyomi.ui.reader.ReadingReminderSession`), backed by pure `BedtimePolicy` and `LocalTimeWindow` calculations. Tracks the active night window across midnight (`23:30` to `06:00` by default), one-time early reminder capsule, late-entry detection, snooze expiry (`15` min), one-per-night chapter grace (`15` min cap), dialog deferral, and auto-scroll/Webtoon pause state. Persists non-identifying night flags through `ReaderPreferences` while keeping incognito decisions strictly in memory.
