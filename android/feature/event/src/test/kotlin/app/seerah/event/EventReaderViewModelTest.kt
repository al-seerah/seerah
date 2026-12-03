package app.seerah.event

import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.content.ContentState
import app.seerah.content.PackageFailure
import app.seerah.domain.TimelineAxis
import app.seerah.model.EventDetail
import app.seerah.model.ExplorationCorpus
import app.seerah.model.Story
import app.seerah.model.TextKind
import app.seerah.model.TimelinePoint
import app.seerah.session.LiveSessionState
import app.seerah.session.MapCameraCommand
import app.seerah.session.SeerahSessionController
import app.seerah.testing.FakeDisplaySettingsRepository
import app.seerah.testing.FakeReadingProgressRepository
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleRichEventDetail
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.userdata.DisplaySettings
import app.seerah.userdata.ReaderTextSize
import app.seerah.userdata.ReadingProgressResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventReaderViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun ordersOriginalTextsBeforeEditorialAndDetectsOffMap() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val detail = exampleRichEventDetail()
        val contentRepo = FakeContentRepository(
            initialDetail = ContentLookupResult.Found(detail, generation = 1L),
        )
        val viewModel = EventReaderViewModel(
            eventId = detail.event.id,
            situationId = null,
            contentRepository = contentRepo,
            sessionController = fakeSession(corpus),
            displaySettingsRepository = FakeDisplaySettingsRepository(),
            progressRepository = FakeReadingProgressRepository(),
        )
        val job = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        val ready = assertIs<EventReaderContentState.Ready>(viewModel.uiState.value.content)
        assertTrue(ready.isOffMap)
        assertEquals(
            listOf(TextKind.QURAN, TextKind.HADITH, TextKind.EDITORIAL),
            ready.textBlocks.map { it.displayText.kind },
        )
        val excerptBlock = ready.textBlocks[1]
        assertEquals("example-excerpt-1", excerptBlock.displayText.id)
        assertTrue(excerptBlock.hasFullVersion)
        assertFalse(excerptBlock.isExcerptExpanded)
        assertFalse(excerptBlock.isExplanationExpanded)
        job.cancel()
    }

    @Test
    fun togglesFullNarrationExplanationAndReactiveTextSize() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val detail = exampleRichEventDetail()
        val settingsRepo = FakeDisplaySettingsRepository(DisplaySettings(readerTextSize = ReaderTextSize.SMALL))
        val viewModel = EventReaderViewModel(
            eventId = detail.event.id,
            situationId = "sit-alpha",
            contentRepository = FakeContentRepository(ContentLookupResult.Found(detail, generation = 1L)),
            sessionController = fakeSession(corpus),
            displaySettingsRepository = settingsRepo,
            progressRepository = FakeReadingProgressRepository(),
        )
        val job = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        assertEquals(ReaderTextSize.SMALL, viewModel.uiState.value.textSize)

        viewModel.onToggleFullNarration("example-excerpt-1")
        viewModel.onToggleExplanation("example-narration-full")
        settingsRepo.updateSettings { it.copy(readerTextSize = ReaderTextSize.EXTRA_LARGE) }
        runCurrent()

        assertEquals(ReaderTextSize.EXTRA_LARGE, viewModel.uiState.value.textSize)
        val ready = assertIs<EventReaderContentState.Ready>(viewModel.uiState.value.content)
        val narrationBlock = ready.textBlocks[1]
        assertEquals("example-narration-full", narrationBlock.displayText.id)
        assertTrue(narrationBlock.isExcerptExpanded)
        assertTrue(narrationBlock.isExplanationExpanded)
        job.cancel()
    }

    @Test
    fun recordsProgressOnlyForSingleScreenEventsOrOpenedSituationsPerD3() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val multiDetail = exampleRichEventDetail()
        val singleEvent = corpus.events.first { it.id == "example-intro-event" }
        val singleDetail = EventDetail(
            event = singleEvent,
            texts = multiDetail.texts.take(1),
            sources = corpus.sources,
        )

        // Opening overview of multi-situation event does not mark the event complete.
        val overviewProgress = FakeReadingProgressRepository()
        val overviewVm = EventReaderViewModel(
            eventId = multiDetail.event.id,
            situationId = null,
            contentRepository = FakeContentRepository(ContentLookupResult.Found(multiDetail, generation = 1L)),
            sessionController = fakeSession(corpus),
            displaySettingsRepository = FakeDisplaySettingsRepository(),
            progressRepository = overviewProgress,
        )
        val overviewJob = backgroundScope.launch { overviewVm.uiState.collect() }
        runCurrent()
        val overviewStored = assertIs<ReadingProgressResult.Success>(overviewProgress.observeProgress().first())
        assertFalse(multiDetail.event.id in overviewStored.progress.openedEventIds)
        overviewJob.cancel()

        // Opening a specific situation records that situation.
        val situationProgress = FakeReadingProgressRepository()
        val situationVm = EventReaderViewModel(
            eventId = multiDetail.event.id,
            situationId = "sit-alpha",
            contentRepository = FakeContentRepository(ContentLookupResult.Found(multiDetail, generation = 1L)),
            sessionController = fakeSession(corpus),
            displaySettingsRepository = FakeDisplaySettingsRepository(),
            progressRepository = situationProgress,
        )
        val situationJob = backgroundScope.launch { situationVm.uiState.collect() }
        runCurrent()
        val sitStored = assertIs<ReadingProgressResult.Success>(situationProgress.observeProgress().first())
        assertTrue("sit-alpha" in sitStored.progress.openedSituationsByEvent[multiDetail.event.id].orEmpty())
        situationJob.cancel()

        // Opening an event with no situations marks it complete.
        val singleProgress = FakeReadingProgressRepository()
        val singleVm = EventReaderViewModel(
            eventId = singleEvent.id,
            situationId = null,
            contentRepository = FakeContentRepository(ContentLookupResult.Found(singleDetail, generation = 1L)),
            sessionController = fakeSession(corpus),
            displaySettingsRepository = FakeDisplaySettingsRepository(),
            progressRepository = singleProgress,
        )
        val singleJob = backgroundScope.launch { singleVm.uiState.collect() }
        runCurrent()
        val singleStored = assertIs<ReadingProgressResult.Success>(singleProgress.observeProgress().first())
        assertTrue(singleEvent.id in singleStored.progress.openedEventIds)
        singleJob.cancel()
    }

    @Test
    fun preservesLastGoodDetailAcrossReloadAndSignalsUpdateNoticeAndRetry() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val detail = exampleRichEventDetail()
        val contentRepo = FakeContentRepository(
            initialDetail = ContentLookupResult.Error(PackageFailure.IoFailure("io")),
        )
        val viewModel = EventReaderViewModel(
            eventId = detail.event.id,
            situationId = null,
            contentRepository = contentRepo,
            sessionController = fakeSession(corpus),
            displaySettingsRepository = FakeDisplaySettingsRepository(),
            progressRepository = FakeReadingProgressRepository(),
        )
        val job = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        assertIs<EventReaderContentState.Error>(viewModel.uiState.value.content)

        viewModel.onRetry()
        assertEquals(1, contentRepo.retryCount)
        contentRepo.detailFlow.value = ContentLookupResult.Found(detail, generation = 1L)
        runCurrent()
        assertIs<EventReaderContentState.Ready>(viewModel.uiState.value.content)
        assertFalse(viewModel.uiState.value.contentUpdatedNotice)

        // Transient Loading keeps lastGoodDetail rendered.
        contentRepo.detailFlow.value = ContentLookupResult.Loading
        runCurrent()
        assertIs<EventReaderContentState.Ready>(viewModel.uiState.value.content)

        // New generation triggers update notice banner.
        contentRepo.detailFlow.value = ContentLookupResult.Found(detail, generation = 2L)
        runCurrent()
        assertTrue(viewModel.uiState.value.contentUpdatedNotice)

        viewModel.onDismissContentUpdatedNotice()
        runCurrent()
        assertFalse(viewModel.uiState.value.contentUpdatedNotice)

        // Item deleted in newer content shows NotFound.
        contentRepo.detailFlow.value = ContentLookupResult.NotFound
        runCurrent()
        assertIs<EventReaderContentState.NotFound>(viewModel.uiState.value.content)
        assertNull((viewModel.uiState.value.content as? EventReaderContentState.Ready))
        job.cancel()
    }

    private class FakeContentRepository(initialDetail: ContentLookupResult<EventDetail>) : ContentRepository {
        val detailFlow = MutableStateFlow(initialDetail)
        var retryCount: Int = 0
            private set

        override fun observeContentState(): MutableStateFlow<ContentState> = MutableStateFlow(ContentState.Loading)

        override fun observeEventDetail(eventId: String): Flow<ContentLookupResult<EventDetail>> = detailFlow

        override fun observeStory(storyId: String): Flow<ContentLookupResult<Story>> = emptyFlow()

        override fun observeStoriesForEvent(eventId: String): Flow<ContentLookupResult<List<Story>>> = emptyFlow()

        override fun retry() {
            retryCount++
        }
    }

    private fun fakeSession(corpus: ExplorationCorpus): SeerahSessionController {
        val buckets = TimelineAxis.buildBuckets(
            events = corpus.events,
            minYear = corpus.summary.minTimelinePoint,
            maxYear = corpus.summary.maxTimelinePoint,
        )
        val stateFlow = MutableStateFlow(
            LiveSessionState(
                contentGeneration = corpus.summary.generation,
                corpus = corpus,
                timelineBuckets = buckets,
                exploreTime = corpus.summary.minTimelinePoint,
                isRestored = true,
            ),
        )
        return object : SeerahSessionController {
            override val state = stateFlow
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
            override fun exitStory() = Unit
            override fun resumeOnLaunch() = Unit
            override fun dismissResumeOffer() = Unit
            override fun setEventsLayerVisible(visible: Boolean) = Unit
            override fun setPlacesLayerVisible(visible: Boolean) = Unit
            override fun setShowIntroductions(visible: Boolean) = Unit
            override fun dismissContentUpdatedNotice() = Unit
            override fun retryUserData() = Unit
            override fun continueWithoutSavedSession() = Unit
        }
    }
}
