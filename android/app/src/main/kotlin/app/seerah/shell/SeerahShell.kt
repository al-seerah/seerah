package app.seerah.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import app.seerah.R
import app.seerah.designsystem.SeerahEventCompactCard
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahListRow
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTheme
import app.seerah.explore.EventSheet
import app.seerah.explore.ExploreRoute
import app.seerah.explore.ExploreUiState
import app.seerah.explore.ExploreViewModel
import app.seerah.explore.PlaceSheet
import app.seerah.explore.YearPageScreen
import app.seerah.explore.eventIcon
import app.seerah.explore.findRelatedEventsForPlace
import app.seerah.model.TimelinePoint
import app.seerah.navigation.PanelPresentation
import app.seerah.navigation.SeerahNavigationSerializersModule
import app.seerah.navigation.SeerahPanelSceneStrategy
import app.seerah.navigation.SeerahRouteKey
import app.seerah.navigation.WIDE_PANEL_BREAKPOINT
import app.seerah.navigation.panelPresentationMetadata
import app.seerah.session.OpenedItem
import app.seerah.startup.StartupUiState
import app.seerah.ui.formatHistoricalDate

const val TAG_PERSISTENT_MAP_HOST = "seerah_persistent_map_host"

@Immutable
internal data class ShellCallbacks(
    val onOpenEvent: (String) -> Unit,
    val onClosePanel: () -> Unit,
    val onPickTime: (TimelinePoint, Boolean) -> Unit,
    val onStartStory: (String) -> Unit,
    val onExploreSituations: (String?) -> Unit,
    val onOpenVerseDialog: (String?) -> Unit,
    val onOpenYearPicker: (Boolean) -> Unit,
)

/**
 * Top-level shell once content is ready: hosts one persistent [ExploreRoute] map canvas behind
 * adaptive Navigation 3 panels (bottom sheets, full-screen compact readers, or tablet start pane).
 */
@Composable
fun SeerahShell(
    readyState: StartupUiState.Ready,
    modifier: Modifier = Modifier,
    previewControls: (@Composable (StartupUiState) -> Unit)? = null,
    exploreViewModel: ExploreViewModel = hiltViewModel(),
) {
    val state by exploreViewModel.uiState.collectAsStateWithLifecycle()
    val callbacks = remember(exploreViewModel) {
        ShellCallbacks(
            onOpenEvent = exploreViewModel::onOpenEvent,
            onClosePanel = exploreViewModel::onClosePanel,
            onPickTime = exploreViewModel::onPickTime,
            onStartStory = exploreViewModel::onStartStoryForEvent,
            onExploreSituations = exploreViewModel::onSetExploringSituationsEventId,
            onOpenVerseDialog = exploreViewModel::onSetVerseDialogTextId,
            onOpenYearPicker = exploreViewModel::onSetYearPickerOpen,
        )
    }

    val panelBackStack = rememberNavBackStack(
        SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
    )

    SeerahShellContent(
        state = state,
        readyState = readyState,
        panelBackStack = panelBackStack,
        callbacks = callbacks,
        exploreContent = { isWideWindow, openIndex, openReaderSituation ->
            ExploreRoute(
                isWideWindow = isWideWindow,
                onOpenIndex = openIndex,
                onOpenStory = openIndex,
                onOpenYearPage = exploreViewModel::onOpenYear,
                onOpenReaderSituation = openReaderSituation,
            )
        },
        modifier = modifier,
        previewControls = previewControls,
    )
}

@Composable
internal fun SeerahShellContent(
    state: ExploreUiState,
    readyState: StartupUiState.Ready,
    panelBackStack: NavBackStack<NavKey>,
    callbacks: ShellCallbacks,
    exploreContent: @Composable (
        isWideWindow: Boolean,
        openIndex: () -> Unit,
        openReaderSituation: (String, String?) -> Unit,
    ) -> Unit,
    modifier: Modifier = Modifier,
    previewControls: (@Composable (StartupUiState) -> Unit)? = null,
) {
    var coversMap by remember { mutableStateOf(false) }

    LaunchedEffect(state.openedItem) {
        syncOpenedItemWithBackStack(state.openedItem, panelBackStack)
    }

    LaunchedEffect(panelBackStack.isEmpty()) {
        if (panelBackStack.isEmpty()) {
            coversMap = false
        }
    }

    val popTopPanel: () -> Unit = {
        val removed = panelBackStack.removeLastOrNull()
        val hasExploreKeyRemaining = panelBackStack.any { it.isExploreItemKey() }
        if (removed != null && removed.isExploreItemKey() && !hasExploreKeyRemaining) {
            callbacks.onClosePanel()
        }
    }

    val openIndex: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.IndexKey) {
            panelBackStack.add(SeerahRouteKey.IndexKey)
        }
    }

    val openReaderSituation: (String, String?) -> Unit = { eventId, situationId ->
        val key = SeerahRouteKey.SituationKey(
            eventId = eventId,
            situationId = situationId ?: eventId,
        )
        if (panelBackStack.lastOrNull() != key) {
            panelBackStack.add(key)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideWindow = maxWidth >= WIDE_PANEL_BREAKPOINT
        val strategy = remember(isWideWindow) {
            SeerahPanelSceneStrategy(
                isWideWindow = isWideWindow,
                onCoverMapChange = { coversMap = it },
            )
        }

        // Single persistent map subtree; never recreated across panel changes or width-class flips.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(TAG_PERSISTENT_MAP_HOST)
                .then(if (coversMap) Modifier.semantics { hideFromAccessibility() } else Modifier),
        ) {
            exploreContent(isWideWindow, openIndex, openReaderSituation)
        }

        if (panelBackStack.isNotEmpty()) {
            NavDisplay(
                backStack = panelBackStack,
                onBack = popTopPanel,
                sceneStrategies = listOf(strategy),
                entryProvider = entryProvider {
                    entry<SeerahRouteKey.PlaceKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.SHEET),
                    ) { key ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (state.openedItemRemoved) {
                                RemovedNoticeBanner()
                            }
                            PlaceSheet(
                                placeId = key.placeId,
                                corpus = state.corpus,
                                exploreTime = state.exploreTime,
                                onClose = {
                                    panelBackStack.removeAll { it.isExploreItemKey() }
                                    callbacks.onClosePanel()
                                },
                                onOpenEvent = callbacks.onOpenEvent,
                            )
                        }
                    }

                    entry<SeerahRouteKey.EventKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.SHEET),
                    ) { key ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (state.openedItemRemoved) {
                                RemovedNoticeBanner()
                            }
                            EventSheet(
                                eventId = key.eventId,
                                situationId = null,
                                corpus = state.corpus,
                                eventDetail = state.openedEventDetail,
                                exploreTime = state.exploreTime,
                                hasStoryForEvent = state.openedEventHasStory,
                                onClose = {
                                    panelBackStack.removeAll { it.isExploreItemKey() }
                                    callbacks.onClosePanel()
                                },
                                onStartStory = { callbacks.onStartStory(key.eventId) },
                                onExploreSituations = {
                                    panelBackStack.removeAll { it.isExploreItemKey() }
                                    callbacks.onClosePanel()
                                    callbacks.onExploreSituations(key.eventId)
                                },
                                onOpenReaderSituation = openReaderSituation,
                                onOpenVerseDialog = { textId -> callbacks.onOpenVerseDialog(textId) },
                            )
                        }
                    }

                    entry<SeerahRouteKey.SituationKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) { key ->
                        val matchedSituation = state.corpus?.events
                            ?.firstOrNull { it.id == key.eventId }
                            ?.situations
                            ?.firstOrNull { it.id == key.situationId }
                        if (matchedSituation != null) {
                            EventSheet(
                                eventId = key.eventId,
                                situationId = key.situationId,
                                corpus = state.corpus,
                                eventDetail = state.openedEventDetail,
                                exploreTime = state.exploreTime,
                                hasStoryForEvent = state.openedEventHasStory,
                                onClose = popTopPanel,
                                onStartStory = { callbacks.onStartStory(key.eventId) },
                                onExploreSituations = popTopPanel,
                                onOpenReaderSituation = { _, _ -> popTopPanel() },
                                onOpenVerseDialog = { textId -> callbacks.onOpenVerseDialog(textId) },
                            )
                        } else {
                            PlaceholderPanel(
                                title = stringResource(R.string.shell_reader_placeholder_title),
                                onBack = popTopPanel,
                            )
                        }
                    }

                    entry<SeerahRouteKey.YearKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) { key ->
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (state.openedItemRemoved) {
                                RemovedNoticeBanner()
                            }
                            YearPageScreen(
                                year = key.continuousYear,
                                corpus = state.corpus,
                                onBack = {
                                    panelBackStack.removeAll { it.isExploreItemKey() }
                                    callbacks.onClosePanel()
                                },
                                onChangeYear = {
                                    panelBackStack.removeAll { it.isExploreItemKey() }
                                    callbacks.onClosePanel()
                                    callbacks.onOpenYearPicker(true)
                                },
                                onOpenEvent = callbacks.onOpenEvent,
                                onShowYearOnMap = { point ->
                                    panelBackStack.removeAll { it.isExploreItemKey() }
                                    callbacks.onClosePanel()
                                    callbacks.onPickTime(point, false)
                                },
                            )
                        }
                    }

                    entry<SeerahRouteKey.IndexKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        AccessibleIndexPanel(
                            state = state,
                            readyState = readyState,
                            onBack = popTopPanel,
                            onOpenEvent = { eventId ->
                                panelBackStack.removeAll { it == SeerahRouteKey.IndexKey }
                                callbacks.onOpenEvent(eventId)
                            },
                            previewControls = previewControls,
                        )
                    }

                    entry<SeerahRouteKey.SourceKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        PlaceholderPanel(
                            title = stringResource(R.string.shell_reader_placeholder_title),
                            onBack = popTopPanel,
                        )
                    }

                    entry<SeerahRouteKey.SettingsKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        PlaceholderPanel(
                            title = stringResource(R.string.shell_settings_placeholder_title),
                            onBack = popTopPanel,
                        )
                    }

                    entry<SeerahRouteKey.UpdatesKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        PlaceholderPanel(
                            title = stringResource(R.string.shell_updates_placeholder_title),
                            onBack = popTopPanel,
                        )
                    }

                    entry<SeerahRouteKey.SourcesAndEditionsKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        PlaceholderPanel(
                            title = stringResource(R.string.shell_sources_placeholder_title),
                            onBack = popTopPanel,
                        )
                    }

                    entry<SeerahRouteKey.PrivacyKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        PlaceholderPanel(
                            title = stringResource(R.string.shell_privacy_placeholder_title),
                            onBack = popTopPanel,
                        )
                    }

                    entry<SeerahRouteKey.TextSettingsKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        PlaceholderPanel(
                            title = stringResource(R.string.shell_text_settings_placeholder_title),
                            onBack = popTopPanel,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun RemovedNoticeBanner() {
    SeerahInfoBanner(
        message = stringResource(R.string.shell_item_removed_banner),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SeerahTheme.spacing.s6, vertical = SeerahTheme.spacing.s2),
    )
}

/** TalkBack-reachable chronological list of events and places for Phase 2 navigation without the map. */
@Composable
private fun AccessibleIndexPanel(
    state: ExploreUiState,
    readyState: StartupUiState.Ready,
    onBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    previewControls: (@Composable (StartupUiState) -> Unit)?,
) {
    val context = LocalContext.current
    val corpus = state.corpus
    val events = remember(corpus) {
        corpus?.events.orEmpty().sortedWith(compareBy({ it.date.timelinePointOrNull }, { it.order }, { it.id }))
    }
    val places = remember(corpus) {
        corpus?.places.orEmpty().sortedBy { it.states.lastOrNull()?.name ?: it.id }
    }
    val spacing = SeerahTheme.spacing
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography

    Column(modifier = Modifier.fillMaxSize()) {
        SeerahScreenTopBar(
            title = stringResource(R.string.shell_index_title),
            backDescription = stringResource(R.string.shell_back),
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (previewControls != null) {
                previewControls(readyState)
            }
            if (events.isEmpty() && places.isEmpty()) {
                Text(
                    text = stringResource(R.string.shell_index_empty),
                    style = typography.body,
                    color = colors.textSecondary,
                )
            }
            if (events.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.shell_index_events_section),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                events.forEach { event ->
                    SeerahEventCompactCard(
                        title = event.title,
                        metadata = formatHistoricalDate(context, event.date),
                        icon = eventIcon(event.kind),
                        onClick = { onOpenEvent(event.id) },
                    )
                }
            }
            if (places.isNotEmpty() && corpus != null) {
                Spacer(Modifier.height(spacing.s2))
                Text(
                    text = stringResource(R.string.shell_index_places_section),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                places.forEach { place ->
                    val name = place.states.lastOrNull()?.name ?: place.id
                    val firstEvent = findRelatedEventsForPlace(place.id, corpus, state.exploreTime).firstOrNull()
                    SeerahListRow(
                        title = name,
                        subtitle = firstEvent?.title,
                        leadingIcon = SeerahIcons.Place,
                        enabled = firstEvent != null,
                        onClick = { firstEvent?.let { onOpenEvent(it.id) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceholderPanel(title: String, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        SeerahScreenTopBar(
            title = title,
            backDescription = stringResource(R.string.shell_back),
            onBack = onBack,
        )
        Text(
            text = stringResource(R.string.shell_coming_soon_body),
            style = SeerahTheme.typography.body,
            color = SeerahTheme.colors.textSecondary,
            modifier = Modifier.padding(SeerahTheme.spacing.s6),
        )
    }
}

internal fun syncOpenedItemWithBackStack(openedItem: OpenedItem?, backStack: MutableList<NavKey>) {
    val targetKey = openedItem?.toRouteKey()
    if (targetKey == null) {
        backStack.removeAll { it.isExploreItemKey() }
        return
    }
    if (backStack.lastOrNull() == targetKey) return
    val lastIdx = backStack.lastIndex
    if (lastIdx >= 0 && backStack[lastIdx].isExploreItemKey()) {
        backStack[lastIdx] = targetKey
    } else {
        backStack.add(targetKey)
    }
}

private fun OpenedItem.toRouteKey(): SeerahRouteKey = when (this) {
    is OpenedItem.Event -> SeerahRouteKey.EventKey(eventId)
    is OpenedItem.Place -> SeerahRouteKey.PlaceKey(placeId)
    is OpenedItem.Year -> SeerahRouteKey.YearKey(yearPoint.continuousYear)
}

private fun NavKey.isExploreItemKey(): Boolean = when (this) {
    is SeerahRouteKey.EventKey,
    is SeerahRouteKey.SituationKey,
    is SeerahRouteKey.PlaceKey,
    is SeerahRouteKey.YearKey,
    -> true

    else -> false
}
