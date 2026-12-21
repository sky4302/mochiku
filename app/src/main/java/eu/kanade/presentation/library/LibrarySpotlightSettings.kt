package eu.kanade.presentation.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.kanade.presentation.library.components.SpotlightModeAndSourceControls
import eu.kanade.presentation.library.components.SpotlightSourcePickerDialog
import eu.kanade.tachiyomi.ui.library.SpotlightAction
import eu.kanade.tachiyomi.ui.library.SpotlightSettingsState
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SettingsItemsPaddings

@Composable
internal fun LibrarySpotlightSettingsSection(
    settings: SpotlightSettingsState,
    onAction: (SpotlightAction.Settings) -> Unit,
) {
    var showSourcePicker by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        HeadingItem("Library Spotlight")

        SpotlightModeAndSourceControls(
            spotlightMode = settings.mode,
            sources = settings.sources,
            selectedSourceId = settings.sourceId,
            pinnedBarSourceIds = settings.pinnedBarSourceIds,
            onSelectMode = { mode -> onAction(SpotlightAction.Settings.SetMode(mode)) },
            onSelectSource = { id -> onAction(SpotlightAction.Settings.SelectSource(id)) },
            onOpenFullPicker = { showSourcePicker = true },
            modifier = Modifier.padding(
                start = SettingsItemsPaddings.Horizontal,
                end = SettingsItemsPaddings.Horizontal,
                bottom = SettingsItemsPaddings.Vertical,
            ),
        )
    }

    if (showSourcePicker && settings.sources.isNotEmpty()) {
        SpotlightSourcePickerDialog(
            sources = settings.sources,
            selectedSourceId = settings.sourceId,
            pinnedBarSourceIds = settings.pinnedBarSourceIds,
            onToggleBarSource = { id -> onAction(SpotlightAction.Settings.TogglePinnedSource(id)) },
            onSelectSource = { id ->
                onAction(SpotlightAction.Settings.SelectSource(id))
                showSourcePicker = false
            },
            onDismiss = { showSourcePicker = false },
        )
    }
}
