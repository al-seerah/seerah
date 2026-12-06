package app.seerah.session

import app.seerah.analytics.AnalyticsEvent
import app.seerah.analytics.AnalyticsMode
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentState
import app.seerah.model.FollowAlongBookmark
import app.seerah.testing.FakeAnalyticsTracker
import app.seerah.testing.FakeContentRepository
import app.seerah.testing.FakeUserDataRepository
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.testing.exampleRichStory
import app.seerah.userdata.ExploreSession
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeerahSessionAnalyticsTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun recordsEventOpenedStoryLifecycleStepViewedAndModeTransitions() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val story = exampleRichStory()
        val content = FakeContentRepository(ContentState.Ready(corpus))
        content.setStoryResult(story.id, ContentLookupResult.Found(story, generation = corpus.summary.generation))
        content.setStoriesForEventResult(
            "example-rich-event",
            ContentLookupResult.Found(listOf(story), generation = corpus.summary.generation),
        )
        val tracker = FakeAnalyticsTracker()
        val controller = createController(content = content, tracker = tracker)
        controller.start()
        runCurrent()

        // Open event & related event in EXPLORE mode.
        controller.openEvent("example-rich-event")
        runCurrent()
        controller.recordRelatedEventOpened("example-intro-event")
        runCurrent()
        assertEquals<List<AnalyticsEvent>>(
            listOf(
                AnalyticsEvent.EventOpened("example-rich-event"),
                AnalyticsEvent.EventOpened("example-intro-event"),
            ),
            tracker.recordedEvents,
        )
        tracker.clear()

        // Start story -> StoryStarted(resumed=false) + step 0 + STORY mode.
        controller.startStoryForEvent("example-rich-event")
        runCurrent()
        assertEquals(
            listOf(
                AnalyticsEvent.StoryStarted(storyId = story.id, resumed = false),
                AnalyticsEvent.StoryStepViewed(storyId = story.id, stepIndex = 0, totalSteps = 2, isLastStep = false),
            ),
            tracker.recordedEvents,
        )
        assertEquals(listOf(AnalyticsMode.STORY), tracker.modeTransitions)
        tracker.clear()

        // Pause by exploring -> EXPLORE mode, then returnToStory -> StoryStarted(resumed=true) + step 0.
        controller.pauseByExploring()
        controller.returnToStory()
        runCurrent()
        assertEquals(
            listOf(AnalyticsMode.EXPLORE, AnalyticsMode.STORY),
            tracker.modeTransitions,
        )
        assertEquals(
            listOf(
                AnalyticsEvent.StoryStarted(storyId = story.id, resumed = true),
                AnalyticsEvent.StoryStepViewed(storyId = story.id, stepIndex = 0, totalSteps = 2, isLastStep = false),
            ),
            tracker.recordedEvents,
        )
        tracker.clear()

        // Advance to final step -> isLastStep = true; exitStory -> EXPLORE mode.
        controller.nextStep()
        controller.exitStory(clearBookmark = true)
        runCurrent()
        assertEquals<List<AnalyticsEvent>>(
            listOf(
                AnalyticsEvent.StoryStepViewed(storyId = story.id, stepIndex = 1, totalSteps = 2, isLastStep = true),
            ),
            tracker.recordedEvents,
        )
        assertEquals(listOf(AnalyticsMode.STORY, AnalyticsMode.EXPLORE), tracker.modeTransitions)
    }

    @Test
    fun resumeOnLaunchEmitsResumedStoryStartedAndSuspendedStepViewed() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val story = exampleRichStory()
        val savedBookmark = FollowAlongBookmark(
            storyId = story.id,
            chapterId = "rich-chapter-1",
            sceneId = "rich-scene-1",
            stepId = "rich-step-2",
            fallbackStepIndex = 1,
        )
        val content = FakeContentRepository(ContentState.Ready(corpus))
        content.setStoryResult(story.id, ContentLookupResult.Found(story, generation = corpus.summary.generation))
        val tracker = FakeAnalyticsTracker()
        val controller = createController(
            content = content,
            tracker = tracker,
            initialSession = ExploreSession(bookmark = savedBookmark),
        )
        controller.start()
        runCurrent()

        controller.resumeOnLaunch()
        runCurrent()
        assertEquals(
            listOf(
                AnalyticsEvent.StoryStarted(storyId = story.id, resumed = true),
                AnalyticsEvent.StoryStepViewed(storyId = story.id, stepIndex = 1, totalSteps = 2, isLastStep = true),
            ),
            tracker.recordedEvents,
        )
        assertEquals(listOf(AnalyticsMode.STORY), tracker.modeTransitions)
    }

    private fun TestScope.createController(
        content: FakeContentRepository,
        tracker: FakeAnalyticsTracker,
        initialSession: ExploreSession = ExploreSession(),
    ) = DefaultSeerahSessionController(
        contentRepository = content,
        userDataRepository = FakeUserDataRepository(initialSession),
        scope = backgroundScope,
        analyticsTracker = tracker,
    )
}
