package app.seerah.index

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.domain.TimeStateResolver
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.Place
import app.seerah.model.SeerahEvent
import app.seerah.model.TimelinePoint
import app.seerah.session.FollowAlongSession
import app.seerah.session.LiveSessionState
import app.seerah.session.SeerahSessionController
import app.seerah.userdata.ExploreFocus
import app.seerah.userdata.ReadingProgress
import app.seerah.userdata.ReadingProgressCalculator
import app.seerah.userdata.ReadingProgressRepository
import app.seerah.userdata.ReadingProgressResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** Combines [SeerahSessionController] and [ReadingProgressRepository] into [IndexUiState]. */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class IndexViewModel @Inject constructor(
    sessionController: SeerahSessionController,
    private val progressRepository: ReadingProgressRepository,
) : ViewModel() {
    private val selectedTab = MutableStateFlow(IndexTab.PHASES)
    private val retryTrigger = MutableStateFlow(0)
    private val dismissedNotice = MutableStateFlow(false)

    private val progressFlow = retryTrigger.flatMapLatest { progressRepository.observeProgress() }

    /** Live UI state for [IndexRoute]. */
    val uiState: StateFlow<IndexUiState> = combine(
        sessionController.state,
        progressFlow,
        selectedTab,
        dismissedNotice,
    ) { session, progressResult, tab, isNoticeDismissed ->
        buildIndexUiState(session, progressResult, tab, isNoticeDismissed)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = IndexUiState(),
    )

    fun onSelectTab(tab: IndexTab) {
        selectedTab.value = tab
    }

    fun onToggleSkipPhase(phaseId: String) {
        val phase = uiState.value.phases.firstOrNull { it.phaseId == phaseId } ?: return
        if (!phase.skippable) return
        val nextSkipped = !phase.progress.isSkipped
        viewModelScope.launch {
            progressRepository.updateProgress { it.withPhaseSkipped(phaseId, nextSkipped) }
        }
    }

    fun onRetryProgress() {
        dismissedNotice.value = false
        retryTrigger.value += 1
    }

    fun onDismissProgressNotice() {
        dismissedNotice.value = true
    }

    private fun buildIndexUiState(
        session: LiveSessionState,
        progressResult: ReadingProgressResult,
        tab: IndexTab,
        isNoticeDismissed: Boolean,
    ): IndexUiState {
        val progress = when (progressResult) {
            is ReadingProgressResult.Success -> progressResult.progress

            ReadingProgressResult.IoFailure,
            ReadingProgressResult.UnreadableData,
            is ReadingProgressResult.UnsupportedFormat,
            -> ReadingProgress()
        }
        val notice = if (isNoticeDismissed) {
            null
        } else {
            when (progressResult) {
                is ReadingProgressResult.Success -> null

                ReadingProgressResult.IoFailure -> ReadingProgressNotice.IoFailure

                ReadingProgressResult.UnreadableData -> ReadingProgressNotice.UnreadableData

                is ReadingProgressResult.UnsupportedFormat ->
                    ReadingProgressNotice.UnsupportedFormat(progressResult.version)
            }
        }
        val corpus = session.corpus ?: return IndexUiState(selectedTab = tab, progressNotice = notice)
        val exploreTime = session.exploreTime
        val placesById = corpus.places.associateBy { it.id }

        val phaseSections = corpus.phases
            .sortedBy { it.order }
            .map { phase ->
                val phaseEvents = corpus.events
                    .filter { it.phaseId == phase.id }
                    .sortedWith(compareBy({ it.date.timelinePointOrNull }, { it.order }, { it.id }))
                val summary = ReadingProgressCalculator.phaseProgress(phase, phaseEvents, progress)
                IndexPhaseSection(
                    phaseId = phase.id,
                    title = phase.title,
                    skippable = phase.skippable,
                    progress = summary,
                    events = phaseEvents.map { event ->
                        IndexEventItem(
                            event = event,
                            status = ReadingProgressCalculator.eventStatus(event, progress),
                            isOffMap = event.isOffMap(placesById),
                            isLocationUnknown = event.where is EventLocation.Unknown,
                        )
                    },
                )
            }

        val routesByEvent = corpus.routes.associateBy { it.eventId }
        val placeItems = corpus.places
            .map { place ->
                val name = resolveActivePlaceName(place, exploreTime)
                val relatedCount = corpus.events.count { event ->
                    when (val where = event.where) {
                        is EventLocation.SinglePlace -> where.placeId == place.id

                        is EventLocation.MultiPlace -> place.id in where.placeIds

                        is EventLocation.RouteTarget -> routesByEvent[event.id]?.stationPlaceIds?.contains(place.id) ==
                            true

                        is EventLocation.AreaTarget, EventLocation.Unknown -> false
                    }
                }
                IndexPlaceItem(
                    placeId = place.id,
                    activeName = name,
                    relatedEventCount = relatedCount,
                    isOffMap = place.location.isOffMapLocation(),
                    isUnknownLocation = place.location.isUnknownLocation(),
                )
            }
            .sortedWith(compareBy({ it.activeName }, { it.placeId }))

        return IndexUiState(
            selectedTab = tab,
            hasEmptyBounds = session.isRestored && session.timelineBuckets.isEmpty(),
            exploreTime = exploreTime,
            resumeItem = resolveResumeItem(session, corpus, exploreTime, placesById),
            phases = phaseSections,
            places = placeItems,
            progressNotice = notice,
        )
    }

    private fun resolveResumeItem(
        session: LiveSessionState,
        corpus: ExplorationCorpus,
        exploreTime: TimelinePoint?,
        placesById: Map<String, Place>,
    ): IndexResumeItem? {
        when (val fa = session.followAlong) {
            is FollowAlongSession.Active -> {
                val chapterTitle = fa.story.chapters.firstOrNull { it.id == fa.state.bookmark.chapterId }?.title
                return IndexResumeItem.StoryBookmark(fa.story.id, fa.story.title, chapterTitle)
            }

            is FollowAlongSession.Suspended -> {
                val chapterTitle = fa.story.chapters.firstOrNull { it.id == fa.state.bookmark.chapterId }?.title
                return IndexResumeItem.StoryBookmark(fa.story.id, fa.story.title, chapterTitle)
            }

            FollowAlongSession.Inactive -> Unit
        }
        return when (val focus = session.savedFocus) {
            is ExploreFocus.Event -> corpus.events.firstOrNull { it.id == focus.id }?.let {
                IndexResumeItem.SavedEvent(it)
            }

            is ExploreFocus.Place -> placesById[focus.id]?.let { place ->
                IndexResumeItem.SavedPlace(place.id, resolveActivePlaceName(place, exploreTime))
            }

            null -> null
        }
    }

    private fun resolveActivePlaceName(place: Place, time: TimelinePoint?): String = if (time != null) {
        TimeStateResolver.resolvePlaceState(place, time)?.name
            ?: place.states.lastOrNull()?.name
            ?: place.id
    } else {
        place.states.lastOrNull()?.name ?: place.id
    }

    private fun SeerahEvent.isOffMap(placesById: Map<String, Place>): Boolean = when (val w = where) {
        is EventLocation.SinglePlace -> placesById[w.placeId]?.location?.isOffMapLocation() == true
        is EventLocation.MultiPlace -> w.placeIds.all { placesById[it]?.location?.isOffMapLocation() == true }
        else -> false
    }
}
