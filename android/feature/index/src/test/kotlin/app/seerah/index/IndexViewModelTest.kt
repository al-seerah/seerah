package app.seerah.index

import app.seerah.domain.TimelineAxis
import app.seerah.model.ExplorationCorpus
import app.seerah.model.TimelinePoint
import app.seerah.session.LiveSessionState
import app.seerah.session.MapCameraCommand
import app.seerah.session.SeerahSessionController
import app.seerah.testing.FakeReadingProgressRepository
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleExplorationCorpus
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.userdata.EventReadingStatus
import app.seerah.userdata.ExploreFocus
import app.seerah.userdata.ReadingProgress
import app.seerah.userdata.ReadingProgressResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IndexViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val progressRepo = FakeReadingProgressRepository()

    @Test
    fun calculatesD3ProgressMarksAndPlacesDirectory() = runTest {
        val progress = ReadingProgress()
            .withOpenedEvent("example-intro-event")
            .withOpenedSituation("example-rich-event", "sit-alpha")
        val progressStore = FakeReadingProgressRepository(progress)
        val viewModel = collectedViewModel(
            session = fakeSession(exampleRichExplorationCorpus()),
            progressStore = progressStore,
        )
        val state = settled(viewModel)

        assertEquals(2, state.phases.size)
        val phase1 = state.phases[0]
        assertEquals(1, phase1.progress.completedEvents)
        assertEquals(100, phase1.progress.percentage)
        assertEquals(EventReadingStatus.COMPLETE, phase1.events.first().status)

        val phase2 = state.phases[1]
        assertEquals(0, phase2.progress.completedEvents)
        assertEquals(0, phase2.progress.percentage)
        val richItem = phase2.events.first()
        assertEquals(EventReadingStatus.IN_PROGRESS, richItem.status)
        assertTrue(richItem.isOffMap)

        assertEquals(2, state.places.size)
        assertTrue(state.places.any { it.placeId == "example-offmap-place" && it.isOffMap })
        assertTrue(state.places.any { it.placeId == "example-port" && !it.isOffMap })
    }

    @Test
    fun skipPhaseOnlyUpdatesSkippablePhasesAndTabsSwitchCleanly() = runTest {
        val viewModel = collectedViewModel(session = fakeSession(exampleRichExplorationCorpus()))
        settled(viewModel)

        viewModel.onToggleSkipPhase("phase-intro")
        runCurrent()
        assertTrue(viewModel.uiState.value.phases[0].progress.isSkipped)

        viewModel.onToggleSkipPhase("phase-main")
        runCurrent()
        assertFalse(viewModel.uiState.value.phases[1].progress.isSkipped)

        viewModel.onSelectTab(IndexTab.PLACES)
        runCurrent()
        assertEquals(IndexTab.PLACES, viewModel.uiState.value.selectedTab)
    }

    @Test
    fun progressReadFailure_surfacesNonBlockingNoticeAndRetries() = runTest {
        progressRepo.readFailure = ReadingProgressResult.IoFailure
        val viewModel = collectedViewModel(session = fakeSession(exampleRichExplorationCorpus()))
        assertIs<ReadingProgressNotice.IoFailure>(settled(viewModel).progressNotice)

        progressRepo.readFailure = null
        viewModel.onRetryProgress()
        assertNull(settled(viewModel).progressNotice)
    }

    @Test
    fun savedFocusInSession_populatesResumeCard() = runTest {
        val corpus = exampleExplorationCorpus()
        val session = fakeSession(
            corpus = corpus,
            savedFocus = ExploreFocus.Event("example-first-event"),
        )
        val viewModel = collectedViewModel(session = session)
        val resume = assertIs<IndexResumeItem.SavedEvent>(settled(viewModel).resumeItem)
        assertEquals("example-first-event", resume.event.id)
    }

    private fun fakeSession(corpus: ExplorationCorpus, savedFocus: ExploreFocus? = null): FakeSessionController {
        val buckets = TimelineAxis.buildBuckets(
            events = corpus.events,
            minYear = corpus.summary.minTimelinePoint,
            maxYear = corpus.summary.maxTimelinePoint,
        )
        return FakeSessionController(
            LiveSessionState(
                contentGeneration = corpus.summary.generation,
                corpus = corpus,
                timelineBuckets = buckets,
                exploreTime = corpus.summary.minTimelinePoint,
                savedFocus = savedFocus,
                isRestored = true,
            ),
        )
    }

    private fun TestScope.collectedViewModel(
        session: FakeSessionController,
        progressStore: FakeReadingProgressRepository = progressRepo,
    ): IndexViewModel {
        val vm = IndexViewModel(session, progressStore)
        backgroundScope.launch { vm.uiState.collect {} }
        return vm
    }

    private fun TestScope.settled(viewModel: IndexViewModel): IndexUiState {
        runCurrent()
        return viewModel.uiState.value
    }

    private class FakeSessionController(initial: LiveSessionState) : SeerahSessionController {
        override val state = MutableStateFlow(initial)
        override val cameraCommands: Flow<MapCameraCommand> = emptyFlow()
        override fun start() = Unit
        override fun pickTime(point: TimelinePoint, fromScrub: Boolean) = Unit
        override fun openEvent(eventId: String) = Unit
        override fun openPlace(placeId: String) = Unit
        override fun openYear(yearPoint: TimelinePoint) = Unit
        override fun closePanel() = Unit
        override fun startStoryForEvent(eventId: String, confirmReplace: Boolean) = Unit
        override fun confirmReplaceStory() = Unit
        override fun dismissReplaceStory() = Unit
        override fun nextStep() = Unit
        override fun previousStep() = Unit
        override fun pauseByExploring() = Unit
        override fun returnToStory() = Unit
        override fun exitStory(clearBookmark: Boolean) = Unit
        override fun resumeOnLaunch() = Unit
        override fun dismissResumeOffer() = Unit
        override fun setReducedMotion(reduced: Boolean) = Unit
        override fun setEventsLayerVisible(visible: Boolean) = Unit
        override fun setPlacesLayerVisible(visible: Boolean) = Unit
        override fun setShowIntroductions(visible: Boolean) = Unit
        override fun dismissContentUpdatedNotice() = Unit
        override fun retryUserData() = Unit
        override fun continueWithoutSavedSession() = Unit
        override fun recordRelatedEventOpened(eventId: String) = Unit
    }
}
