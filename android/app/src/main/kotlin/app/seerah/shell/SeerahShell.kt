package app.seerah.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahTheme
import app.seerah.event.EventReaderRoute
import app.seerah.event.SourceDetailRoute
import app.seerah.event.TextSettingsRoute
import app.seerah.explore.EventSheet
import app.seerah.explore.ExploreRoute
import app.seerah.explore.ExploreUiState
import app.seerah.explore.ExploreViewModel
import app.seerah.explore.PlaceSheet
import app.seerah.explore.YearPageScreen
import app.seerah.index.IndexRoute
import app.seerah.model.TimelinePoint
import app.seerah.navigation.PanelPresentation
import app.seerah.navigation.SeerahNavigationSerializersModule
import app.seerah.navigation.SeerahPanelSceneStrategy
import app.seerah.navigation.SeerahRouteKey
import app.seerah.navigation.WIDE_PANEL_BREAKPOINT
import app.seerah.navigation.panelPresentationMetadata
import app.seerah.session.FollowAlongSession
import app.seerah.session.OpenedItem
import app.seerah.settings.FeedbackRoute
import app.seerah.settings.PrivacyRoute
import app.seerah.settings.SettingsRoute
import app.seerah.settings.SourcesAndEditionsRoute
import app.seerah.settings.UpdatesRoute
import app.seerah.startup.StartupUiState

const val TAG_PERSISTENT_MAP_HOST = "seerah_persistent_map_host"

@Immutable
internal data class ShellCallbacks(
    val onOpenEvent: (String) -> Unit,
    val onOpenPlace: (String) -> Unit,
    val onClosePanel: () -> Unit,
    val onPickTime: (TimelinePoint, Boolean) -> Unit,
    val onStartStory: (String) -> Unit,
    val onExploreSituations: (String?) -> Unit,
    val onOpenVerseDialog: (String?) -> Unit,
    val onOpenYearPicker: (Boolean) -> Unit,
    val onResumeStory: () -> Unit = {},
    val onRecordRelatedEventOpen: (String) -> Unit = {},
)

@Immutable
internal data class ShellPanelSlots(
    val indexContent: @Composable (
        readyState: StartupUiState.Ready,
        onBack: () -> Unit,
        onOpenEvent: (String) -> Unit,
        onOpenPlace: (String) -> Unit,
        onResumeStory: () -> Unit,
        onOpenSettings: () -> Unit,
        previewControls: (@Composable (StartupUiState) -> Unit)?,
    ) -> Unit,
    val readerContent: @Composable (
        eventId: String,
        situationId: String?,
        onBack: () -> Unit,
        onOpenSource: (String) -> Unit,
        onOpenTextSettings: () -> Unit,
        onOpenSituation: (String, String) -> Unit,
        onOpenEvent: (String) -> Unit,
    ) -> Unit,
    val sourceDetailContent: @Composable (
        eventId: String?,
        textId: String,
        onClose: () -> Unit,
    ) -> Unit,
    val textSettingsContent: @Composable (onClose: () -> Unit) -> Unit,
    val settingsContent: @Composable (
        onBack: () -> Unit,
        onOpenUpdates: () -> Unit,
        onOpenTextSettings: () -> Unit,
        onOpenSourcesAndEditions: () -> Unit,
        onOpenPrivacy: () -> Unit,
        onOpenFeedback: () -> Unit,
    ) -> Unit = { _, _, _, _, _, _ -> },
    val updatesContent: @Composable (onBack: () -> Unit) -> Unit = {},
    val sourcesAndEditionsContent: @Composable (onBack: () -> Unit) -> Unit = {},
    val privacyContent: @Composable (onBack: () -> Unit) -> Unit = {},
    val feedbackContent: @Composable (onBack: () -> Unit) -> Unit = {},
)

private fun defaultShellPanelSlots(): ShellPanelSlots = ShellPanelSlots(
    indexContent = { readyState, onBack, onOpenEvent, onOpenPlace, onResumeStory, onOpenSettings, previewControls ->
        IndexRoute(
            onBack = onBack,
            onOpenEvent = onOpenEvent,
            onOpenPlace = onOpenPlace,
            onResumeStory = onResumeStory,
            onOpenSettings = onOpenSettings,
            extraHeaderContent = previewControls?.let { controls -> { controls(readyState) } },
        )
    },
    readerContent = { eventId, situationId, onBack, onOpenSource, onOpenTextSettings, onOpenSituation, onOpenEvent ->
        EventReaderRoute(
            eventId = eventId,
            situationId = situationId,
            onBack = onBack,
            onOpenSource = onOpenSource,
            onOpenTextSettings = onOpenTextSettings,
            onOpenSituation = onOpenSituation,
            onOpenEvent = onOpenEvent,
        )
    },
    sourceDetailContent = { eventId, textId, onClose ->
        SourceDetailRoute(
            eventId = eventId,
            textId = textId,
            onClose = onClose,
        )
    },
    textSettingsContent = { onClose ->
        TextSettingsRoute(onClose = onClose)
    },
    settingsContent = {
            onBack,
            onOpenUpdates,
            onOpenTextSettings,
            onOpenSourcesAndEditions,
            onOpenPrivacy,
            onOpenFeedback,
        ->
        SettingsRoute(
            onBack = onBack,
            onOpenUpdates = onOpenUpdates,
            onOpenTextSettings = onOpenTextSettings,
            onOpenSourcesAndEditions = onOpenSourcesAndEditions,
            onOpenPrivacy = onOpenPrivacy,
            onOpenFeedback = onOpenFeedback,
        )
    },
    updatesContent = { onBack -> UpdatesRoute(onBack = onBack) },
    sourcesAndEditionsContent = { onBack -> SourcesAndEditionsRoute(onBack = onBack) },
    privacyContent = { onBack -> PrivacyRoute(onBack = onBack) },
    feedbackContent = { onBack -> FeedbackRoute(onBack = onBack) },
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
            onOpenPlace = exploreViewModel::onOpenPlace,
            onClosePanel = exploreViewModel::onClosePanel,
            onPickTime = exploreViewModel::onPickTime,
            onStartStory = exploreViewModel::onStartStoryForEvent,
            onExploreSituations = exploreViewModel::onSetExploringSituationsEventId,
            onOpenVerseDialog = exploreViewModel::onSetVerseDialogTextId,
            onOpenYearPicker = exploreViewModel::onSetYearPickerOpen,
            onResumeStory = exploreViewModel::onReturnToStory,
            onRecordRelatedEventOpen = exploreViewModel::onRecordRelatedEventOpened,
        )
    }
    val panelSlots = remember { defaultShellPanelSlots() }

    val panelBackStack = rememberNavBackStack(
        SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
    )

    val openUpdates: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.UpdatesKey) {
            panelBackStack.add(SeerahRouteKey.UpdatesKey)
        }
    }

    val openSettings: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.SettingsKey) {
            panelBackStack.add(SeerahRouteKey.SettingsKey)
        }
    }

    SeerahShellContent(
        state = state,
        readyState = readyState,
        panelBackStack = panelBackStack,
        callbacks = callbacks,
        panelSlots = panelSlots,
        exploreContent = { isWideWindow, openIndex, openReaderSituation ->
            ExploreRoute(
                isWideWindow = isWideWindow,
                onOpenIndex = openIndex,
                onOpenStory = {
                    if (state.followAlong is FollowAlongSession.Suspended) {
                        exploreViewModel.onReturnToStory()
                    } else {
                        openIndex()
                    }
                },
                onOpenYearPage = exploreViewModel::onOpenYear,
                onOpenReaderSituation = openReaderSituation,
                onOpenSettings = openSettings,
                onOpenUpdates = openUpdates,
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
    panelSlots: ShellPanelSlots,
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

    // NavDisplay only handles system Back when backStack.size > 1; close a single panel before exiting the activity.
    BackHandler(enabled = panelBackStack.size == 1, onBack = popTopPanel)

    val openIndex: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.IndexKey) {
            panelBackStack.add(SeerahRouteKey.IndexKey)
        }
    }

    val openReaderSituation: (String, String?) -> Unit = { eventId, situationId ->
        val key = if (situationId != null) {
            SeerahRouteKey.SituationKey(eventId = eventId, situationId = situationId)
        } else {
            SeerahRouteKey.EventReaderKey(eventId = eventId)
        }
        if (panelBackStack.lastOrNull() != key) {
            panelBackStack.add(key)
        }
    }

    val openSource: (String) -> Unit = { textId ->
        val key = SeerahRouteKey.SourceKey(textId)
        if (panelBackStack.lastOrNull() != key) {
            panelBackStack.add(key)
        }
    }

    val openTextSettings: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.TextSettingsKey) {
            panelBackStack.add(SeerahRouteKey.TextSettingsKey)
        }
    }

    val openSettings: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.SettingsKey) {
            panelBackStack.add(SeerahRouteKey.SettingsKey)
        }
    }

    val openUpdates: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.UpdatesKey) {
            panelBackStack.add(SeerahRouteKey.UpdatesKey)
        }
    }

    val openSourcesAndEditions: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.SourcesAndEditionsKey) {
            panelBackStack.add(SeerahRouteKey.SourcesAndEditionsKey)
        }
    }

    val openPrivacy: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.PrivacyKey) {
            panelBackStack.add(SeerahRouteKey.PrivacyKey)
        }
    }

    val openFeedback: () -> Unit = {
        if (panelBackStack.lastOrNull() != SeerahRouteKey.FeedbackKey) {
            panelBackStack.add(SeerahRouteKey.FeedbackKey)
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

                    entry<SeerahRouteKey.EventReaderKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) { key ->
                        panelSlots.readerContent(
                            key.eventId,
                            null,
                            popTopPanel,
                            openSource,
                            openTextSettings,
                            openReaderSituation,
                        ) { relatedId ->
                            callbacks.onRecordRelatedEventOpen(relatedId)
                            openReaderSituation(relatedId, null)
                        }
                    }

                    entry<SeerahRouteKey.SituationKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) { key ->
                        panelSlots.readerContent(
                            key.eventId,
                            key.situationId,
                            popTopPanel,
                            openSource,
                            openTextSettings,
                            openReaderSituation,
                        ) { relatedId ->
                            callbacks.onRecordRelatedEventOpen(relatedId)
                            openReaderSituation(relatedId, null)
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
                        panelSlots.indexContent(
                            readyState,
                            popTopPanel,
                            { eventId ->
                                panelBackStack.removeAll { it == SeerahRouteKey.IndexKey }
                                callbacks.onOpenEvent(eventId)
                            },
                            { placeId ->
                                panelBackStack.removeAll { it == SeerahRouteKey.IndexKey }
                                callbacks.onOpenPlace(placeId)
                            },
                            {
                                panelBackStack.removeAll { it == SeerahRouteKey.IndexKey }
                                callbacks.onResumeStory()
                            },
                            openSettings,
                            previewControls,
                        )
                    }

                    entry<SeerahRouteKey.SourceKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.SHEET),
                    ) { key ->
                        val ownerEventId = resolveSourceOwnerEventId(panelBackStack, state.openedItem)
                        panelSlots.sourceDetailContent(ownerEventId, key.textId, popTopPanel)
                    }

                    entry<SeerahRouteKey.SettingsKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        panelSlots.settingsContent(
                            popTopPanel,
                            openUpdates,
                            openTextSettings,
                            openSourcesAndEditions,
                            openPrivacy,
                            openFeedback,
                        )
                    }

                    entry<SeerahRouteKey.UpdatesKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        panelSlots.updatesContent(popTopPanel)
                    }

                    entry<SeerahRouteKey.SourcesAndEditionsKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        panelSlots.sourcesAndEditionsContent(popTopPanel)
                    }

                    entry<SeerahRouteKey.PrivacyKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        panelSlots.privacyContent(popTopPanel)
                    }

                    entry<SeerahRouteKey.FeedbackKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                    ) {
                        panelSlots.feedbackContent(popTopPanel)
                    }

                    entry<SeerahRouteKey.TextSettingsKey>(
                        metadata = panelPresentationMetadata(PanelPresentation.SHEET),
                    ) {
                        panelSlots.textSettingsContent(popTopPanel)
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

private fun resolveSourceOwnerEventId(backStack: List<NavKey>, openedItem: OpenedItem?): String? {
    for (index in backStack.lastIndex downTo 0) {
        when (val key = backStack[index]) {
            is SeerahRouteKey.EventReaderKey -> return key.eventId
            is SeerahRouteKey.SituationKey -> return key.eventId
            is SeerahRouteKey.EventKey -> return key.eventId
            else -> Unit
        }
    }
    return (openedItem as? OpenedItem.Event)?.eventId
}

internal fun syncOpenedItemWithBackStack(openedItem: OpenedItem?, backStack: MutableList<NavKey>) {
    val targetKey = openedItem?.toRouteKey()
    if (targetKey == null) {
        backStack.removeAll { it.isExploreItemKey() }
        return
    }
    val existingExploreIdx = backStack.indexOfLast { it.isExploreItemKey() }
    if (existingExploreIdx >= 0) {
        if (backStack[existingExploreIdx] != targetKey) {
            backStack[existingExploreIdx] = targetKey
        }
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
    is SeerahRouteKey.PlaceKey,
    is SeerahRouteKey.YearKey,
    -> true

    else -> false
}
