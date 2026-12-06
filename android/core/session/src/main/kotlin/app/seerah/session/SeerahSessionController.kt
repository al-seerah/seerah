package app.seerah.session

import app.seerah.analytics.AnalyticsEvent
import app.seerah.analytics.AnalyticsMode
import app.seerah.analytics.AnalyticsTracker
import app.seerah.analytics.NoOpAnalyticsTracker
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.content.ContentState
import app.seerah.domain.FollowAlongEngine
import app.seerah.domain.FollowAlongState
import app.seerah.domain.MapSnapshotBuilder
import app.seerah.domain.ResolvedMapSnapshot
import app.seerah.domain.TimeStateResolver
import app.seerah.domain.TimelineAxis
import app.seerah.domain.TimelineQuery
import app.seerah.domain.YearBucket
import app.seerah.model.CameraTransition
import app.seerah.model.DatePrecision
import app.seerah.model.ExplorationCorpus
import app.seerah.model.MapTargetRef
import app.seerah.model.ShotSize
import app.seerah.model.StepCamera
import app.seerah.model.StepTime
import app.seerah.model.Story
import app.seerah.model.TimelinePoint
import app.seerah.session.di.SessionScope
import app.seerah.userdata.ExploreFocus
import app.seerah.userdata.ExploreSession
import app.seerah.userdata.UserDataRepository
import app.seerah.userdata.UserDataResult
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Single app-scoped live-state owner and exclusive caller of [FollowAlongEngine] and writer of
 * [UserDataRepository] ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md#live-state)).
 */
interface SeerahSessionController {
    val state: StateFlow<LiveSessionState>
    val cameraCommands: Flow<MapCameraCommand>

    /** Begins observing active content and restoring the session once content is ready. */
    fun start()

    fun pickTime(point: TimelinePoint, fromScrub: Boolean = false)
    fun openEvent(eventId: String)
    fun openPlace(placeId: String)
    fun openYear(yearPoint: TimelinePoint)
    fun closePanel()
    fun startStoryForEvent(eventId: String, confirmReplace: Boolean = false)
    fun confirmReplaceStory()
    fun dismissReplaceStory()
    fun nextStep()
    fun previousStep()
    fun pauseByExploring()
    fun returnToStory()
    fun exitStory(clearBookmark: Boolean = false)
    fun resumeOnLaunch()
    fun dismissResumeOffer()
    fun setReducedMotion(reduced: Boolean)
    fun setEventsLayerVisible(visible: Boolean)
    fun setPlacesLayerVisible(visible: Boolean)
    fun setShowIntroductions(visible: Boolean)
    fun dismissContentUpdatedNotice()
    fun retryUserData()
    fun continueWithoutSavedSession()
    fun recordRelatedEventOpened(eventId: String)
}

@Singleton
internal class DefaultSeerahSessionController internal constructor(
    private val contentRepository: ContentRepository,
    private val userDataRepository: UserDataRepository,
    private val scope: CoroutineScope,
    private val timeScrubDebounceMillis: Long = TIME_SCRUB_DEBOUNCE_MILLIS,
    private val timeLapseStepDelayMillis: Long = TIME_LAPSE_STEP_DELAY_MILLIS,
    private val analyticsTracker: AnalyticsTracker = NoOpAnalyticsTracker,
) : SeerahSessionController {
    @Inject
    constructor(
        contentRepository: ContentRepository,
        userDataRepository: UserDataRepository,
        @SessionScope scope: CoroutineScope,
        analyticsTracker: AnalyticsTracker,
    ) : this(
        contentRepository = contentRepository,
        userDataRepository = userDataRepository,
        scope = scope,
        timeScrubDebounceMillis = TIME_SCRUB_DEBOUNCE_MILLIS,
        timeLapseStepDelayMillis = TIME_LAPSE_STEP_DELAY_MILLIS,
        analyticsTracker = analyticsTracker,
    )

    private val started = AtomicBoolean(false)
    private val _state = MutableStateFlow(LiveSessionState())
    override val state: StateFlow<LiveSessionState> = _state.asStateFlow()

    private val _cameraCommands = Channel<MapCameraCommand>(Channel.BUFFERED)
    override val cameraCommands: Flow<MapCameraCommand> = _cameraCommands.receiveAsFlow()

    private val actions = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private var scrubSaveJob: Job? = null
    private var timeLapseJob: Job? = null
    private var reducedMotion: Boolean = false

    override fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            for (action in actions) {
                action()
            }
        }
        scope.launch {
            contentRepository.observeContentState().collect { contentState ->
                enqueue { handleContentState(contentState) }
            }
        }
    }

    override fun pickTime(point: TimelinePoint, fromScrub: Boolean) = enqueue {
        cancelTimeLapse()
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val (resolvedTime, usedFallback) = resolveTimeInBuckets(point, corpus, current.timelineBuckets)
            ?: return@enqueue
        if (usedFallback) return@enqueue

        val updatedFollowAlong = when (val fa = current.followAlong) {
            FollowAlongSession.Inactive -> FollowAlongSession.Inactive

            is FollowAlongSession.Active -> {
                analyticsTracker.setActiveMode(AnalyticsMode.EXPLORE)
                val suspended = FollowAlongEngine.onUserExploreTimeChanged(fa.state) as FollowAlongState.Suspended
                FollowAlongSession.Suspended(suspended, fa.story, offerResume = suspended.offerResume)
            }

            is FollowAlongSession.Suspended -> fa
        }

        val snapshot = buildExplorationSnapshot(corpus, resolvedTime, openEventId = null, highlights = emptyList())
        _state.value = current.copy(
            exploreTime = resolvedTime,
            openedItem = null,
            openedItemRemoved = false,
            followAlong = updatedFollowAlong,
            highlightedTargets = emptyList(),
            mapSnapshot = snapshot,
            pendingStoryReplace = null,
        )

        if (fromScrub) {
            scheduleDebouncedTimeSave(resolvedTime)
        } else {
            cancelPendingScrubSave()
            persistSession { it.copy(time = resolvedTime) }
        }
    }

    override fun openEvent(eventId: String) = enqueue {
        if (eventId.isBlank()) return@enqueue
        cancelTimeLapse()
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val event = corpus.events.firstOrNull { it.id == eventId } ?: return@enqueue

        val fallback = current.exploreTime ?: current.timelineBuckets.firstOrNull()?.yearPoint ?: return@enqueue
        analyticsTracker.record(AnalyticsEvent.EventOpened(eventId))
        val targetTime = TimelineAxis.eventOpenTarget(event, fallback)
        val newFocus = ExploreFocus.Event(eventId)
        val highlights = listOf(MapTargetRef.EventRef(eventId))

        val updatedFollowAlong = when (val fa = current.followAlong) {
            FollowAlongSession.Inactive -> FollowAlongSession.Inactive

            is FollowAlongSession.Active -> {
                analyticsTracker.setActiveMode(AnalyticsMode.EXPLORE)
                val suspended = FollowAlongEngine.onUserOpenedEventInExploration(fa.state, eventId)
                    as FollowAlongState.Suspended
                FollowAlongSession.Suspended(suspended, fa.story, offerResume = suspended.offerResume)
            }

            is FollowAlongSession.Suspended -> fa
        }

        val snapshot = buildExplorationSnapshot(corpus, targetTime, openEventId = eventId, highlights = highlights)
        _state.value = current.copy(
            exploreTime = targetTime,
            savedFocus = newFocus,
            openedItem = OpenedItem.Event(eventId),
            openedItemRemoved = false,
            contentUpdatedNotice = false,
            followAlong = updatedFollowAlong,
            highlightedTargets = highlights,
            mapSnapshot = snapshot,
            pendingStoryReplace = null,
        )
        _cameraCommands.trySend(MapCameraCommand.FrameTargets(highlights, ShotSize.MEDIUM, CameraTransition.AUTO))

        cancelPendingScrubSave()
        persistSession { it.copy(time = targetTime, focus = newFocus) }
    }

    override fun openPlace(placeId: String) = enqueue {
        if (placeId.isBlank()) return@enqueue
        cancelTimeLapse()
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        if (corpus.places.none { it.id == placeId }) return@enqueue
        val time = current.exploreTime ?: return@enqueue

        val newFocus = ExploreFocus.Place(placeId)
        val highlights = listOf(MapTargetRef.PlaceRef(placeId))

        val updatedFollowAlong = when (val fa = current.followAlong) {
            FollowAlongSession.Inactive -> FollowAlongSession.Inactive

            is FollowAlongSession.Active -> {
                analyticsTracker.setActiveMode(AnalyticsMode.EXPLORE)
                val suspended = FollowAlongEngine.onUserExploreTimeChanged(fa.state) as FollowAlongState.Suspended
                FollowAlongSession.Suspended(suspended, fa.story, offerResume = suspended.offerResume)
            }

            is FollowAlongSession.Suspended -> fa
        }

        val snapshot = buildExplorationSnapshot(corpus, time, openEventId = null, highlights = highlights)
        _state.value = current.copy(
            savedFocus = newFocus,
            openedItem = OpenedItem.Place(placeId),
            openedItemRemoved = false,
            contentUpdatedNotice = false,
            followAlong = updatedFollowAlong,
            highlightedTargets = highlights,
            mapSnapshot = snapshot,
            pendingStoryReplace = null,
        )
        _cameraCommands.trySend(MapCameraCommand.FrameTargets(highlights, ShotSize.MEDIUM, CameraTransition.AUTO))

        cancelPendingScrubSave()
        persistSession { it.copy(focus = newFocus) }
    }

    override fun openYear(yearPoint: TimelinePoint) = enqueue {
        cancelTimeLapse()
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val (resolvedTime, usedFallback) = resolveTimeInBuckets(yearPoint.yearOnly(), corpus, current.timelineBuckets)
            ?: return@enqueue
        if (usedFallback) return@enqueue

        val updatedFollowAlong = when (val fa = current.followAlong) {
            FollowAlongSession.Inactive -> FollowAlongSession.Inactive

            is FollowAlongSession.Active -> {
                analyticsTracker.setActiveMode(AnalyticsMode.EXPLORE)
                val suspended = FollowAlongEngine.onUserExploreTimeChanged(fa.state) as FollowAlongState.Suspended
                FollowAlongSession.Suspended(suspended, fa.story, offerResume = suspended.offerResume)
            }

            is FollowAlongSession.Suspended -> fa
        }

        val snapshot = buildExplorationSnapshot(corpus, resolvedTime, openEventId = null, highlights = emptyList())
        _state.value = current.copy(
            exploreTime = resolvedTime,
            openedItem = OpenedItem.Year(resolvedTime),
            openedItemRemoved = false,
            contentUpdatedNotice = false,
            followAlong = updatedFollowAlong,
            highlightedTargets = emptyList(),
            mapSnapshot = snapshot,
            pendingStoryReplace = null,
        )

        cancelPendingScrubSave()
        persistSession { it.copy(time = resolvedTime) }
    }

    override fun closePanel() = enqueue {
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        if (current.openedItem == null && !current.openedItemRemoved && !current.contentUpdatedNotice) return@enqueue

        when (val fa = current.followAlong) {
            is FollowAlongSession.Active -> {
                val snapshot = MapSnapshotBuilder.forStoryStep(corpus, fa.step, fa.sceneEventId)
                _state.value = current.copy(
                    openedItem = null,
                    openedItemRemoved = false,
                    contentUpdatedNotice = false,
                    highlightedTargets = snapshot.highlightedTargets,
                    mapSnapshot = snapshot,
                )
            }

            FollowAlongSession.Inactive, is FollowAlongSession.Suspended -> {
                val time = current.exploreTime
                val snapshot = time?.let { buildExplorationSnapshot(corpus, it, null, emptyList()) }
                _state.value = current.copy(
                    openedItem = null,
                    openedItemRemoved = false,
                    contentUpdatedNotice = false,
                    highlightedTargets = emptyList(),
                    mapSnapshot = snapshot,
                )
            }
        }
    }

    override fun startStoryForEvent(eventId: String, confirmReplace: Boolean) = enqueue {
        if (eventId.isBlank()) return@enqueue
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val activeGen = current.contentGeneration ?: return@enqueue

        val lookup = contentRepository.observeStoriesForEvent(eventId)
            .first { it !is ContentLookupResult.Loading }
        val found = lookup as? ContentLookupResult.Found ?: return@enqueue
        if (found.generation != activeGen || found.generation != currentGenerationOrNull()) return@enqueue

        val startedState = FollowAlongEngine.startForEventInOrder(eventId, found.value) ?: return@enqueue
        val targetStory = found.value.firstOrNull { it.id == startedState.bookmark.storyId } ?: return@enqueue

        val existingBookmarkAndStory = when (val fa = current.followAlong) {
            FollowAlongSession.Inactive -> null
            is FollowAlongSession.Active -> fa.state.bookmark to fa.story
            is FollowAlongSession.Suspended -> fa.state.bookmark to fa.story
        }

        if (!confirmReplace && existingBookmarkAndStory != null &&
            existingBookmarkAndStory.first.storyId != startedState.bookmark.storyId
        ) {
            _state.value = current.copy(
                pendingStoryReplace = StoryReplacePrompt(
                    eventId = eventId,
                    currentStoryTitle = existingBookmarkAndStory.second.title,
                    nextStoryTitle = targetStory.title,
                ),
            )
            return@enqueue
        }

        analyticsTracker.record(AnalyticsEvent.StoryStarted(storyId = targetStory.id, resumed = false))
        applyActiveStepLocked(
            base = current.copy(openedItem = null, openedItemRemoved = false, pendingStoryReplace = null),
            activeState = startedState,
            story = targetStory,
            corpus = corpus,
        )
        cancelPendingScrubSave()
        persistSession { it.copy(bookmark = startedState.bookmark) }
    }

    override fun confirmReplaceStory() {
        val pending = _state.value.pendingStoryReplace ?: return
        startStoryForEvent(pending.eventId, confirmReplace = true)
    }

    override fun dismissReplaceStory() = enqueue {
        if (_state.value.pendingStoryReplace != null) {
            _state.value = _state.value.copy(pendingStoryReplace = null)
        }
    }

    override fun nextStep() = stepBy { state, story -> FollowAlongEngine.nextStep(state, story) }

    override fun previousStep() = stepBy { state, story -> FollowAlongEngine.previousStep(state, story) }

    override fun pauseByExploring() = enqueue {
        cancelTimeLapse()
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val active = current.followAlong as? FollowAlongSession.Active ?: return@enqueue
        analyticsTracker.setActiveMode(AnalyticsMode.EXPLORE)
        val suspended = FollowAlongEngine.onUserExploreTimeChanged(active.state) as FollowAlongState.Suspended
        val returnTarget = FollowAlongEngine.resolveReturnTarget(active.state, active.story)
        val effectiveTime = current.exploreTime ?: returnTarget?.time ?: return@enqueue
        val snapshot = buildExplorationSnapshot(corpus, effectiveTime, openEventId = null, highlights = emptyList())
        _state.value = current.copy(
            exploreTime = effectiveTime,
            followAlong = FollowAlongSession.Suspended(suspended, active.story, offerResume = suspended.offerResume),
            highlightedTargets = emptyList(),
            mapSnapshot = snapshot,
        )
    }

    override fun returnToStory() = enqueue {
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        when (val fa = current.followAlong) {
            FollowAlongSession.Inactive -> Unit

            is FollowAlongSession.Active -> {
                applyActiveStepLocked(
                    base = current.copy(openedItem = null, openedItemRemoved = false),
                    activeState = fa.state,
                    story = fa.story,
                    corpus = corpus,
                    recordStepViewed = false,
                )
            }

            is FollowAlongSession.Suspended -> {
                val resumed = FollowAlongEngine.resume(fa.state, listOf(fa.story)) as? FollowAlongState.Active
                    ?: return@enqueue
                analyticsTracker.record(AnalyticsEvent.StoryStarted(storyId = fa.story.id, resumed = true))
                applyActiveStepLocked(
                    base = current.copy(openedItem = null, openedItemRemoved = false),
                    activeState = resumed,
                    story = fa.story,
                    corpus = corpus,
                )
            }
        }
    }

    override fun exitStory(clearBookmark: Boolean) = enqueue {
        cancelTimeLapse()
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val lastStepTime = when (val fa = current.followAlong) {
            is FollowAlongSession.Active -> FollowAlongEngine.resolveReturnTarget(fa.state, fa.story)?.time
            is FollowAlongSession.Suspended -> FollowAlongEngine.resolveReturnTarget(fa.state, fa.story)?.time
            FollowAlongSession.Inactive -> return@enqueue
        }
        analyticsTracker.setActiveMode(AnalyticsMode.EXPLORE)
        val targetTime = lastStepTime ?: current.exploreTime
        val snapshot = targetTime?.let { buildExplorationSnapshot(corpus, it, openEventId = null, emptyList()) }
        _state.value = current.copy(
            exploreTime = targetTime,
            openedItem = null,
            openedItemRemoved = false,
            followAlong = FollowAlongSession.Inactive,
            highlightedTargets = emptyList(),
            mapSnapshot = snapshot,
            pendingStoryReplace = null,
        )
        if (clearBookmark) {
            cancelPendingScrubSave()
            persistSession { it.copy(bookmark = null, time = targetTime ?: it.time) }
        }
    }

    override fun resumeOnLaunch() = enqueue {
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val suspended = current.followAlong as? FollowAlongSession.Suspended ?: return@enqueue
        val resumed = FollowAlongEngine.resume(suspended.state, listOf(suspended.story)) as? FollowAlongState.Active
            ?: return@enqueue
        analyticsTracker.record(AnalyticsEvent.StoryStarted(storyId = suspended.story.id, resumed = true))
        applyActiveStepLocked(
            base = current.copy(openedItem = null, openedItemRemoved = false, pendingStoryReplace = null),
            activeState = resumed,
            story = suspended.story,
            corpus = corpus,
        )
    }

    override fun dismissResumeOffer() = enqueue {
        val current = _state.value
        val suspended = current.followAlong as? FollowAlongSession.Suspended ?: return@enqueue
        _state.value = current.copy(
            followAlong = suspended.copy(
                state = suspended.state.copy(offerResume = false),
                offerResume = false,
            ),
        )
    }

    override fun setReducedMotion(reduced: Boolean) = enqueue {
        reducedMotion = reduced
    }

    override fun setEventsLayerVisible(visible: Boolean) = enqueue {
        if (_state.value.showEventsLayer != visible) {
            _state.value = _state.value.copy(showEventsLayer = visible)
        }
    }

    override fun setPlacesLayerVisible(visible: Boolean) = enqueue {
        if (_state.value.showPlacesLayer != visible) {
            _state.value = _state.value.copy(showPlacesLayer = visible)
        }
    }

    override fun setShowIntroductions(visible: Boolean) = enqueue {
        if (_state.value.showIntroductions != visible) {
            _state.value = _state.value.copy(showIntroductions = visible)
        }
    }

    override fun dismissContentUpdatedNotice() = enqueue {
        if (_state.value.contentUpdatedNotice) {
            _state.value = _state.value.copy(contentUpdatedNotice = false)
        }
    }

    override fun retryUserData() = enqueue {
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val generation = current.contentGeneration ?: return@enqueue
        restoreFromDiskLocked(corpus, generation, preserveNoticesOnSuccessOnly = false)
    }

    override fun continueWithoutSavedSession() = enqueue {
        if (_state.value.userDataNotice != null) {
            _state.value = _state.value.copy(userDataNotice = null)
        }
    }

    override fun recordRelatedEventOpened(eventId: String) {
        if (eventId.isNotBlank()) {
            analyticsTracker.record(AnalyticsEvent.EventOpened(eventId))
        }
    }

    private fun stepBy(advance: (FollowAlongState, Story) -> FollowAlongState) = enqueue {
        val current = _state.value
        val corpus = current.corpus ?: return@enqueue
        val active = current.followAlong as? FollowAlongSession.Active ?: return@enqueue
        val next = advance(active.state, active.story)
        if (next == active.state) return@enqueue
        if (next !is FollowAlongState.Active) return@enqueue

        applyActiveStepLocked(current, next, active.story, corpus)
        cancelPendingScrubSave()
        persistSession { it.copy(bookmark = next.bookmark) }
    }

    private suspend fun handleContentState(contentState: ContentState) {
        when (contentState) {
            ContentState.Loading -> {
                // Keep last good content across brief rebuild/swap transitions (v1-app-shell-spec).
            }

            ContentState.NotInstalled, is ContentState.Error -> {
                cancelTimeLapse()
                if (_state.value.corpus != null) {
                    _state.value = LiveSessionState()
                }
            }

            is ContentState.Ready -> {
                val current = _state.value
                if (current.contentGeneration == contentState.generation) return
                if (!current.isRestored || current.corpus == null) {
                    restoreFromDiskLocked(contentState.corpus, contentState.generation)
                } else {
                    reconcileGenerationSwapLocked(contentState.corpus, contentState.generation)
                }
            }
        }
    }

    private suspend fun restoreFromDiskLocked(
        corpus: ExplorationCorpus,
        generation: Long,
        preserveNoticesOnSuccessOnly: Boolean = false,
    ) {
        val readResult = userDataRepository.observeSession().first()
        if (currentGenerationOrNull() != generation) return

        val (session, notice) = when (readResult) {
            is UserDataResult.Success -> readResult.session to null

            UserDataResult.IoFailure -> ExploreSession() to UserDataNotice.IoFailure

            UserDataResult.UnreadableData -> ExploreSession() to UserDataNotice.UnreadableData

            is UserDataResult.UnsupportedFormat ->
                ExploreSession() to UserDataNotice.UnsupportedFormat(readResult.version)
        }

        val buckets = TimelineAxis.buildBuckets(
            events = corpus.events,
            minYear = corpus.summary.minTimelinePoint,
            maxYear = corpus.summary.maxTimelinePoint,
        )

        val (restoredTime, usedFallback) = resolveTimeInBuckets(session.time, corpus, buckets)
            ?.let { it.first to it.second }
            ?: (null to true)

        val savedFocus = session.focus
        val validFocus = if (!usedFallback && restoredTime != null && savedFocus != null) {
            savedFocus.takeIf { isFocusValidAtTime(it, corpus, restoredTime) }
        } else {
            null
        }

        val highlights = when (validFocus) {
            is ExploreFocus.Place -> listOf(MapTargetRef.PlaceRef(validFocus.id))
            is ExploreFocus.Event -> listOf(MapTargetRef.EventRef(validFocus.id))
            null -> emptyList()
        }

        val followAlongSession = resolveBookmarkOnLaunch(session.bookmark, generation) ?: FollowAlongSession.Inactive
        if (currentGenerationOrNull() != generation) return

        val snapshot = restoredTime?.let { time ->
            buildExplorationSnapshot(
                corpus = corpus,
                time = time,
                openEventId = null,
                highlights = highlights,
            )
        }

        _state.value = _state.value.copy(
            contentGeneration = generation,
            corpus = corpus,
            timelineBuckets = buckets,
            exploreTime = restoredTime,
            savedFocus = validFocus,
            openedItem = null,
            openedItemRemoved = false,
            followAlong = followAlongSession,
            highlightedTargets = highlights,
            mapSnapshot = snapshot,
            userDataNotice = if (preserveNoticesOnSuccessOnly &&
                notice == null
            ) {
                _state.value.userDataNotice
            } else {
                notice
            },
            contentUpdatedNotice = false,
            pendingStoryReplace = null,
            isRestored = true,
        )

        if (buckets.isNotEmpty()) {
            val command = if (highlights.isNotEmpty()) {
                MapCameraCommand.FrameTargets(highlights, ShotSize.MEDIUM, CameraTransition.CUT)
            } else {
                MapCameraCommand.FrameWholeMap(CameraTransition.CUT)
            }
            _cameraCommands.trySend(command)
        }
    }

    private suspend fun reconcileGenerationSwapLocked(corpus: ExplorationCorpus, generation: Long) {
        cancelTimeLapse()
        val previous = _state.value
        val buckets = TimelineAxis.buildBuckets(
            events = corpus.events,
            minYear = corpus.summary.minTimelinePoint,
            maxYear = corpus.summary.maxTimelinePoint,
        )

        val (restoredTime, usedFallback) = resolveTimeInBuckets(previous.exploreTime, corpus, buckets)
            ?.let { it.first to it.second }
            ?: (null to true)

        val (nextOpenedItem, itemRemoved, contentUpdated) = when (val prevOpened = previous.openedItem) {
            null -> Triple(null, false, false)

            is OpenedItem.Event -> {
                val survives = corpus.events.any { it.id == prevOpened.eventId }
                Triple(prevOpened, !survives, survives)
            }

            is OpenedItem.Place -> {
                val survives = corpus.places.any { it.id == prevOpened.placeId }
                Triple(prevOpened, !survives, survives)
            }

            is OpenedItem.Year -> {
                val survives = buckets.any { it.yearPoint.continuousYear == prevOpened.yearPoint.continuousYear }
                Triple(prevOpened, !survives, survives)
            }
        }

        val prevFocus = previous.savedFocus
        val validFocus = if (!usedFallback && restoredTime != null && prevFocus != null) {
            prevFocus.takeIf { isFocusValidAtTime(it, corpus, restoredTime) }
        } else {
            null
        }

        val nextFollowAlong = reconcileFollowAlongSwap(previous.followAlong, generation)
        if (currentGenerationOrNull() != generation) return

        val snapshot: ResolvedMapSnapshot?
        val highlights: List<MapTargetRef>
        if (nextFollowAlong is FollowAlongSession.Active) {
            snapshot = MapSnapshotBuilder.forStoryStep(corpus, nextFollowAlong.step, nextFollowAlong.sceneEventId)
            highlights = snapshot.highlightedTargets
        } else {
            highlights = when {
                nextOpenedItem is OpenedItem.Event && !itemRemoved -> listOf(
                    MapTargetRef.EventRef(nextOpenedItem.eventId),
                )

                nextOpenedItem is OpenedItem.Place && !itemRemoved -> listOf(
                    MapTargetRef.PlaceRef(nextOpenedItem.placeId),
                )

                validFocus is ExploreFocus.Event -> listOf(MapTargetRef.EventRef(validFocus.id))

                validFocus is ExploreFocus.Place -> listOf(MapTargetRef.PlaceRef(validFocus.id))

                else -> emptyList()
            }
            val openEventId = (nextOpenedItem as? OpenedItem.Event)?.takeUnless { itemRemoved }?.eventId
            snapshot = restoredTime?.let { time ->
                buildExplorationSnapshot(corpus, time, openEventId, highlights)
            }
        }

        _state.value = previous.copy(
            contentGeneration = generation,
            corpus = corpus,
            timelineBuckets = buckets,
            exploreTime = restoredTime,
            savedFocus = validFocus,
            openedItem = nextOpenedItem,
            openedItemRemoved = itemRemoved,
            contentUpdatedNotice = contentUpdated,
            followAlong = nextFollowAlong,
            highlightedTargets = highlights,
            mapSnapshot = snapshot,
            pendingStoryReplace = null,
            isRestored = true,
        )
    }

    private suspend fun resolveBookmarkOnLaunch(
        bookmark: app.seerah.model.FollowAlongBookmark?,
        generation: Long,
    ): FollowAlongSession? {
        if (bookmark == null) return FollowAlongSession.Inactive
        val lookup = contentRepository.observeStory(bookmark.storyId)
            .first { it !is ContentLookupResult.Loading }
        return when (lookup) {
            is ContentLookupResult.Found -> {
                if (lookup.generation != generation) return null
                when (val restored = FollowAlongEngine.restoreOnRelaunch(bookmark, listOf(lookup.value))) {
                    FollowAlongState.Inactive -> FollowAlongSession.Inactive

                    is FollowAlongState.Suspended -> FollowAlongSession.Suspended(
                        restored,
                        lookup.value,
                        restored.offerResume,
                    )

                    is FollowAlongState.Active -> error("restoreOnRelaunch must not auto-start follow-along")
                }
            }

            ContentLookupResult.NotFound, is ContentLookupResult.Error, ContentLookupResult.Loading ->
                FollowAlongSession.Inactive
        }
    }

    private suspend fun reconcileFollowAlongSwap(previous: FollowAlongSession, generation: Long): FollowAlongSession =
        when (previous) {
            FollowAlongSession.Inactive -> FollowAlongSession.Inactive

            is FollowAlongSession.Active -> {
                val lookup = contentRepository.observeStory(previous.state.bookmark.storyId)
                    .first { it !is ContentLookupResult.Loading }
                val found = lookup as? ContentLookupResult.Found
                if (found != null && found.generation == generation) {
                    val restored = FollowAlongEngine.restoreOnRelaunch(previous.state.bookmark, listOf(found.value))
                    val resumed = FollowAlongEngine.resume(restored, listOf(found.value))
                    if (resumed is FollowAlongState.Active) {
                        val target = FollowAlongEngine.resolveReturnTarget(resumed, found.value)
                        if (target != null) {
                            FollowAlongSession.Active(resumed, found.value, target.step, target.sceneEventId)
                        } else {
                            FollowAlongSession.Inactive
                        }
                    } else {
                        FollowAlongSession.Inactive
                    }
                } else {
                    FollowAlongSession.Inactive
                }
            }

            is FollowAlongSession.Suspended -> {
                val lookup = contentRepository.observeStory(previous.state.bookmark.storyId)
                    .first { it !is ContentLookupResult.Loading }
                val found = lookup as? ContentLookupResult.Found
                if (found != null && found.generation == generation) {
                    when (
                        val restored = FollowAlongEngine.restoreOnRelaunch(
                            previous.state.bookmark,
                            listOf(found.value),
                        )
                    ) {
                        is FollowAlongState.Suspended -> FollowAlongSession.Suspended(
                            restored.copy(offerResume = previous.offerResume),
                            found.value,
                            previous.offerResume,
                        )

                        FollowAlongState.Inactive -> FollowAlongSession.Inactive

                        is FollowAlongState.Active -> FollowAlongSession.Inactive
                    }
                } else {
                    FollowAlongSession.Inactive
                }
            }
        }

    private fun applyActiveStepLocked(
        base: LiveSessionState,
        activeState: FollowAlongState.Active,
        story: Story,
        corpus: ExplorationCorpus,
        recordStepViewed: Boolean = true,
    ) {
        cancelTimeLapse()
        val target = FollowAlongEngine.resolveReturnTarget(activeState, story) ?: return
        analyticsTracker.setActiveMode(AnalyticsMode.STORY)
        if (recordStepViewed) {
            analyticsTracker.record(
                AnalyticsEvent.StoryStepViewed(
                    storyId = story.id,
                    stepIndex = activeState.flatIndex,
                    totalSteps = activeState.totalSteps,
                    isLastStep = activeState.flatIndex == activeState.totalSteps - 1,
                ),
            )
        }
        val stepTime = target.step.time
        val isAnimatedTimeLapse =
            stepTime is StepTime.TimeLapse && !reducedMotion &&
                stepTime.from.continuousYear < stepTime.to.continuousYear
        val initialOverride = if (isAnimatedTimeLapse) {
            TimelinePoint.fromContinuousYear(stepTime.from.continuousYear)
        } else {
            null
        }
        val snapshot = MapSnapshotBuilder.forStoryStep(
            corpus = corpus,
            step = target.step,
            sceneEventId = target.sceneEventId,
            overridePoint = initialOverride,
        )
        _state.value = base.copy(
            followAlong = FollowAlongSession.Active(activeState, story, target.step, target.sceneEventId),
            highlightedTargets = snapshot.highlightedTargets,
            mapSnapshot = snapshot,
        )
        _cameraCommands.trySend(cameraCommandForStep(target.camera))

        if (isAnimatedTimeLapse) {
            val fromContinuous = stepTime.from.continuousYear
            val toContinuous = stepTime.to.continuousYear
            val intermediatePoints = ((fromContinuous + 1)..toContinuous).map { continuous ->
                if (continuous == toContinuous) null else TimelinePoint.fromContinuousYear(continuous)
            }
            val expectedGeneration = base.contentGeneration
            val expectedBookmark = activeState.bookmark
            timeLapseJob = scope.launch {
                for (overridePt in intermediatePoints) {
                    delay(timeLapseStepDelayMillis)
                    enqueue {
                        val live = _state.value
                        val liveFa = live.followAlong as? FollowAlongSession.Active ?: return@enqueue
                        val liveCorpus = live.corpus ?: return@enqueue
                        if (live.contentGeneration != expectedGeneration || liveFa.state.bookmark != expectedBookmark) {
                            return@enqueue
                        }
                        val nextSnap = MapSnapshotBuilder.forStoryStep(
                            corpus = liveCorpus,
                            step = liveFa.step,
                            sceneEventId = liveFa.sceneEventId,
                            overridePoint = overridePt,
                        )
                        _state.value = live.copy(
                            highlightedTargets = nextSnap.highlightedTargets,
                            mapSnapshot = nextSnap,
                        )
                    }
                }
            }
        }
    }

    private fun cameraCommandForStep(camera: StepCamera): MapCameraCommand = when (camera) {
        is StepCamera.Frame -> MapCameraCommand.FrameTargets(camera.targets, camera.shot, camera.transition)

        is StepCamera.Follow -> MapCameraCommand.FollowRoute(
            routeId = camera.routeId,
            fromStationIndex = camera.fromStationIndex,
            toStationIndex = camera.toStationIndex,
            shot = camera.shot ?: ShotSize.MEDIUM,
            transition = camera.transition,
        )
    }

    private fun buildExplorationSnapshot(
        corpus: ExplorationCorpus,
        time: TimelinePoint,
        openEventId: String?,
        highlights: List<MapTargetRef>,
    ): ResolvedMapSnapshot = MapSnapshotBuilder.forExploration(
        corpus = corpus,
        query = TimelineQuery(point = time, openEventId = openEventId),
    ).copy(highlightedTargets = highlights)

    private fun resolveTimeInBuckets(
        candidate: TimelinePoint?,
        corpus: ExplorationCorpus,
        buckets: List<YearBucket>,
    ): Pair<TimelinePoint, Boolean>? {
        if (buckets.isEmpty()) return null
        if (candidate == null) return buckets.first().yearPoint to true
        val bucket = buckets.firstOrNull { it.yearPoint.continuousYear == candidate.continuousYear }
            ?: return buckets.first().yearPoint to true
        val resolved = when (candidate.precision) {
            DatePrecision.YEAR -> bucket.yearPoint

            DatePrecision.MONTH -> {
                if (candidate.month in bucket.sourcedMonths) candidate else bucket.yearPoint
            }

            DatePrecision.DAY -> {
                if (corpus.events.any { it.date.timelinePointOrNull == candidate }) {
                    candidate
                } else {
                    bucket.yearPoint
                }
            }

            DatePrecision.UNKNOWN -> bucket.yearPoint
        }
        return resolved to false
    }

    private fun isFocusValidAtTime(focus: ExploreFocus, corpus: ExplorationCorpus, time: TimelinePoint): Boolean =
        when (focus) {
            is ExploreFocus.Place -> TimeStateResolver.resolveVisiblePlaces(
                corpus = corpus,
                query = TimelineQuery(point = time),
            ).any { it.place.id == focus.id }

            is ExploreFocus.Event -> TimeStateResolver.resolveVisibleEventMarkers(
                corpus = corpus,
                query = TimelineQuery(point = time, openEventId = focus.id),
            ).any { it.event.id == focus.id }
        }

    private fun currentGenerationOrNull(): Long? =
        (contentRepository.observeContentState().value as? ContentState.Ready)?.generation

    private fun scheduleDebouncedTimeSave(time: TimelinePoint) {
        cancelPendingScrubSave()
        scrubSaveJob = scope.launch {
            delay(timeScrubDebounceMillis)
            persistSession { it.copy(time = time) }
        }
    }

    private fun cancelPendingScrubSave() {
        scrubSaveJob?.cancel()
        scrubSaveJob = null
    }

    private fun cancelTimeLapse() {
        timeLapseJob?.cancel()
        timeLapseJob = null
    }

    private suspend fun persistSession(transform: (ExploreSession) -> ExploreSession) {
        userDataRepository.updateSession(transform)
    }

    private fun enqueue(block: suspend () -> Unit) {
        actions.trySend(block)
    }
}
