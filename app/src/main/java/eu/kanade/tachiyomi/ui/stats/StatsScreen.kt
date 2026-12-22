package eu.kanade.tachiyomi.ui.stats

// KMK -->
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.stats.StatsScreenContent
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.components.PassportStampSlamOverlay
import eu.kanade.presentation.util.Screen
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
// KMK <--

class StatsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        val screenModel = rememberScreenModel { StatsScreenModel() }
        val state by screenModel.state.collectAsState()
        // KMK -->
        LaunchedEffect(screenModel) { screenModel.passport.recap(screenModel.passport.page.value.range) }
        // KMK <--

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.label_stats),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                    // SY -->
                    actions = {
                        val allRead by screenModel.allRead.collectAsState()
                        AppBarActions(
                            persistentListOf(
                                AppBar.OverflowAction(
                                    title = if (allRead) {
                                        stringResource(SYMR.strings.ignore_non_library_entries)
                                    } else {
                                        stringResource(SYMR.strings.include_all_read_entries)
                                    },
                                    onClick = screenModel::toggleReadManga,
                                ),
                            ),
                        )
                    },
                    // SY <--
                )
            },
        ) { paddingValues ->
            if (state is StatsScreenState.Loading) {
                LoadingScreen()
                return@Scaffold
            }

            val successState = state as? StatsScreenState.Success ?: return@Scaffold
            StatsScreenContent(
                state = successState,
                paddingValues = paddingValues,
                // KMK -->
                passport = screenModel.passport,
                loadGridLibrary = screenModel::loadGridLibrary,
                // KMK <--
            )

            // KMK -->
            val unseenUnlockedStamp = successState.passportStamps.firstOrNull {
                it.isUnlocked && !it.isSeen
            }
            if (unseenUnlockedStamp != null) {
                PassportStampSlamOverlay(
                    state = unseenUnlockedStamp,
                    onDismiss = { screenModel.markStampSeen(unseenUnlockedStamp.stamp.id) },
                )
            }
            // KMK <--
        }
    }
}
