package app.seerah.explore

import app.cash.turbine.test
import app.seerah.content.ContentLookupResult
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.domain.FollowAlongEngine
import app.seerah.domain.TimelineQuery
import app.seerah.map.MapCameraRequest
import app.seerah.model.CalendarAxis
import app.seerah.model.ContentPackageSummary
import app.seerah.model.ContentText
import app.seerah.model.EventDepth
import app.seerah.model.EventDetail
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.GeoPoint
import app.seerah.model.HistoricalDate
import app.seerah.model.KnownAccuracy
import app.seerah.model.MapTargetRef
import app.seerah.model.Phase
import app.seerah.model.Place
import app.seerah.model.PlaceKind
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceState
import app.seerah.model.SeerahEvent
import app.seerah.model.StateStart
import app.seerah.model.TextKind
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility
import app.seerah.session.FollowAlongSession
import app.seerah.session.LiveSessionState
import app.seerah.session.MapCameraCommand
import app.seerah.session.OpenedItem
import app.seerah.session.SeerahSessionController
import app.seerah.testing.FakeContentRepository
import app.seerah.testing.FakePackageStorage
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleInstalledPackageInfo
import app.seerah.testing.exampleMapMetadata
import app.seerah.testing.exampleRichStory
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private class FakeSessionController : SeerahSessionController {
        val mutableState = MutableStateFlow(LiveSessionState())
        val mutableCameraCommands = MutableSharedFlow<MapCameraCommand>(extraBufferCapacity = 8)
        val pickedTimes = mutableListOf<Pair<TimelinePoint, Boolean>>()
        val openedEvents = mutableListOf<String>()
        val openedPlaces = mutableListOf<String>()
        var nextCalls = 0
        var prevCalls = 0
        var pauseCalls = 0
        var returnCalls = 0
        val exitCalls = mutableListOf<Boolean>()
        var resumeCalls = 0
        var dismissResumeCalls = 0
        val reducedMotionValues = mutableListOf<Boolean>()

        override val state: StateFlow<LiveSessionState> = mutableState.asStateFlow()
        override val cameraCommands: Flow<MapCameraCommand> = mutableCameraCommands

        override fun start() = Unit
        override fun pickTime(point: TimelinePoint, fromScrub: Boolean) {
            pickedTimes += point to fromScrub
            mutableState.value = mutableState.value.copy(exploreTime = point)
        }
        override fun openEvent(eventId: String) {
            openedEvents += eventId
            mutableState.value = mutableState.value.copy(openedItem = OpenedItem.Event(eventId))
        }
        override fun openPlace(placeId: String) {
            openedPlaces += placeId
            mutableState.value = mutableState.value.copy(openedItem = OpenedItem.Place(placeId))
        }
        override fun openYear(yearPoint: TimelinePoint) {
            mutableState.value = mutableState.value.copy(openedItem = OpenedItem.Year(yearPoint))
        }
        override fun closePanel() {
            mutableState.value = mutableState.value.copy(openedItem = null)
        }
        override fun startStoryForEvent(eventId: String, confirmReplace: Boolean) = Unit
        override fun confirmReplaceStory() = Unit
        override fun dismissReplaceStory() = Unit
        override fun nextStep() {
            nextCalls++
        }
        override fun previousStep() {
            prevCalls++
        }
        override fun pauseByExploring() {
            pauseCalls++
        }
        override fun returnToStory() {
            returnCalls++
        }
        override fun exitStory(clearBookmark: Boolean) {
            exitCalls += clearBookmark
        }
        override fun resumeOnLaunch() {
            resumeCalls++
        }
        override fun dismissResumeOffer() {
            dismissResumeCalls++
        }
        override fun setReducedMotion(reduced: Boolean) {
            reducedMotionValues += reduced
        }
        override fun setEventsLayerVisible(visible: Boolean) {
            mutableState.value = mutableState.value.copy(showEventsLayer = visible)
        }
        override fun setPlacesLayerVisible(visible: Boolean) {
            mutableState.value = mutableState.value.copy(showPlacesLayer = visible)
        }
        override fun setShowIntroductions(visible: Boolean) {
            mutableState.value = mutableState.value.copy(showIntroductions = visible)
        }
        override fun dismissContentUpdatedNotice() = Unit
        override fun retryUserData() = Unit
        override fun continueWithoutSavedSession() = Unit
        override fun recordRelatedEventOpened(eventId: String) = Unit
    }

    private val year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1)
    private val year2Ah = TimelinePoint(CalendarAxis.HIJRI, year = 2)

    private fun syntheticCorpus(): ExplorationCorpus {
        val place = Place(
            id = "place-a",
            kind = PlaceKind.SETTLEMENT,
            location = PlaceLocation.OnMap(KnownAccuracy.EXACT, GeoPoint(20.62, 58.91)),
            visibility = Visibility.ALWAYS,
            prominence = 1,
            states = listOf(PlaceState(StateStart.Baseline, "مكان أ", exists = true)),
        )
        val event1 = SeerahEvent(
            id = "event-1",
            phaseId = "phase-1",
            order = 1,
            kind = EventKind.CALL,
            depth = EventDepth.MEDIUM,
            title = "حدث أول",
            date = HistoricalDate.Year(year1Ah),
            where = EventLocation.SinglePlace("place-a", KnownAccuracy.EXACT),
            visibility = Visibility.ALWAYS,
            prominence = 1,
        )
        val event2 = SeerahEvent(
            id = "event-2",
            phaseId = "phase-1",
            order = 2,
            kind = EventKind.FOUNDING,
            depth = EventDepth.BRIEF,
            title = "حدث ثان",
            date = HistoricalDate.Year(year2Ah),
            where = EventLocation.SinglePlace("place-a", KnownAccuracy.EXACT),
            visibility = Visibility.ALWAYS,
            prominence = 1,
        )
        return ExplorationCorpus(
            summary = ContentPackageSummary(1, "0.0.1-test", 1, 1L, year1Ah, year2Ah),
            phases = listOf(Phase("phase-1", 1, "مرحلة للمعاينة")),
            sources = emptyMap(),
            places = listOf(place),
            areas = emptyList(),
            routes = emptyList(),
            events = listOf(event1, event2),
            storySummaries = emptyList(),
        )
    }

    @Test
    fun uiState_combinesSessionMapAndEventDetail_andForwardsActions() = runTest {
        val tempDir = createTempDirectory("map-pkg-test").toFile()
        File(tempDir, "base.pmtiles").writeBytes(byteArrayOf(1))
        File(tempDir, "relief.pmtiles").writeBytes(byteArrayOf(2))

        val session = FakeSessionController()
        val content = FakeContentRepository()
        val storage = FakePackageStorage()
        val corpus = syntheticCorpus()

        content.setEventDetailResult(
            "event-1",
            ContentLookupResult.Found(EventDetail(event = corpus.events[0]), generation = 1L),
        )
        storage.setInstalledState(
            PackageKind.MAP,
            InstalledPackageState.Installed(
                exampleInstalledPackageInfo(PackageKind.MAP).copy(dataDirPath = tempDir.absolutePath),
            ),
        )
        storage.activeMapMetadataResult = PackageResult.Success(exampleMapMetadata())

        val viewModel = ExploreViewModel(session, content, storage)
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }

        val snapshot = app.seerah.domain.MapSnapshotBuilder.forExploration(corpus, TimelineQuery(year1Ah))
        session.mutableState.value = LiveSessionState(
            contentGeneration = 1L,
            corpus = corpus,
            timelineBuckets = listOf(
                app.seerah.domain.YearBucket(year1Ah, emptyList(), true),
                app.seerah.domain.YearBucket(year2Ah, emptyList(), true),
            ),
            exploreTime = year1Ah,
            mapSnapshot = snapshot,
            followAlong = FollowAlongSession.Inactive,
            isRestored = true,
        )
        runCurrent()

        val initial = viewModel.uiState.value
        assertTrue(initial.isRestored)
        assertNotNull(initial.activeMap)
        assertFalse(initial.isMapUnavailable)
        assertTrue(initial.canJumpNextEventYear)
        assertFalse(initial.canJumpPreviousEventYear)
        assertEquals(1, initial.mapScene.places.size)

        viewModel.onJumpNextEventYear()
        runCurrent()
        assertEquals(year2Ah, session.pickedTimes.last().first)

        viewModel.onMapTap(MapTargetRef.EventRef("event-1"))
        runCurrent()
        assertEquals(listOf("event-1"), session.openedEvents)
        assertEquals("event-1", viewModel.uiState.value.openedEventDetail?.event?.id)

        viewModel.cameraRequests.test {
            session.mutableCameraCommands.emit(
                MapCameraCommand.FrameTargets(
                    listOf(MapTargetRef.PlaceRef("place-a")),
                    app.seerah.model.ShotSize.CLOSE,
                ),
            )
            assertTrue(awaitItem() is MapCameraRequest.FramePoints)
            cancelAndIgnoreRemainingEvents()
        }

        collector.cancel()
        tempDir.deleteRecursively()
    }

    @Test
    fun storySession_resolvesPanelTextsAndForwardsControlsAndReducedMotion() = runTest {
        val session = FakeSessionController()
        val content = FakeContentRepository()
        val storage = FakePackageStorage()
        val corpus = syntheticCorpus()
        val richStory = exampleRichStory()
        val storyEventDetail = app.seerah.testing.exampleRichEventDetail()
        content.setEventDetailResult(
            "example-rich-event",
            ContentLookupResult.Found(storyEventDetail, generation = 1L),
        )

        val viewModel = ExploreViewModel(session, content, storage)
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }

        val started = FollowAlongEngine.start(richStory)
        val firstScene = richStory.chapters.first().scenes.first()
        session.mutableState.value = LiveSessionState(
            contentGeneration = 1L,
            corpus = corpus,
            exploreTime = year1Ah,
            followAlong = FollowAlongSession.Active(
                story = richStory,
                state = started,
                sceneEventId = firstScene.eventId,
                step = firstScene.steps.first(),
            ),
            isRestored = true,
        )
        runCurrent()

        val ui = viewModel.uiState.value
        assertEquals("المشهد التجريبي الأول", ui.activeStorySceneTitle)
        assertEquals("الفصل التجريبي الأول", ui.activeStoryChapterTitle)
        assertEquals(listOf("example-verse-1", "example-editorial-2"), ui.activeStoryTexts.map { it.id })

        viewModel.onSetReducedMotion(true)
        viewModel.onNextStoryStep()
        viewModel.onPreviousStoryStep()
        viewModel.onPauseStoryByExploring()
        viewModel.onReturnToStory()
        viewModel.onExitStory(clearBookmark = true)
        viewModel.onResumeStoryOnLaunch()
        viewModel.onDismissResumeOffer()

        assertEquals(listOf(true), session.reducedMotionValues)
        assertEquals(1, session.nextCalls)
        assertEquals(1, session.prevCalls)
        assertEquals(1, session.pauseCalls)
        assertEquals(1, session.returnCalls)
        assertEquals(listOf(true), session.exitCalls)
        assertEquals(1, session.resumeCalls)
        assertEquals(1, session.dismissResumeCalls)
        collector.cancel()
    }
}
