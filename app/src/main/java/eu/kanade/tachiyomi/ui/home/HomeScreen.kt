package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabNavigator
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import eu.kanade.core.preference.asState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.home.ContinueReadingBar
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.library.LibraryTab
import eu.kanade.tachiyomi.ui.libraryUpdateError.LibraryUpdateErrorScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.domain.history.model.ContinueReadingItem
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.LocalBottomBarPadding
import tachiyomi.presentation.core.components.material.NavigationBar
import tachiyomi.presentation.core.components.material.NavigationRail
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.roundToInt

object HomeScreen : Screen() {
    @Suppress("unused")
    private fun readResolve(): Any = HomeScreen

    private val librarySearchEvent = Channel<String>()
    private val openTabEvent = Channel<Tab>()
    private val showBottomNavEvent = Channel<Boolean>()

    @Suppress("ConstPropertyName")
    private const val TabFadeDuration = 200

    @Suppress("ConstPropertyName")
    private const val TabNavigatorKey = "HomeTabs"

    private val TABS = listOf(
        LibraryTab,
        UpdatesTab,
        HistoryTab,
        BrowseTab,
        MoreTab,
    )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        // KMK -->
        val context = LocalContext.current
        val continueReadingScreenModel = rememberScreenModel { ContinueReadingBarScreenModel() }
        val continueReadingState by continueReadingScreenModel.state.collectAsState()
        // KMK <--

        // SY -->
        val scope = rememberCoroutineScope()
        val alwaysShowLabel by remember {
            Injekt.get<UiPreferences>().bottomBarLabels().asState(scope)
        }
        // SY <--

        TabNavigator(
            tab = LibraryTab,
            key = TabNavigatorKey,
        ) { tabNavigator ->
            val hazeState = remember { HazeState() }
            // Provide usable navigator to content screen
            CompositionLocalProvider(LocalNavigator provides navigator) {
                Scaffold(
                    startBar = {
                        if (isTabletUi()) {
                            NavigationRail {
                                TABS
                                    // SY -->
                                    .fastFilter { it.isEnabled() }
                                    // SY <--
                                    .fastForEach {
                                        NavigationRailItem(it/* SY --> */, alwaysShowLabel/* SY <-- */)
                                    }
                            }
                        }
                    },
                    bottomBar = {
                        // KMK -->
                        val showContinueReading = tabNavigator.current::class != HistoryTab::class &&
                            tabNavigator.current::class != MoreTab::class
                        val onOpenContinueManga: (ContinueReadingItem) -> Unit = { item ->
                            navigator.push(MangaScreen(item.mangaId))
                        }
                        val onResumeContinueChapter: (ContinueReadingItem) -> Unit = { item ->
                            context.startActivity(
                                ReaderActivity.newIntent(
                                    context = context,
                                    mangaId = item.mangaId,
                                    chapterId = item.chapter.id,
                                    page = item.resumePage,
                                ),
                            )
                        }
                        // KMK <--
                        if (!isTabletUi()) {
                            val bottomNavVisible by produceState(initialValue = true) {
                                showBottomNavEvent.receiveAsFlow().collectLatest { value = it }
                            }
                            AnimatedVisibility(
                                visible = bottomNavVisible,
                                enter = expandVertically(),
                                exit = shrinkVertically(),
                            ) {
                                val enabledTabs = TABS.fastFilter { it.isEnabled() }
                                val selectedIndex = enabledTabs.indexOfFirst { it::class == tabNavigator.current::class }
                                Column {
                                    // KMK -->
                                    ContinueReadingBar(
                                        state = continueReadingState,
                                        visible = showContinueReading,
                                        onBarClick = onOpenContinueManga,
                                        onResumeClick = onResumeContinueChapter,
                                        onDismiss = continueReadingScreenModel::dismiss,
                                        modifier = Modifier.windowInsetsPadding(
                                            WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal),
                                        ),
                                        hazeState = hazeState,
                                    )
                                    // KMK <--
                                    MochikuCapsuleBottomBar(
                                        tabs = enabledTabs,
                                        selectedIndex = selectedIndex,
                                        onTabSelected = { tab ->
                                            if (tabNavigator.current::class != tab::class) {
                                                tabNavigator.current = tab
                                            } else {
                                                scope.launch { tab.onReselect(navigator) }
                                            }
                                        },
                                        hazeState = hazeState,
                                    )
                                }
                            }
                        } else {
                            // KMK -->
                            ContinueReadingBar(
                                state = continueReadingState,
                                visible = showContinueReading,
                                onBarClick = onOpenContinueManga,
                                onResumeClick = onResumeContinueChapter,
                                onDismiss = continueReadingScreenModel::dismiss,
                                modifier = Modifier
                                    .windowInsetsPadding(
                                        WindowInsets.navigationBars.only(
                                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                                        ),
                                    )
                                    .padding(bottom = 8.dp),
                                hazeState = hazeState,
                            )
                            // KMK <--
                        }
                    },
                    contentWindowInsets = WindowInsets(0),
                ) { contentPadding ->
                    val bottomDockPadding = contentPadding.calculateBottomPadding()
                    CompositionLocalProvider(LocalBottomBarPadding provides bottomDockPadding) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = contentPadding.calculateTopPadding(),
                                    start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                                    end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
                                )
                                .hazeSource(state = hazeState),
                        ) {
                            AnimatedContent(
                                targetState = tabNavigator.current,
                                transitionSpec = {
                                    materialFadeThroughIn(initialScale = 1f, durationMillis = TabFadeDuration) togetherWith
                                        materialFadeThroughOut(durationMillis = TabFadeDuration)
                                },
                                label = "tabContent",
                                contentKey = { it.key },
                            ) {
                                tabNavigator.saveableState(key = "currentTab", it) {
                                    it.Content()
                                }
                            }
                        }
                    }
                }
            }

            val goToLibraryTab = { tabNavigator.current = LibraryTab }

            BackHandler(enabled = tabNavigator.current != LibraryTab, onBack = goToLibraryTab)

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        goToLibraryTab()
                        LibraryTab.search(it)
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest {
                        tabNavigator.current = when (it) {
                            is Tab.Library -> LibraryTab
                            Tab.Updates -> UpdatesTab
                            Tab.History -> HistoryTab
                            is Tab.Browse -> {
                                if (it.toExtensions) {
                                    BrowseTab.showExtension()
                                }
                                BrowseTab
                            }
                            is Tab.More -> MoreTab
                        }

                        if (it is Tab.Library && it.mangaIdToOpen != null) {
                            navigator.push(MangaScreen(it.mangaIdToOpen))
                        }
                        if (it is Tab.More) {
                            if (it.toDownloads) {
                                navigator.push(DownloadQueueScreen)
                                // KMK -->
                            } else if (it.toLibraryUpdateErrors) {
                                navigator.push(LibraryUpdateErrorScreen())
                            } else if (it.toMangadexSettings) {
                                navigator.push(SettingsScreen(SettingsScreen.Destination.Mangadex))
                                // KMK <--
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun MochikuCapsuleBottomBar(
        tabs: List<eu.kanade.presentation.util.Tab>,
        selectedIndex: Int,
        onTabSelected: (eu.kanade.presentation.util.Tab) -> Unit,
        hazeState: HazeState? = null,
    ) {
        val haptic = LocalHapticFeedback.current
        val colorScheme = MaterialTheme.colorScheme
        val isDarkSurface = colorScheme.surface.luminance() < 0.5f
        val containerColor = colorScheme.surfaceContainer.copy(alpha = if (isDarkSurface) 0.70f else 0.84f)
        val activeContentColor = if (isDarkSurface) Color.White else colorScheme.primary
        val inactiveContentColor = colorScheme.onSurfaceVariant.copy(alpha = if (isDarkSurface) 0.55f else 0.72f)

        var rowWidthPx by remember { mutableFloatStateOf(0f) }
        var dragSlotFloat by remember { mutableStateOf<Float?>(null) }
        var lastHapticSlot by remember { mutableIntStateOf(selectedIndex) }
        val activeDragSlot = dragSlotFloat?.roundToInt()?.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
        val visualSelectedIndex = activeDragSlot ?: selectedIndex

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 24.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(50),
                        spotColor = colorScheme.scrim.copy(alpha = 0.35f),
                        ambientColor = colorScheme.scrim.copy(alpha = 0.20f),
                    )
                    .clip(RoundedCornerShape(50))
                    .then(
                        if (hazeState != null) {
                            Modifier.hazeEffect(
                                state = hazeState,
                                style = HazeStyle(
                                    backgroundColor = Color.Transparent,
                                    tint = HazeDefaults.tint(containerColor),
                                    blurRadius = 24.dp,
                                ),
                            )
                        } else {
                            Modifier
                        },
                    ),
                shape = RoundedCornerShape(50),
                color = if (hazeState != null) Color.Transparent else containerColor,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            if (isDarkSurface) {
                                Color.White.copy(alpha = 0.22f)
                            } else {
                                colorScheme.outlineVariant.copy(alpha = 0.55f)
                            },
                            colorScheme.outlineVariant.copy(alpha = if (isDarkSurface) 0.35f else 0.45f),
                        ),
                    ),
                ),
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp)
                        .onSizeChanged { rowWidthPx = it.width.toFloat() }
                        .pointerInput(tabs) {
                            fun updateSlideFromX(pointerX: Float, forceHaptic: Boolean = false) {
                                if (rowWidthPx <= 0f || tabs.isEmpty()) return
                                val slotWidth = rowWidthPx / tabs.size
                                dragSlotFloat = (pointerX / slotWidth - 0.5f).coerceIn(0f, (tabs.size - 1).toFloat())
                                val hoveredSlot = (pointerX / slotWidth).toInt().coerceIn(0, tabs.lastIndex)
                                if (forceHaptic || hoveredSlot != lastHapticSlot) {
                                    lastHapticSlot = hoveredSlot
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    updateSlideFromX(offset.x, forceHaptic = true)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    updateSlideFromX(change.position.x)
                                },
                                onDragEnd = {
                                    val target = dragSlotFloat?.roundToInt()?.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                                    dragSlotFloat = null
                                    if (target != null && target in tabs.indices) {
                                        onTabSelected(tabs[target])
                                    }
                                },
                                onDragCancel = {
                                    dragSlotFloat = null
                                },
                            )
                        }
                        .capsuleNavHighlight(
                            selectedIndex = selectedIndex,
                            tabCount = tabs.size,
                            dragIndex = dragSlotFloat,
                            isDarkSurface = isDarkSurface,
                            lightAccentColor = colorScheme.primary,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.fastForEachIndexed { index, tab ->
                        val isSelected = index == visualSelectedIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected && dragSlotFloat != null) {
                                1.18f
                            } else if (isSelected) {
                                1.08f
                            } else {
                                1f
                            },
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
                            label = "tabScale",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                                .pressBounce(interactionSource, pressedScale = 0.86f)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabSelected(tab)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            CompositionLocalProvider(
                                LocalContentColor provides if (isSelected) activeContentColor else inactiveContentColor,
                            ) {
                                NavigationIconItem(tab)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RowScope.NavigationBarItem(
        tab: eu.kanade.presentation.util.Tab,
        // SY -->
        alwaysShowLabel: Boolean,
        // SY <--
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        NavigationBarItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = {
                Text(
                    text = tab.options.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = /* SY --> */alwaysShowLabel, /* SY <-- */
        )
    }

    @Composable
    fun NavigationRailItem(
        tab: eu.kanade.presentation.util.Tab,
        // SY -->
        alwaysShowLabel: Boolean,
        // SY <--
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        NavigationRailItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = {
                Text(
                    text = tab.options.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = /* SY --> */alwaysShowLabel, /* SY <-- */
        )
    }

    @Composable
    private fun NavigationIconItem(tab: eu.kanade.presentation.util.Tab) {
        BadgedBox(
            badge = {
                when {
                    tab is UpdatesTab -> {
                        val count by produceState(initialValue = 0) {
                            val pref = Injekt.get<LibraryPreferences>()
                            combine(
                                pref.newShowUpdatesCount().changes(),
                                pref.newUpdatesCount().changes(),
                            ) { show, count -> if (show) count else 0 }
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.notification_chapters_generic,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                    BrowseTab::class.isInstance(tab) -> {
                        val count by produceState(initialValue = 0) {
                            Injekt.get<SourcePreferences>().extensionUpdatesCount().changes()
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.update_check_notification_ext_updates,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                }
            },
        ) {
            Icon(
                painter = tab.options.icon!!,
                contentDescription = tab.options.title,
            )
        }
    }

    suspend fun search(query: String) {
        librarySearchEvent.send(query)
    }

    suspend fun openTab(tab: Tab) {
        openTabEvent.send(tab)
    }

    suspend fun showBottomNav(show: Boolean) {
        showBottomNavEvent.send(show)
    }

    sealed interface Tab {
        data class Library(val mangaIdToOpen: Long? = null) : Tab
        data object Updates : Tab
        data object History : Tab
        data class Browse(val toExtensions: Boolean = false) : Tab
        data class More(
            val toDownloads: Boolean,
            // KMK -->
            val toLibraryUpdateErrors: Boolean = false,
            val toMangadexSettings: Boolean = false,
            // KMK <--
        ) : Tab
    }
}

private val NavHighlightLead = spring<Float>(dampingRatio = 0.82f, stiffness = 700f)
private val NavHighlightTrail = spring<Float>(dampingRatio = 0.82f, stiffness = 320f)
private val NavHighlightInset = 6.dp
private val NavHighlightGap = 4.dp

internal data class CapsuleNavHighlightColors(
    val fill: Color,
    val borderTop: Color,
    val borderBottom: Color,
)

internal fun resolveCapsuleNavHighlightColors(
    isDarkSurface: Boolean,
    lightAccentColor: Color,
    isDragging: Boolean,
    alpha: Float = 1f,
): CapsuleNavHighlightColors = if (isDarkSurface) {
    CapsuleNavHighlightColors(
        fill = Color.White.copy(alpha = (if (isDragging) 0.18f else 0.13f) * alpha),
        borderTop = Color.White.copy(alpha = (if (isDragging) 0.45f else 0.32f) * alpha),
        borderBottom = Color.White.copy(alpha = 0.10f * alpha),
    )
} else {
    CapsuleNavHighlightColors(
        fill = lightAccentColor.copy(alpha = (if (isDragging) 0.18f else 0.12f) * alpha),
        borderTop = lightAccentColor.copy(alpha = (if (isDragging) 0.40f else 0.26f) * alpha),
        borderBottom = lightAccentColor.copy(alpha = 0.12f * alpha),
    )
}

@Composable
internal fun Modifier.capsuleNavHighlight(
    selectedIndex: Int,
    tabCount: Int,
    dragIndex: Float? = null,
    isDarkSurface: Boolean = true,
    lightAccentColor: Color = Color.Black,
): Modifier {
    val start = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    val end = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    val shown = remember { Animatable(if (selectedIndex >= 0) 1f else 0f) }
    val dragInsetBoost by animateFloatAsState(
        targetValue = if (dragIndex != null) 3.5f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "dragInsetBoost",
    )

    LaunchedEffect(selectedIndex, dragIndex) {
        if (dragIndex != null) {
            shown.snapTo(1f)
            start.snapTo(dragIndex)
            end.snapTo(dragIndex)
            return@LaunchedEffect
        }
        if (selectedIndex < 0) {
            shown.animateTo(0f, tween(200))
            return@LaunchedEffect
        }
        val target = selectedIndex.toFloat()
        if (shown.value == 0f) {
            start.snapTo(target)
            end.snapTo(target)
        }
        launch { shown.animateTo(1f, tween(200)) }
        val movingRight = target > (start.value + end.value) / 2f
        launch { start.animateTo(target, if (movingRight) NavHighlightTrail else NavHighlightLead) }
        end.animateTo(target, if (movingRight) NavHighlightLead else NavHighlightTrail)
    }

    return drawBehind {
        val alpha = shown.value
        if (alpha <= 0f || tabCount == 0) return@drawBehind
        val slot = size.width / tabCount
        val halfGap = NavHighlightGap.toPx() / 2f
        val inset = (NavHighlightInset - dragInsetBoost.dp).coerceAtLeast(2.dp).toPx()
        val left = start.value * slot + halfGap
        val right = (end.value + 1f) * slot - halfGap
        val height = size.height - inset * 2f
        val radius = CornerRadius(height / 2f)
        val rectTopLeft = Offset(left, inset)
        val rectSize = Size(right - left, height)

        val isDragging = dragIndex != null
        val highlightColors = resolveCapsuleNavHighlightColors(
            isDarkSurface = isDarkSurface,
            lightAccentColor = lightAccentColor,
            isDragging = isDragging,
            alpha = alpha,
        )
        drawRoundRect(
            color = highlightColors.fill,
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
        )

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    highlightColors.borderTop,
                    highlightColors.borderBottom,
                ),
                startY = inset,
                endY = inset + height,
            ),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = radius,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
internal fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.86f,
): Modifier {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource, pressedScale) {
        var pressed = 0
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressed++
                    launch { scale.animateTo(pressedScale, spring(dampingRatio = 1f, stiffness = 1600f)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    pressed = (pressed - 1).coerceAtLeast(0)
                    if (pressed == 0) {
                        launch {
                            if (scale.value > pressedScale + 0.03f) scale.animateTo(pressedScale, tween(70))
                            scale.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 520f))
                        }
                    }
                }
            }
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
