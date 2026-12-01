package eu.kanade.presentation.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.kanade.presentation.library.components.SpotlightModeAndSourceControls
import eu.kanade.presentation.library.components.SpotlightSourcePickerDialog
import eu.kanade.tachiyomi.ui.library.observeSpotlightSources
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

@Composable
internal fun LibrarySpotlightSettingsSection(
    libraryPreferences: LibraryPreferences,
) {
    val spotlightMode by libraryPreferences.librarySpotlightMode().collectPrefAsState()
    val selectedSourceId by libraryPreferences.librarySpotlightSourceId().collectPrefAsState()
    val rawPinnedBarIds by libraryPreferences.librarySpotlightPinnedSources().collectPrefAsState()
    val pinnedBarIds = remember(rawPinnedBarIds) {
        rawPinnedBarIds.mapNotNull { it.toLongOrNull() }.toSet()
    }
    val sources by remember {
        observeSpotlightSources(Injekt.get(), Injekt.get())
    }.collectAsState(initial = persistentListOf())
    var showSourcePicker by remember { mutableStateOf(false) }

    val toggleBarPin: (Long) -> Unit = remember(libraryPreferences) {
        { sourceId ->
            val pref = libraryPreferences.librarySpotlightPinnedSources()
            val key = sourceId.toString()
            val updated = pref.get().toMutableSet().apply {
                if (!add(key)) remove(key)
            }
            pref.set(updated)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        HeadingItem("Library Spotlight")

        SpotlightModeAndSourceControls(
            spotlightMode = spotlightMode,
            sources = sources,
            selectedSourceId = selectedSourceId,
            pinnedBarSourceIds = pinnedBarIds,
            onSelectMode = { mode -> libraryPreferences.librarySpotlightMode().set(mode) },
            onSelectSource = { id -> libraryPreferences.librarySpotlightSourceId().set(id) },
            onOpenFullPicker = { showSourcePicker = true },
            modifier = Modifier.padding(
                start = SettingsItemsPaddings.Horizontal,
                end = SettingsItemsPaddings.Horizontal,
                bottom = SettingsItemsPaddings.Vertical,
            ),
        )
    }

    if (showSourcePicker && sources.isNotEmpty()) {
        SpotlightSourcePickerDialog(
            sources = sources,
            selectedSourceId = selectedSourceId,
            pinnedBarSourceIds = pinnedBarIds,
            onToggleBarSource = toggleBarPin,
            onSelectSource = { id ->
                libraryPreferences.librarySpotlightSourceId().set(id)
                showSourcePicker = false
            },
            onDismiss = { showSourcePicker = false },
        )
    }
}
