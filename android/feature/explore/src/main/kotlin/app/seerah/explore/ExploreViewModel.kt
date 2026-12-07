package app.seerah.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import app.seerah.domain.TimelineAxis
import app.seerah.map.CameraFramingMath
import app.seerah.map.MapCameraRequest
import app.seerah.map.MapCameraSnapshot
import app.seerah.map.MapScene
import app.seerah.map.MapViewportPadding
import app.seerah.map.resolveMapFiles
import app.seerah.map.toCameraLimits
import app.seerah.model.CameraTransition
import app.seerah.model.EventDetail
import app.seerah.model.MapTargetRef
import app.seerah.model.ShotSize
import app.seerah.model.TimelinePoint
import app.seerah.session.OpenedItem
import app.seerah.session.SeerahSessionController
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val MAX_SCALE_BAR_WIDTH_PX = 180

private data class ExploreOverlayUi(
    val mapOptionsOpen: Boolean = false,
    val yearSummaryOpen: Boolean = false,
    val yearPickerOpen: Boolean = false,
    val exploringSituationsEventId: String? = null,
    val verseDialogTextId: String? = null,
    val reducedMotion: Boolean = false,
    val scaleMeters: Int? = null,
    val scaleWidthPx: Int = 0,
)

/**
 * Coordinates the persistent map scene, camera requests, timeline controls, and explore panels
 * on top of [SeerahSessionController] ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md)).
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModel @Inject constructor(
    private val sessionController: SeerahSessionController,
    private val contentRepository: ContentRepository,
    private val packageStorage: PackageStorage,
) : ViewModel() {
    private val overlay = MutableStateFlow(ExploreOverlayUi())
    private val viewportPadding = MutableStateFlow(MapViewportPadding())
    private val localCameraRequests = Channel<MapCameraRequest>(Channel.BUFFERED)

    private var lastSnapshotTime: TimelinePoint? = null
    private var previousPlaceNames: Map<String, String> = emptyMap()
    private var previousPlaceIds: Set<String> = emptySet()

    init {
        viewModelScope.launch { packageStorage.currentInstalled(PackageKind.MAP) }
    }

    private val activeMapState: Flow<Pair<ActiveMapPackage?, PackageFailure?>> =
        packageStorage.observeInstalled(PackageKind.MAP).transformLatest { installed ->
            when (installed) {
                InstalledPackageState.Loading -> emit(null to null)

                InstalledPackageState.NotInstalled -> emit(null to null)

                is InstalledPackageState.Installed -> {
                    when (val result = packageStorage.readActiveMapMetadata(installed.info)) {
                        is PackageResult.Success -> {
                            val dataDir = File(installed.info.dataDirPath)
                            val pkg = try {
                                ActiveMapPackage(
                                    files = resolveMapFiles(dataDir, result.value),
                                    metadata = result.value,
                                    limits = result.value.toCameraLimits(),
                                )
                            } catch (exc: IllegalArgumentException) {
                                null
                            }
                            emit(pkg to if (pkg == null) PackageFailure.IoFailure("Invalid map paths") else null)
                        }

                        is PackageResult.Failure -> emit(null to result.reason)
                    }
                }
            }
        }

    private val openedEventDetailAndStory: Flow<Pair<EventDetail?, Boolean>> =
        sessionController.state
            .map { state ->
                when (val opened = state.openedItem) {
                    is OpenedItem.Event -> opened.eventId
                    else -> null
                }
            }
            .flatMapLatest { eventId ->
                if (eventId == null) {
                    flowOfNull()
                } else {
                    combine(
                        contentRepository.observeEventDetail(eventId).map { result ->
                            (result as? ContentLookupResult.Found)?.value
                        },
                        contentRepository.observeStoriesForEvent(eventId).map { result ->
                            (result as? ContentLookupResult.Found)?.value?.isNotEmpty() == true
                        },
                    ) { detail, hasStory -> detail to hasStory }
                }
            }

    private val activeStoryEventDetail: Flow<EventDetail?> =
        sessionController.state
            .map { state ->
                (state.followAlong as? app.seerah.session.FollowAlongSession.Active)?.sceneEventId
            }
            .distinctUntilChanged()
            .flatMapLatest { eventId ->
                if (eventId == null) {
                    kotlinx.coroutines.flow.flowOf(null)
                } else {
                    contentRepository.observeEventDetail(eventId).map { result ->
                        (result as? ContentLookupResult.Found)?.value
                    }
                }
            }

    /** Camera commands converted to concrete coordinates using current corpus and viewport padding. */
    val cameraRequests: Flow<MapCameraRequest> = merge(
        localCameraRequests.receiveAsFlow(),
        sessionController.cameraCommands.transformLatest { command ->
            val corpus = sessionController.state.value.corpus ?: return@transformLatest
            val mapped = mapCameraCommandToRequest(command, corpus, viewportPadding.value)
            if (mapped != null) emit(mapped)
        },
    )

    /** Combined immutable state rendered by [ExploreScreen] and sub-panels. */
    val uiState: StateFlow<ExploreUiState> = combine(
        combine(
            sessionController.state,
            activeMapState,
            openedEventDetailAndStory,
        ) { session, mapPair, eventPair ->
            Triple(session, mapPair, eventPair)
        },
        activeStoryEventDetail,
        overlay,
    ) { (session, mapPair, eventPair), storyDetail, ui ->
        val (activeMap, mapError) = mapPair
        val (eventDetail, hasStory) = eventPair
        val corpus = session.corpus
        val snapshot = session.mapSnapshot
        val time = session.exploreTime

        val priorNames = if (snapshot != null && time != lastSnapshotTime) previousPlaceNames else emptyMap()
        val priorIds = if (snapshot != null && time != lastSnapshotTime) previousPlaceIds else emptySet()
        if (snapshot != null && time != lastSnapshotTime) {
            previousPlaceNames = snapshot.visiblePlaces.associate { it.place.id to it.activeName }
            previousPlaceIds = snapshot.visiblePlaces.map { it.place.id }.toSet()
            lastSnapshotTime = time
        }

        val scene = if (snapshot != null) {
            mapSnapshotToScene(
                snapshot = snapshot,
                showEvents = session.showEventsLayer,
                showPlaces = session.showPlacesLayer,
                previousPlaceNames = priorNames,
                previousPlaceIds = priorIds,
                reducedMotion = ui.reducedMotion,
                corpus = corpus,
            )
        } else {
            MapScene.Empty
        }

        val currentBucket = time?.let { t ->
            session.timelineBuckets.firstOrNull { it.yearPoint.continuousYear == t.continuousYear }
        }
        val openedEvent = when (val item = session.openedItem) {
            is OpenedItem.Event -> corpus?.events?.firstOrNull { it.id == item.eventId }
            else -> null
        }
        val openedPlace = when (val item = session.openedItem) {
            is OpenedItem.Place -> corpus?.places?.firstOrNull { it.id == item.placeId }
            else -> null
        }

        val summaryData = if (corpus != null && time != null) {
            YearChangesResolver.resolve(corpus, time)
        } else {
            null
        }

        val canPrev = corpus != null && time != null && TimelineAxis.previousEventYear(time, corpus.events) != null
        val canNext = corpus != null && time != null && TimelineAxis.nextEventYear(time, corpus.events) != null

        val activeFa = session.followAlong as? app.seerah.session.FollowAlongSession.Active
        val activeChapter = activeFa?.let { fa ->
            fa.story.chapters.firstOrNull { it.id == fa.state.bookmark.chapterId }
        }
        val activeScene = activeChapter?.scenes?.firstOrNull { it.id == activeFa.state.bookmark.sceneId }
        val storyTexts = if (activeFa != null && storyDetail != null &&
            storyDetail.event.id == activeFa.sceneEventId
        ) {
            val byId = storyDetail.texts.associateBy { it.id }
            activeFa.step.panel.textIds.mapNotNull { byId[it] }
        } else {
            emptyList()
        }

        ExploreUiState(
            isRestored = session.isRestored,
            corpus = corpus,
            timelineBuckets = session.timelineBuckets,
            exploreTime = time,
            hasEmptyBounds = session.isRestored && session.timelineBuckets.isEmpty(),
            isCurrentYearEmpty = currentBucket != null && !currentBucket.hasEvents,
            mapScene = scene,
            activeMap = activeMap,
            isMapUnavailable = activeMap == null && (mapError != null || isMapDefinitelyMissing()),
            showEventsLayer = session.showEventsLayer,
            showPlacesLayer = session.showPlacesLayer,
            showIntroductions = session.showIntroductions,
            canJumpPreviousEventYear = canPrev,
            canJumpNextEventYear = canNext,
            openedItem = session.openedItem,
            openedEvent = openedEvent,
            openedEventDetail = if (eventDetail?.event?.id == openedEvent?.id) eventDetail else null,
            openedEventHasStory = openedEvent != null && hasStory,
            openedPlace = openedPlace,
            exploringSituationsEventId = ui.exploringSituationsEventId?.takeIf { it == openedEvent?.id },
            yearSummaryData = summaryData,
            isMapOptionsOpen = ui.mapOptionsOpen,
            isYearSummaryOpen = ui.yearSummaryOpen,
            isYearPickerOpen = ui.yearPickerOpen,
            verseDialogTextId = ui.verseDialogTextId,
            certaintyNotes = snapshot?.certaintyNotes.orEmpty(),
            followAlong = session.followAlong,
            activeStorySceneTitle = activeScene?.title,
            activeStoryChapterTitle = activeChapter?.title,
            activeStoryTexts = storyTexts,
            userDataNotice = session.userDataNotice,
            contentUpdatedNotice = session.contentUpdatedNotice,
            openedItemRemoved = session.openedItemRemoved,
            pendingStoryReplace = session.pendingStoryReplace,
            scaleMeters = ui.scaleMeters,
            scaleWidthPx = ui.scaleWidthPx,
            mapError = mapError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ExploreUiState(),
    )

    private fun isMapDefinitelyMissing(): Boolean =
        packageStorage.observeInstalled(PackageKind.MAP).value is InstalledPackageState.NotInstalled

    private fun flowOfNull(): Flow<Pair<EventDetail?, Boolean>> = kotlinx.coroutines.flow.flowOf(null to false)

    fun onPickTime(point: TimelinePoint, fromScrub: Boolean) {
        sessionController.pickTime(point, fromScrub)
    }

    fun onJumpPreviousEventYear() {
        val state = sessionController.state.value
        val corpus = state.corpus ?: return
        val current = state.exploreTime ?: return
        val target = TimelineAxis.previousEventYear(current, corpus.events) ?: return
        sessionController.pickTime(target, fromScrub = false)
    }

    fun onJumpNextEventYear() {
        val state = sessionController.state.value
        val corpus = state.corpus ?: return
        val current = state.exploreTime ?: return
        val target = TimelineAxis.nextEventYear(current, corpus.events) ?: return
        sessionController.pickTime(target, fromScrub = false)
    }

    fun onOpenEvent(eventId: String) {
        overlay.value = overlay.value.copy(yearSummaryOpen = false, yearPickerOpen = false)
        sessionController.openEvent(eventId)
    }

    fun onRecordRelatedEventOpened(eventId: String) {
        sessionController.recordRelatedEventOpened(eventId)
    }

    fun onOpenPlace(placeId: String) {
        overlay.value = overlay.value.copy(yearSummaryOpen = false, yearPickerOpen = false)
        sessionController.openPlace(placeId)
    }

    fun onOpenYear(yearPoint: TimelinePoint) {
        overlay.value = overlay.value.copy(yearSummaryOpen = false, yearPickerOpen = false)
        sessionController.openYear(yearPoint)
    }

    fun onClosePanel() {
        overlay.value = overlay.value.copy(
            exploringSituationsEventId = null,
            verseDialogTextId = null,
        )
        sessionController.closePanel()
    }

    fun onMapTap(target: MapTargetRef) {
        when (target) {
            is MapTargetRef.EventRef -> onOpenEvent(target.id)
            is MapTargetRef.PlaceRef -> onOpenPlace(target.id)
            is MapTargetRef.AreaRef, is MapTargetRef.RouteRef -> Unit
        }
    }

    fun onResetNorth() {
        localCameraRequests.trySend(MapCameraRequest.ResetNorth(animated = true))
    }

    fun onFocusEventArea(eventId: String) {
        val corpus = sessionController.state.value.corpus ?: return
        val req = mapCameraCommandToRequest(
            command = app.seerah.session.MapCameraCommand.FrameTargets(
                targets = listOf(MapTargetRef.EventRef(eventId)),
                shot = ShotSize.MEDIUM,
                transition = CameraTransition.AUTO,
            ),
            corpus = corpus,
            padding = viewportPadding.value,
        ) ?: return
        localCameraRequests.trySend(req)
    }

    fun onSetEventsLayerVisible(visible: Boolean) = sessionController.setEventsLayerVisible(visible)

    fun onSetPlacesLayerVisible(visible: Boolean) = sessionController.setPlacesLayerVisible(visible)

    fun onSetShowIntroductions(visible: Boolean) = sessionController.setShowIntroductions(visible)

    fun onSetMapOptionsOpen(open: Boolean) {
        overlay.value = overlay.value.copy(mapOptionsOpen = open)
    }

    fun onSetYearSummaryOpen(open: Boolean) {
        overlay.value = overlay.value.copy(yearSummaryOpen = open)
    }

    fun onSetYearPickerOpen(open: Boolean) {
        overlay.value = overlay.value.copy(yearPickerOpen = open, yearSummaryOpen = false)
    }

    fun onSetExploringSituationsEventId(eventId: String?) {
        overlay.value = overlay.value.copy(exploringSituationsEventId = eventId)
    }

    fun onSetVerseDialogTextId(textId: String?) {
        overlay.value = overlay.value.copy(verseDialogTextId = textId)
    }

    fun onSetReducedMotion(reduced: Boolean) {
        sessionController.setReducedMotion(reduced)
        if (overlay.value.reducedMotion != reduced) {
            overlay.value = overlay.value.copy(reducedMotion = reduced)
        }
    }

    fun onStartStoryForEvent(eventId: String) = sessionController.startStoryForEvent(eventId)

    fun onConfirmReplaceStory() = sessionController.confirmReplaceStory()

    fun onDismissReplaceStory() = sessionController.dismissReplaceStory()

    fun onNextStoryStep() = sessionController.nextStep()

    fun onPreviousStoryStep() = sessionController.previousStep()

    fun onPauseStoryByExploring() = sessionController.pauseByExploring()

    fun onReturnToStory() = sessionController.returnToStory()

    fun onExitStory(clearBookmark: Boolean = false) = sessionController.exitStory(clearBookmark)

    fun onResumeStoryOnLaunch() = sessionController.resumeOnLaunch()

    fun onDismissResumeOffer() = sessionController.dismissResumeOffer()

    fun onDismissContentUpdatedNotice() = sessionController.dismissContentUpdatedNotice()

    fun onRetryUserData() = sessionController.retryUserData()

    fun onContinueWithoutSavedSession() = sessionController.continueWithoutSavedSession()

    fun onViewportPaddingChange(padding: MapViewportPadding) {
        viewportPadding.value = padding
    }

    fun onCameraChange(snapshot: MapCameraSnapshot) {
        val nice = CameraFramingMath.niceScaleBarMetersAndPx(snapshot.metersPerPixel, MAX_SCALE_BAR_WIDTH_PX)
        overlay.value = overlay.value.copy(
            scaleMeters = nice?.first,
            scaleWidthPx = nice?.second ?: 0,
        )
    }
}
