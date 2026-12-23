package eu.kanade.presentation.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.util.system.toast
import exh.log.xLogE
import kotlinx.coroutines.CompletableDeferred
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
internal enum class Studio(
    val title: StringResource,
    val save: StringResource,
    val share: StringResource,
    val saved: StringResource,
    val failed: StringResource,
) {
    Print(
        KMR.strings.print_studio_title,
        KMR.strings.print_save_png,
        KMR.strings.print_share,
        KMR.strings.print_saved_gallery,
        KMR.strings.print_export_failed,
    ),
    Grid(
        KMR.strings.grid_studio_title,
        KMR.strings.grid_save_png,
        KMR.strings.grid_share,
        KMR.strings.grid_saved_gallery,
        KMR.strings.grid_export_failed,
    ),
    Recap(
        KMR.strings.recap_share_title,
        KMR.strings.recap_save_png,
        KMR.strings.action_share_recap,
        KMR.strings.recap_saved_gallery,
        KMR.strings.recap_share_failed,
    ),
}

@Composable
private fun rememberExportSession(
    studio: Studio,
    preview: ExportSnapshot?,
    capture: suspend (ExportSnapshot) -> Bitmap,
): ExportSession<Bitmap> {
    val scope = rememberCoroutineScope()
    val currentPreview by rememberUpdatedState(preview)
    val currentCapture by rememberUpdatedState(capture)
    val context = LocalContext.current
    var pending by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.complete(granted)
    }
    return remember(context, launcher, studio, scope) {
        val requestWriteAccess: suspend () -> Boolean = {
            val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            ) {
                true
            } else {
                val result = CompletableDeferred<Boolean>()
                pending = result
                try {
                    launcher.launch(permission)
                    result.await()
                } finally {
                    pending = null
                }
            }
        }
        ExportSession(
            scope = scope,
            preview = { currentPreview },
            requestWriteAccess = requestWriteAccess,
            capture = { currentCapture(it) },
            output = AndroidExportOutput(context) { context.toast(studio.saved) },
            // KMK -->
            deferThemeChanges = {
                (context.applicationContext as eu.kanade.tachiyomi.App).themeController.deferScheduledChanges()
            },
            // KMK <--
            onFailure = { error ->
                studio.xLogE("Failed to export $studio", error)
                context.toast(studio.failed)
            },
        )
    }
}

@Composable
internal fun StudioScaffold(
    studio: Studio,
    onDismissRequest: () -> Unit,
    preview: ExportSnapshot?,
    capture: suspend (ExportSnapshot) -> Bitmap,
    headerActions: @Composable () -> Unit,
    controls: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(busy: Boolean) -> Unit,
) {
    val session = rememberExportSession(studio, preview, capture)
    val colors = MaterialTheme.colorScheme
    val actions: @Composable () -> Unit = { StudioActions(studio, session) }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background,
            contentColor = colors.onBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = if (controls == null) 16.dp else 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(MR.strings.action_close))
                    }
                    Text(
                        text = stringResource(studio.title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    headerActions()
                    if (controls != null) {
                        Button(
                            onClick = session::save,
                            enabled = session.enabled,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Text(
                                text = stringResource(MR.strings.action_save),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                content(session.active != null)
                if (controls == null) {
                    actions()
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceContainerLow,
                        border = mochikuCardBorderStroke(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            controls()
                            actions()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioTabs(labels: List<String>, active: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = active == index
            Surface(
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = if (selected) colors.surfaceContainerHigh else Color.Transparent,
                border = if (selected) mochikuCardBorderStroke() else null,
            ) {
                Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioActions(
    studio: Studio,
    session: ExportSession<Bitmap>,
) {
    val recap = studio == Studio.Recap
    val height = if (recap) 44.dp else 42.dp
    val active = session.active
    val enabled = session.enabled
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (recap) 10.dp else 8.dp),
    ) {
        OutlinedButton(
            onClick = session::save,
            enabled = enabled,
            modifier = Modifier.weight(1f).height(height),
            shape = RoundedCornerShape(12.dp),
            contentPadding = if (recap) PaddingValues(horizontal = 10.dp) else ButtonDefaults.ContentPadding,
        ) {
            if (active == ExportAction.Save) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(stringResource(studio.save), maxLines = 1, softWrap = false)
        }
        Button(
            onClick = session::share,
            enabled = enabled,
            modifier = Modifier.weight(if (recap) 1.25f else 1.2f).height(height),
            shape = RoundedCornerShape(12.dp),
        ) {
            if (active == ExportAction.Share) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    Icons.Outlined.Share,
                    contentDescription = null,
                    modifier = Modifier.size(if (recap) 18.dp else 16.dp),
                )
            }
            Spacer(Modifier.width(if (recap) 8.dp else 6.dp))
            Text(
                text = stringResource(if (recap && !enabled && active == null) KMR.strings.recap_share_loading_images else studio.share),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
// KMK <--
