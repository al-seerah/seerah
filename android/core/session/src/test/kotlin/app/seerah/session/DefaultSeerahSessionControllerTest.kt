package app.seerah.session

import app.cash.turbine.test
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentState
import app.seerah.domain.FollowAlongState
import app.seerah.domain.SnapshotTime
import app.seerah.model.CalendarAxis
import app.seerah.model.CameraTransition
import app.seerah.model.ContentPackageSummary
import app.seerah.model.EventDepth
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.FollowAlongBookmark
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
import app.seerah.model.ShotSize
import app.seerah.model.StateStart
import app.seerah.model.StepCamera
import app.seerah.model.StepPanel
import app.seerah.model.StepTime
import app.seerah.model.Story
import app.seerah.model.StoryChapter
import app.seerah.model.StoryScene
import app.seerah.model.StoryStep
import app.seerah.model.StorySummary
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility
import app.seerah.testing.FakeContentRepository
import app.seerah.testing.FakeUserDataRepository
import app.seerah.testing.MainDispatcherRule
import app.seerah.userdata.ExploreFocus
import app.seerah.userdata.ExploreSession
import app.seerah.userdata.UserDataRepository
import app.seerah.userdata.UserDataResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSeerahSessionControllerTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private class RecordingUserDataRepository(initialSession: ExploreSession = ExploreSession()) : UserDataRepository {
        val delegate = FakeUserDataRepository(initialSession)
        var updateCalls = 0
            private set

        override fun observeSession() = delegate.observeSession()

        override suspend fun updateSession(transform: (ExploreSession) -> ExploreSession): UserDataResult {
            updateCalls += 1
            return delegate.updateSession(transform)
        }

        suspend fun currentSession(): ExploreSession =
            (delegate.observeSession().first() as UserDataResult.Success).session
    }

    private val year1Bh = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 1)
    private val year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1)
    private val year2Ah = TimelinePoint(CalendarAxis.HIJRI, year = 2)
    private val month2Year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1, month = 2)
    private val day5Month2Year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1, month = 2, day = 5)
    private val year3Ah = TimelinePoint(CalendarAxis.HIJRI, year = 3)

    private fun syntheticPlace(
        id: String,
        lat: Double = 20.62,
        lon: Double = 58.91,
        location: PlaceLocation = PlaceLocation.OnMap(KnownAccuracy.EXACT, GeoPoint(lat, lon)),
        start: StateStart = StateStart.Baseline,
    ) = Place(
        id = id,
        kind = PlaceKind.SETTLEMENT,
        location = location,
        visibility = Visibility.ALWAYS,
        prominence = 1,
        states = listOf(PlaceState(start, "Synthetic $id", exists = true)),
    )

    private fun syntheticCorpus(
        generation: Long = 1L,
        includeDayEventInYear1: Boolean = true,
        eventYear: TimelinePoint = day5Month2Year1Ah,
        includeSecondPlace: Boolean = true,
        includeEvent2: Boolean = false,
        emptyBounds: Boolean = false,
    ): ExplorationCorpus {
        val places = buildList {
            add(syntheticPlace("place-a", lat = 20.60, lon = 58.90))
            if (includeSecondPlace) {
                add(syntheticPlace("place-b", lat = 20.65, lon = 58.95, start = StateStart.Dated(year1Ah)))
            }
        }
        val events = buildList {
            if (includeDayEventInYear1) {
                add(
                    SeerahEvent(
                        id = "event-1",
                        phaseId = "phase-1",
                        order = 1,
                        kind = EventKind.CALL,
                        depth = EventDepth.MEDIUM,
                        title = "Synthetic event one",
                        date = when (eventYear.precision) {
                            app.seerah.model.DatePrecision.YEAR -> HistoricalDate.Year(eventYear)
                            app.seerah.model.DatePrecision.MONTH -> HistoricalDate.Month(eventYear)
                            app.seerah.model.DatePrecision.DAY -> HistoricalDate.Day(eventYear)
                            app.seerah.model.DatePrecision.UNKNOWN -> HistoricalDate.Unknown()
                        },
                        where = EventLocation.SinglePlace("place-a", KnownAccuracy.EXACT),
                        visibility = Visibility.ALWAYS,
                        prominence = 1,
                    ),
                )
            }
            if (includeEvent2) {
                add(
                    SeerahEvent(
                        id = "event-2",
                        phaseId = "phase-1",
                        order = 2,
                        kind = EventKind.FOUNDING,
                        depth = EventDepth.BRIEF,
                        title = "Synthetic event two",
                        date = HistoricalDate.Year(year3Ah),
                        where = EventLocation.SinglePlace("place-b", KnownAccuracy.EXACT),
                        visibility = Visibility.ALWAYS,
                        prominence = 1,
                    ),
                )
            }
        }
        return ExplorationCorpus(
            summary = ContentPackageSummary(
                contentSchema = 1,
                contentVersion = "0.0.$generation-test",
                packageVersion = generation.toInt(),
                generation = generation,
                minTimelinePoint = if (emptyBounds) null else year1Bh,
                maxTimelinePoint = if (emptyBounds) null else year3Ah,
            ),
            phases = listOf(Phase("phase-1", order = 1, title = "Synthetic phase")),
            sources = emptyMap(),
            places = places,
            areas = emptyList(),
            routes = emptyList(),
            events = events,
            storySummaries = listOf(
                StorySummary("story-1", sortOrder = 0, title = "Synthetic story one", chapterCount = 1),
            ),
        )
    }

    private fun syntheticStory(
        id: String = "story-1",
        title: String = "Synthetic story one",
        eventId: String = "event-1",
        stepCount: Int = 2,
    ): Story {
        val steps = (1..stepCount).map { idx ->
            StoryStep(
                id = "$id-step-$idx",
                order = idx,
                camera = StepCamera.Frame(
                    targets = listOf(MapTargetRef.PlaceRef("place-a")),
                    shot = if (idx == 1) ShotSize.MEDIUM else ShotSize.CLOSE,
                    transition = CameraTransition.AUTO,
                ),
                time = StepTime.At(if (idx == 1) year1Ah else year2Ah),
                highlight = listOf(MapTargetRef.PlaceRef("place-a")),
                panel = StepPanel(titleCard = idx == 1, exploreHere = idx == 2),
            )
        }
        return Story(
            id = id,
            title = title,
            chapters = listOf(
                StoryChapter(
                    id = "$id-ch-1",
                    order = 1,
                    title = "Synthetic chapter",
                    scenes = listOf(
                        StoryScene(
                            id = "$id-sc-1",
                            eventId = eventId,
                            order = 1,
                            title = "Synthetic scene",
                            steps = steps,
                        ),
                    ),
                ),
            ),
        )
    }

    private fun TestScope.createController(
        initialSession: ExploreSession = ExploreSession(),
        contentRepo: FakeContentRepository = FakeContentRepository(),
        userDataRepo: RecordingUserDataRepository = RecordingUserDataRepository(initialSession),
    ): Triple<DefaultSeerahSessionController, FakeContentRepository, RecordingUserDataRepository> {
        val controller = DefaultSeerahSessionController(
            contentRepository = contentRepo,
            userDataRepository = userDataRepo,
            scope = backgroundScope,
            timeScrubDebounceMillis = TIME_SCRUB_DEBOUNCE_MILLIS,
        )
        return Triple(controller, contentRepo, userDataRepo)
    }

    @Test
    fun freshInstall_usesEarliestTimelinePointAndFramesWholeMapWithoutWritingSession() = runTest {
        val (controller, content, userData) = createController()

        controller.cameraCommands.test {
            controller.start()
            content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
            runCurrent()

            val state = controller.state.value
            assertTrue(state.isRestored)
            assertEquals(1L, state.contentGeneration)
            assertEquals(year1Bh, state.exploreTime)
            assertNull(state.savedFocus)
            assertEquals(FollowAlongSession.Inactive, state.followAlong)
            assertEquals(0, userData.updateCalls)

            assertEquals(MapCameraCommand.FrameWholeMap(CameraTransition.CUT), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun coldRestartUnchanged_restoresTimePlaceFocusAndSuspendedBookmarkWithoutAutoStarting() = runTest {
        val story = syntheticStory()
        val bookmark = FollowAlongBookmark("story-1", "story-1-ch-1", "story-1-sc-1", "story-1-step-2", 1)
        val saved = ExploreSession(
            time = day5Month2Year1Ah,
            focus = ExploreFocus.Event("event-1"),
            bookmark = bookmark,
        )
        val (controller, content, userData) = createController(initialSession = saved)
        content.setStoryResult("story-1", ContentLookupResult.Found(story, generation = 1L))

        controller.cameraCommands.test {
            controller.start()
            content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
            runCurrent()

            val state = controller.state.value
            assertEquals(day5Month2Year1Ah, state.exploreTime)
            assertEquals(ExploreFocus.Event("event-1"), state.savedFocus)
            val fa = assertIs<FollowAlongSession.Suspended>(state.followAlong)
            assertTrue(fa.offerResume)
            assertEquals("story-1-step-2", fa.state.bookmark.stepId)
            assertEquals(0, userData.updateCalls)

            assertEquals(
                MapCameraCommand.FrameTargets(
                    targets = listOf(MapTargetRef.EventRef("event-1")),
                    shot = ShotSize.MEDIUM,
                    transition = CameraTransition.CUT,
                ),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun restore_emptyYearWithValidSavedPlace_keepsEmptyYearAndPlaceWithoutRewriting() = runTest {
        val saved = ExploreSession(time = year2Ah, focus = ExploreFocus.Place("place-a"))
        val (controller, content, userData) = createController(initialSession = saved)

        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
        runCurrent()

        val state = controller.state.value
        assertEquals(year2Ah, state.exploreTime)
        assertEquals(ExploreFocus.Place("place-a"), state.savedFocus)
        assertEquals(0, userData.updateCalls)
    }

    @Test
    fun restore_lostDayPrecisionInSelectableYear_fallsBackToYearAndRechecksFocus() = runTest {
        val saved = ExploreSession(
            time = day5Month2Year1Ah,
            focus = ExploreFocus.Event("event-1"),
        )
        val corpusMovedToYearOnly = syntheticCorpus(eventYear = year1Ah)
        val (controller, content, userData) = createController(initialSession = saved)

        controller.start()
        content.state.value = ContentState.Ready(corpusMovedToYearOnly, generation = 1L)
        runCurrent()

        val state = controller.state.value
        assertEquals(year1Ah, state.exploreTime)
        assertEquals(ExploreFocus.Event("event-1"), state.savedFocus)
        assertEquals(0, userData.updateCalls)
    }

    @Test
    fun restore_eventMovedToAnotherYear_restoresSupportedYearWithoutEventFocus() = runTest {
        val saved = ExploreSession(time = year1Ah, focus = ExploreFocus.Event("event-1"))
        val corpusMovedToYear3 = syntheticCorpus(eventYear = year3Ah)
        val (controller, content, userData) = createController(initialSession = saved)

        controller.cameraCommands.test {
            controller.start()
            content.state.value = ContentState.Ready(corpusMovedToYear3, generation = 1L)
            runCurrent()

            val state = controller.state.value
            assertEquals(year1Ah, state.exploreTime)
            assertNull(state.savedFocus)
            assertEquals(MapCameraCommand.FrameWholeMap(CameraTransition.CUT), awaitItem())
            assertEquals(0, userData.updateCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun restore_savedYearOutsideTimeline_usesD7FallbackAndKeepsIndependentlyValidBookmark() = runTest {
        val story = syntheticStory()
        val bookmark = FollowAlongBookmark("story-1", "story-1-ch-1", "story-1-sc-1", "story-1-step-1", 0)
        val saved = ExploreSession(
            time = TimelinePoint(CalendarAxis.HIJRI, year = 10),
            focus = ExploreFocus.Place("place-a"),
            bookmark = bookmark,
        )
        val (controller, content, userData) = createController(initialSession = saved)
        content.setStoryResult("story-1", ContentLookupResult.Found(story, generation = 1L))

        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
        runCurrent()

        val state = controller.state.value
        assertEquals(year1Bh, state.exploreTime)
        assertNull(state.savedFocus)
        val fa = assertIs<FollowAlongSession.Suspended>(state.followAlong)
        assertTrue(fa.offerResume)
        assertEquals(0, userData.updateCalls)
    }

    @Test
    fun restore_emptyTimelineBounds_leavesExploreTimeNullAndIsRestoredTrue() = runTest {
        val (controller, content, _) = createController()
        controller.start()
        content.state.value = ContentState.Ready(
            syntheticCorpus(includeDayEventInYear1 = false, emptyBounds = true),
            generation = 1L,
        )
        runCurrent()

        val state = controller.state.value
        assertTrue(state.isRestored)
        assertNull(state.exploreTime)
        assertNull(state.mapSnapshot)
    }

    @Test
    fun timeScrub_debouncesWritesAndCommittedActionCancelsPendingScrub() = runTest {
        val (controller, content, userData) = createController()
        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
        runCurrent()

        controller.pickTime(year1Ah, fromScrub = true)
        controller.pickTime(year2Ah, fromScrub = true)
        runCurrent()
        assertEquals(year2Ah, controller.state.value.exploreTime)
        assertEquals(0, userData.updateCalls)

        advanceTimeBy(TIME_SCRUB_DEBOUNCE_MILLIS - 1)
        runCurrent()
        assertEquals(0, userData.updateCalls)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, userData.updateCalls)
        assertEquals(year2Ah, userData.currentSession().time)

        // A discrete openEvent cancels a pending scrub save and commits atomically.
        controller.pickTime(year3Ah, fromScrub = true)
        runCurrent()
        controller.openEvent("event-1")
        advanceTimeBy(TIME_SCRUB_DEBOUNCE_MILLIS + 50)
        runCurrent()
        assertEquals(2, userData.updateCalls)
        assertEquals(day5Month2Year1Ah, userData.currentSession().time)
        assertEquals(ExploreFocus.Event("event-1"), userData.currentSession().focus)
    }

    @Test
    fun followAlongActionTable_coversStartStepPauseReturnExitAndReplacePrompt() = runTest {
        val story1 = syntheticStory(id = "story-1", title = "Story 1", eventId = "event-1", stepCount = 2)
        val story2 = syntheticStory(id = "story-2", title = "Story 2", eventId = "event-2", stepCount = 2)
        val (controller, content, userData) = createController()
        content.setStoriesForEventResult("event-1", ContentLookupResult.Found(listOf(story1), generation = 1L))
        content.setStoriesForEventResult("event-2", ContentLookupResult.Found(listOf(story2), generation = 1L))

        controller.cameraCommands.test {
            controller.start()
            content.state.value = ContentState.Ready(syntheticCorpus(includeEvent2 = true), generation = 1L)
            runCurrent()
            assertEquals(MapCameraCommand.FrameWholeMap(CameraTransition.CUT), awaitItem())

            // Pick time 3 AH in exploration, then start story-1 (which opens at step 1 in 1 AH).
            controller.pickTime(year3Ah)
            runCurrent()
            val writesAfterPick = userData.updateCalls

            controller.startStoryForEvent("event-1")
            runCurrent()
            val active1 = assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
            assertEquals("story-1-step-1", active1.step.id)
            // Stepping / starting story saves bookmark without touching exploration time.
            assertEquals(year3Ah, userData.currentSession().time)
            assertEquals(active1.state.bookmark, userData.currentSession().bookmark)
            assertTrue(awaitItem() is MapCameraCommand.FrameTargets)

            // Next step updates bookmark, leaves exploration time untouched.
            controller.nextStep()
            runCurrent()
            val active2 = assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
            assertEquals("story-1-step-2", active2.step.id)
            assertEquals(year3Ah, userData.currentSession().time)
            assertTrue(awaitItem() is MapCameraCommand.FrameTargets)

            // Open a place during active story pauses without overwriting bookmark; closePanel emits no camera.
            controller.openPlace("place-b")
            runCurrent()
            val paused = assertIs<FollowAlongSession.Suspended>(controller.state.value.followAlong)
            assertEquals("story-1-step-2", paused.state.bookmark.stepId)
            assertEquals(OpenedItem.Place("place-b"), controller.state.value.openedItem)
            assertTrue(awaitItem() is MapCameraCommand.FrameTargets)

            controller.closePanel()
            runCurrent()
            assertNull(controller.state.value.openedItem)
            expectNoEvents()

            // Return to story resumes step 2.
            controller.returnToStory()
            runCurrent()
            assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
            assertTrue(awaitItem() is MapCameraCommand.FrameTargets)

            // Pause by exploring suspends cleanly.
            controller.pauseByExploring()
            runCurrent()
            assertIs<FollowAlongSession.Suspended>(controller.state.value.followAlong)
            controller.returnToStory()
            runCurrent()
            assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
            assertTrue(awaitItem() is MapCameraCommand.FrameTargets)

            // Starting a different story asks first (D11), then confirms.
            controller.startStoryForEvent("event-2")
            runCurrent()
            val prompt = assertNotNull(controller.state.value.pendingStoryReplace)
            assertEquals("event-2", prompt.eventId)
            assertEquals("Story 1", prompt.currentStoryTitle)
            assertEquals("Story 2", prompt.nextStoryTitle)

            controller.confirmReplaceStory()
            runCurrent()
            assertNull(controller.state.value.pendingStoryReplace)
            val replaced = assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
            assertEquals("story-2", replaced.story.id)
            assertTrue(awaitItem() is MapCameraCommand.FrameTargets)

            // Exit story moves exploration time to last step's time (step 1 = year 1 AH) and keeps bookmark.
            controller.exitStory()
            runCurrent()
            assertEquals(FollowAlongSession.Inactive, controller.state.value.followAlong)
            assertEquals(year1Ah, controller.state.value.exploreTime)
            assertEquals(replaced.state.bookmark, userData.currentSession().bookmark)
            assertTrue(userData.updateCalls > writesAfterPick)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun contentGenerationSwap_keepsContentDuringLoadingAndRevalidatesOpenedItemAndStory() = runTest {
        val storyV1 = syntheticStory(stepCount = 2)
        val storyV2 = syntheticStory(stepCount = 3)
        val (controller, content, _) = createController()
        content.setStoryResult("story-1", ContentLookupResult.Found(storyV1, generation = 1L))
        content.setStoriesForEventResult("event-1", ContentLookupResult.Found(listOf(storyV1), generation = 1L))

        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(generation = 1L), generation = 1L)
        runCurrent()

        controller.openEvent("event-1")
        runCurrent()
        assertEquals(OpenedItem.Event("event-1"), controller.state.value.openedItem)

        // Brief Loading during database swap keeps last good corpus and opened item.
        content.state.value = ContentState.Loading
        runCurrent()
        assertEquals(1L, controller.state.value.contentGeneration)
        assertNotNull(controller.state.value.corpus)
        assertNotNull(controller.state.value.mapSnapshot)
        assertEquals(OpenedItem.Event("event-1"), controller.state.value.openedItem)

        // Swap to gen 2 where event-1 survives -> shows contentUpdatedNotice.
        content.setStoryResult("story-1", ContentLookupResult.Found(storyV2, generation = 2L))
        content.state.value = ContentState.Ready(syntheticCorpus(generation = 2L), generation = 2L)
        runCurrent()
        assertEquals(2L, controller.state.value.contentGeneration)
        assertTrue(controller.state.value.contentUpdatedNotice)
        assertFalse(controller.state.value.openedItemRemoved)

        controller.dismissContentUpdatedNotice()
        runCurrent()
        assertFalse(controller.state.value.contentUpdatedNotice)

        // Swap to gen 3 where event-1 is removed -> openedItemRemoved = true.
        content.state.value = ContentState.Ready(
            syntheticCorpus(generation = 3L, includeDayEventInYear1 = false),
            generation = 3L,
        )
        runCurrent()
        assertTrue(controller.state.value.openedItemRemoved)
    }

    @Test
    fun userDataFailure_exposesNoticeAndSupportsRetryWithoutErasingFile() = runTest {
        val (controller, content, userData) = createController(
            initialSession = ExploreSession(time = year2Ah),
        )
        userData.delegate.readFailure = UserDataResult.UnreadableData

        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
        runCurrent()

        assertEquals(UserDataNotice.UnreadableData, controller.state.value.userDataNotice)
        assertEquals(year1Bh, controller.state.value.exploreTime)
        assertEquals(0, userData.updateCalls)

        // Retrying after transient fix restores cleanly.
        userData.delegate.readFailure = null
        controller.retryUserData()
        runCurrent()

        assertNull(controller.state.value.userDataNotice)
        assertEquals(year2Ah, controller.state.value.exploreTime)
        assertEquals(0, userData.updateCalls)
    }

    @Test
    fun layerAndIntroductionToggles_updateLiveStateWithoutWritingSession() = runTest {
        val (controller, content, userData) = createController()
        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
        runCurrent()

        assertTrue(controller.state.value.showEventsLayer)
        assertTrue(controller.state.value.showPlacesLayer)
        assertFalse(controller.state.value.showIntroductions)

        controller.setEventsLayerVisible(false)
        controller.setPlacesLayerVisible(false)
        controller.setShowIntroductions(true)
        runCurrent()

        assertFalse(controller.state.value.showEventsLayer)
        assertFalse(controller.state.value.showPlacesLayer)
        assertTrue(controller.state.value.showIntroductions)
        assertEquals(0, userData.updateCalls)
    }

    @Test
    fun timeLapseStep_advancesYearByYear_respectsReducedMotion_andCancelsOnUserAction() = runTest {
        val timeLapseStory = Story(
            id = "story-tl",
            title = "Story TimeLapse",
            chapters = listOf(
                StoryChapter(
                    id = "ch-1",
                    title = "Chapter 1",
                    order = 1,
                    scenes = listOf(
                        StoryScene(
                            id = "sc-1",
                            eventId = "event-1",
                            order = 1,
                            title = "Scene 1",
                            steps = listOf(
                                StoryStep(
                                    id = "step-follow",
                                    order = 1,
                                    camera = StepCamera.Follow(
                                        routeId = "route-1",
                                        fromStationIndex = 0,
                                        toStationIndex = 1,
                                    ),
                                    time = StepTime.TimeLapse(from = year1Bh, to = year2Ah),
                                    panel = StepPanel(titleCard = true, linkingSentence = "Link"),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val (controller, content, userData) = createController()
        content.setStoriesForEventResult("event-1", ContentLookupResult.Found(listOf(timeLapseStory), generation = 1L))

        controller.cameraCommands.test {
            controller.start()
            content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
            runCurrent()
            assertEquals(MapCameraCommand.FrameWholeMap(CameraTransition.CUT), awaitItem())

            controller.startStoryForEvent("event-1")
            runCurrent()

            // Emits FollowRoute for StepCamera.Follow and starts TimeLapse at year1Bh.
            assertEquals(
                MapCameraCommand.FollowRoute("route-1", 0, 1, ShotSize.MEDIUM, CameraTransition.AUTO),
                awaitItem(),
            )
            assertEquals(SnapshotTime.TimeLapse(year1Bh, year1Bh), controller.state.value.mapSnapshot?.time)

            // Steps chronologically across 1 BH -> 1 AH -> 2 AH without a year zero.
            advanceTimeBy(TIME_LAPSE_STEP_DELAY_MILLIS)
            runCurrent()
            assertEquals(SnapshotTime.TimeLapse(year1Bh, year1Ah), controller.state.value.mapSnapshot?.time)

            advanceTimeBy(TIME_LAPSE_STEP_DELAY_MILLIS)
            runCurrent()
            assertEquals(SnapshotTime.TimeLapse(year1Bh, year2Ah), controller.state.value.mapSnapshot?.time)

            // Re-running with reducedMotion = true cuts straight to end year.
            controller.setReducedMotion(true)
            controller.returnToStory()
            runCurrent()
            assertEquals(
                MapCameraCommand.FollowRoute("route-1", 0, 1, ShotSize.MEDIUM, CameraTransition.AUTO),
                awaitItem(),
            )
            assertEquals(SnapshotTime.TimeLapse(year1Bh, year2Ah), controller.state.value.mapSnapshot?.time)

            // Exit with clearBookmark = true clears persisted bookmark per D11 end-of-story rule.
            controller.exitStory(clearBookmark = true)
            runCurrent()
            assertEquals(FollowAlongSession.Inactive, controller.state.value.followAlong)
            assertNull(userData.currentSession().bookmark)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun openPlacePickTimeAndResumeOffer_followActionTableAndCancelTimeLapse() = runTest {
        val story = syntheticStory(stepCount = 2)
        val saved = ExploreSession(
            time = year1Ah,
            bookmark = FollowAlongBookmark("story-1", "story-1-ch-1", "story-1-sc-1", "story-1-step-1", 0),
        )
        val (controller, content, userData) = createController(initialSession = saved)
        content.setStoryResult("story-1", ContentLookupResult.Found(story, generation = 1L))
        content.setStoriesForEventResult("event-1", ContentLookupResult.Found(listOf(story), generation = 1L))

        controller.start()
        content.state.value = ContentState.Ready(syntheticCorpus(), generation = 1L)
        runCurrent()

        // Cold launch suspends with offerResume = true; dismissing sets offerResume = false.
        val initialSuspended = assertIs<FollowAlongSession.Suspended>(controller.state.value.followAlong)
        assertTrue(initialSuspended.offerResume)
        controller.dismissResumeOffer()
        runCurrent()
        assertFalse(assertIs<FollowAlongSession.Suspended>(controller.state.value.followAlong).offerResume)

        // resumeOnLaunch activates story cleanly; openPlace suspends without mutating bookmark.
        controller.resumeOnLaunch()
        runCurrent()
        val active = assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
        controller.openPlace("place-a")
        runCurrent()
        val pausedAfterPlace = assertIs<FollowAlongSession.Suspended>(controller.state.value.followAlong)
        assertEquals(active.state.bookmark, pausedAfterPlace.state.bookmark)
        assertEquals(active.state.bookmark, userData.currentSession().bookmark)

        // returnToStory resumes, then pickTime pauses again.
        controller.returnToStory()
        runCurrent()
        assertIs<FollowAlongSession.Active>(controller.state.value.followAlong)
        controller.pickTime(year2Ah, fromScrub = false)
        runCurrent()
        assertIs<FollowAlongSession.Suspended>(controller.state.value.followAlong)
        assertEquals(active.state.bookmark, userData.currentSession().bookmark)
    }
}
