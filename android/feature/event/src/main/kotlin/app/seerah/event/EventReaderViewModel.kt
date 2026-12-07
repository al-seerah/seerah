package app.seerah.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.analytics.AnalyticsEvent
import app.seerah.analytics.AnalyticsMode
import app.seerah.analytics.AnalyticsTracker
import app.seerah.analytics.TextDetailKind
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.domain.CertaintyNote
import app.seerah.domain.CertaintyNoteResolver
import app.seerah.model.EventDetail
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceReference
import app.seerah.session.FollowAlongSession
import app.seerah.session.SeerahSessionController
import app.seerah.userdata.DisplaySettings
import app.seerah.userdata.DisplaySettingsRepository
import app.seerah.userdata.DisplaySettingsResult
import app.seerah.userdata.EventReadingStatus
import app.seerah.userdata.ReadingProgressCalculator
import app.seerah.userdata.ReadingProgressRepository
import app.seerah.userdata.ReadingProgressResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/**
 * Loads lazy [EventDetail] for ([eventId], [situationId]), records D3 reading progress, tracks
 * per-block excerpt/explanation toggles, and preserves scroll/detail across content updates.
 */
@HiltViewModel(assistedFactory = EventReaderViewModel.Factory::class)
@OptIn(ExperimentalCoroutinesApi::class)
class EventReaderViewModel @AssistedInject constructor(
    @Assisted("eventId") val eventId: String,
    @Assisted("situationId") val situationId: String?,
    private val contentRepository: ContentRepository,
    private val sessionController: SeerahSessionController,
    displaySettingsRepository: DisplaySettingsRepository,
    private val progressRepository: ReadingProgressRepository,
    private val analyticsTracker: AnalyticsTracker,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("eventId") eventId: String,
            @Assisted("situationId") situationId: String?,
        ): EventReaderViewModel
    }

    private data class ReaderLocalUi(
        val expandedFullTextIds: Set<String> = emptySet(),
        val expandedExplanationIds: Set<String> = emptySet(),
        val retryCounter: Int = 0,
        val lastGoodDetail: EventDetail? = null,
        val lastGeneration: Long? = null,
        val contentUpdatedNotice: Boolean = false,
    )

    private val retryTrigger = MutableStateFlow(0)
    private val localUi = MutableStateFlow(ReaderLocalUi())
    private var lastRecordedKey: String? = null

    private val detailFlow = retryTrigger
        .flatMapLatest { contentRepository.observeEventDetail(eventId) }

    /** Live immutable state for [EventReaderRoute]. */
    val uiState: StateFlow<EventReaderUiState> = combine(
        detailFlow,
        sessionController.state,
        displaySettingsRepository.observeSettings(),
        localUi,
    ) { lookup, session, settingsResult, ui ->
        val settings = (settingsResult as? DisplaySettingsResult.Success)?.settings ?: DisplaySettings()

        val activeDetail: EventDetail?
        val generationChanged: Boolean
        val contentState: EventReaderContentState = when (lookup) {
            ContentLookupResult.Loading -> {
                activeDetail = ui.lastGoodDetail
                generationChanged = false
                if (activeDetail != null) {
                    buildReadyContent(activeDetail, session, ui)
                } else {
                    EventReaderContentState.Loading
                }
            }

            ContentLookupResult.NotFound -> {
                activeDetail = null
                generationChanged = false
                EventReaderContentState.NotFound
            }

            is ContentLookupResult.Error -> {
                activeDetail = ui.lastGoodDetail
                generationChanged = false
                if (activeDetail != null) {
                    buildReadyContent(activeDetail, session, ui)
                } else {
                    EventReaderContentState.Error
                }
            }

            is ContentLookupResult.Found -> {
                activeDetail = lookup.value
                generationChanged = ui.lastGeneration != null && ui.lastGeneration != lookup.generation
                if (ui.lastGoodDetail != lookup.value || ui.lastGeneration != lookup.generation || generationChanged) {
                    localUi.value = ui.copy(
                        lastGoodDetail = lookup.value,
                        lastGeneration = lookup.generation,
                        contentUpdatedNotice = ui.contentUpdatedNotice || generationChanged,
                    )
                }
                recordProgressOnce(lookup.value)
                buildReadyContent(lookup.value, session, ui)
            }
        }

        val storyBar = when (val fa = session.followAlong) {
            FollowAlongSession.Inactive -> null

            is FollowAlongSession.Active -> ReaderStoryBarState(
                storyTitle = fa.story.title,
                stepIndex = fa.state.flatIndex,
                totalSteps = fa.state.totalSteps,
                isPaused = false,
                canGoBack = fa.state.canGoBack,
                canGoNext = fa.state.canGoNext,
            )

            is FollowAlongSession.Suspended -> {
                val total = fa.story.chapters.sumOf { ch -> ch.scenes.sumOf { sc -> sc.steps.size } }.coerceAtLeast(1)
                val step = fa.state.bookmark.fallbackStepIndex.coerceIn(0, total - 1)
                ReaderStoryBarState(
                    storyTitle = fa.story.title,
                    stepIndex = step,
                    totalSteps = total,
                    isPaused = true,
                    canGoBack = false,
                    canGoNext = false,
                )
            }
        }

        EventReaderUiState(
            eventId = eventId,
            situationId = situationId,
            textSize = settings.readerTextSize,
            content = contentState,
            contentUpdatedNotice = ui.contentUpdatedNotice || generationChanged,
            storyBar = storyBar,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = EventReaderUiState(eventId = eventId, situationId = situationId),
    )

    fun onToggleFullNarration(baseTextId: String) {
        val current = localUi.value.expandedFullTextIds
        val expanding = baseTextId !in current
        localUi.value = localUi.value.copy(
            expandedFullTextIds = if (expanding) current + baseTextId else current - baseTextId,
        )
        if (expanding) {
            analyticsTracker.record(
                AnalyticsEvent.TextDetailOpened(
                    kind = TextDetailKind.FULL_NARRATION,
                    eventId = eventId,
                    situationId = situationId,
                    textId = baseTextId,
                ),
            )
        }
    }

    fun onToggleExplanation(textId: String) {
        val current = localUi.value.expandedExplanationIds
        val expanding = textId !in current
        localUi.value = localUi.value.copy(
            expandedExplanationIds = if (expanding) current + textId else current - textId,
        )
        if (expanding) {
            analyticsTracker.record(
                AnalyticsEvent.TextDetailOpened(
                    kind = TextDetailKind.EXPLANATION,
                    eventId = eventId,
                    situationId = situationId,
                    textId = textId,
                ),
            )
        }
    }

    fun onRetry() {
        contentRepository.retry()
        retryTrigger.value += 1
        localUi.value = localUi.value.copy(retryCounter = localUi.value.retryCounter + 1)
    }

    fun onDismissContentUpdatedNotice() {
        if (localUi.value.contentUpdatedNotice) {
            localUi.value = localUi.value.copy(contentUpdatedNotice = false)
        }
    }

    fun onNextStoryStep() = sessionController.nextStep()

    fun onPreviousStoryStep() = sessionController.previousStep()

    fun onReturnToStory() = sessionController.returnToStory()

    fun onExitStory(clearBookmark: Boolean = false) = sessionController.exitStory(clearBookmark)

    private fun recordProgressOnce(detail: EventDetail) {
        val targetSituationId = situationId?.takeIf { sitId -> detail.event.situations.any { it.id == sitId } }
        val key = if (targetSituationId != null) {
            "$eventId:$targetSituationId"
        } else if (detail.event.situations.isEmpty()) {
            eventId
        } else {
            return
        }
        if (lastRecordedKey == key) return
        lastRecordedKey = key
        if (targetSituationId != null) {
            val mode = if (sessionController.state.value.followAlong is FollowAlongSession.Active) {
                AnalyticsMode.STORY
            } else {
                AnalyticsMode.EXPLORE
            }
            analyticsTracker.record(
                AnalyticsEvent.SituationOpened(
                    eventId = eventId,
                    situationId = targetSituationId,
                    mode = mode,
                ),
            )
        }
        viewModelScope.launch {
            var becameComplete = false
            val result = progressRepository.updateProgress { progress ->
                val wasComplete = ReadingProgressCalculator.eventStatus(detail.event, progress) ==
                    EventReadingStatus.COMPLETE
                val next = if (targetSituationId != null) {
                    progress.withOpenedSituation(eventId, targetSituationId)
                } else {
                    progress.withOpenedEvent(eventId)
                }
                val isNowComplete = ReadingProgressCalculator.eventStatus(detail.event, next) ==
                    EventReadingStatus.COMPLETE
                becameComplete = !wasComplete && isNowComplete
                next
            }
            if (result is ReadingProgressResult.Success && becameComplete) {
                analyticsTracker.record(AnalyticsEvent.EventCompleted(eventId))
            }
        }
    }

    private fun buildReadyContent(
        detail: EventDetail,
        session: app.seerah.session.LiveSessionState,
        ui: ReaderLocalUi,
    ): EventReaderContentState.Ready {
        val corpus = session.corpus
        val placesById = corpus?.places?.associateBy { it.id }.orEmpty()
        val areasById = corpus?.areas?.associateBy { it.id }.orEmpty()
        val activeSituation = situationId?.let { id ->
            detail.event.situations.firstOrNull { it.id == id }
        }
        val textsById = detail.texts.associateBy { it.id }
        val orderedTexts = resolveOrderedTextsForReader(detail, activeSituation)
        val blocks = orderedTexts.map { baseText ->
            val fullText = baseText.excerptOfTextId?.let { textsById[it] }
            val expandedFull = fullText != null && baseText.id in ui.expandedFullTextIds
            val displayText = if (expandedFull) fullText else baseText
            ReaderTextBlock(
                displayText = displayText,
                isExcerptExpanded = expandedFull,
                hasFullVersion = fullText != null,
                isExplanationExpanded = displayText.id in ui.expandedExplanationIds ||
                    baseText.id in ui.expandedExplanationIds,
            )
        }

        val notes = CertaintyNoteResolver.forEvent(
            event = detail.event,
            placesById = placesById,
            areasById = areasById,
            route = detail.route,
            point = session.exploreTime,
        )
        val situationPlaceOffMap = (activeSituation?.place as? PlaceReference.Known)?.let { known ->
            placesById[known.placeId]?.location is PlaceLocation.OffMap
        } == true
        val eventPlaceOffMap = notes.any { it is CertaintyNote.OffMapLocation }

        return EventReaderContentState.Ready(
            detail = detail,
            activeSituation = activeSituation,
            textBlocks = blocks,
            certaintyNotes = notes,
            isOffMap = situationPlaceOffMap || eventPlaceOffMap,
        )
    }
}
