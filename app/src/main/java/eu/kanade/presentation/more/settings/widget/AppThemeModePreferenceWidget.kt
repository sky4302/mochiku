package eu.kanade.presentation.more.settings.widget

// KMK -->
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import eu.kanade.domain.ui.model.LocalTimeWindow
import eu.kanade.domain.ui.model.ThemeMode
import tachiyomi.core.common.preference.Preference
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val options = mapOf(
    ThemeMode.SYSTEM to MR.strings.theme_system,
    ThemeMode.LIGHT to MR.strings.theme_light,
    ThemeMode.DARK to MR.strings.theme_dark,
    ThemeMode.SCHEDULED to KMR.strings.theme_scheduled,
)

@Composable
internal fun AppThemeModePreferenceWidget(
    value: ThemeMode,
    lightHours: Preference<LocalTimeWindow>,
    onItemClick: (ThemeMode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    BasePreferenceWidget(
        subcomponent = {
            Box(modifier = Modifier.padding(horizontal = PrefsHorizontalPadding)) {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(options.getValue(value)), modifier = Modifier.weight(1f))
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { (mode, label) ->
                        DropdownMenuItem(
                            modifier = Modifier.semantics { selected = value == mode },
                            text = { Text(stringResource(label)) },
                            leadingIcon = { RadioButton(selected = value == mode, onClick = null) },
                            onClick = {
                                expanded = false
                                onItemClick(mode)
                            },
                        )
                    }
                }
            }
            if (value == ThemeMode.SCHEDULED) {
                val window by lightHours.collectAsState()
                ThemeSchedule(window, lightHours::set)
            }
        },
    )
}

@Composable
private fun ThemeSchedule(window: LocalTimeWindow, onSave: (LocalTimeWindow) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val use24Hour = DateFormat.is24HourFormat(context)
    val formatter = remember(locale, use24Hour) {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (use24Hour) "Hm" else "hm")
        DateTimeFormatter.ofPattern(pattern, locale)
    }
    val dark = isSystemInDarkTheme()
    var editing by remember { mutableStateOf<ThemeMode?>(null) }
    var invalid by remember(window) { mutableStateOf(false) }
    val padding = Modifier.padding(horizontal = PrefsHorizontalPadding)
    Text(
        text = if (dark) {
            stringResource(KMR.strings.theme_dark_until, window.start.format(formatter))
        } else {
            stringResource(KMR.strings.theme_light_until, window.end.format(formatter))
        },
        modifier = padding,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(modifier = padding.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { editing = ThemeMode.LIGHT }, modifier = Modifier.weight(1f)) {
            Text(stringResource(KMR.strings.theme_light_at, window.start.format(formatter)))
        }
        TextButton(onClick = { editing = ThemeMode.DARK }, modifier = Modifier.weight(1f)) {
            Text(stringResource(KMR.strings.theme_dark_at, window.end.format(formatter)))
        }
    }
    if (invalid) {
        Text(
            stringResource(KMR.strings.theme_times_must_differ),
            modifier = padding,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    val mode = editing ?: return
    DisposableEffect(context, mode, window, use24Hour) {
        val light = mode == ThemeMode.LIGHT
        val current = if (light) window.start else window.end
        val dialog = TimePickerDialog(
            context,
            { _, hour, minute ->
                val picked = LocalTime.of(hour, minute)
                val start = if (light) picked else window.start
                val end = if (light) window.end else picked
                invalid = start == end
                if (!invalid) onSave(LocalTimeWindow(start, end))
            },
            current.hour,
            current.minute,
            use24Hour,
        )
        dialog.setOnDismissListener { editing = null }
        dialog.show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
// KMK <--
