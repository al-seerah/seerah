package app.seerah.testing

import app.cash.turbine.test
import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentState
import app.seerah.content.PackageFailure
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FakeContentRepositoryTest {
    @Test
    fun `event lookup changes reach only the matching event observer`() = runTest {
        val repository = FakeContentRepository()
        val failure = ContentLookupResult.Error(PackageFailure.IoFailure("Synthetic lookup failure"))

        repository.observeEventDetail("example-first-event").test {
            assertEquals(ContentLookupResult.NotFound, awaitItem())
            repository.setEventDetailResult("example-second-event", failure)
            expectNoEvents()
            repository.setEventDetailResult("example-first-event", failure)
            assertEquals(failure, awaitItem())
        }
    }

    @Test
    fun `story lookup uses its own results and defaults to not found`() = runTest {
        val repository = FakeContentRepository()
        val failure = ContentLookupResult.Error(PackageFailure.IoFailure("Synthetic lookup failure"))
        repository.setStoryResult("example-story", failure)

        assertEquals(failure, repository.observeStory("example-story").first())
        assertEquals(ContentLookupResult.NotFound, repository.observeStory("missing-story").first())
        assertEquals(ContentLookupResult.NotFound, repository.observeEventDetail("example-story").first())
    }

    @Test
    fun `content state can move from loading to ready`() = runTest {
        val repository = FakeContentRepository()
        val ready = ContentState.Ready(exampleExplorationCorpus())

        repository.observeContentState().test {
            assertEquals(ContentState.Loading, awaitItem())
            repository.state.value = ready
            assertEquals(ready, awaitItem())
        }
    }

    @Test
    fun `stories for event and retry track updates cleanly`() = runTest {
        val repository = FakeContentRepository()
        val found = ContentLookupResult.Found(listOf(exampleStory()), generation = 2L)
        repository.setStoriesForEventResult("example-first-event", found)

        assertEquals(found, repository.observeStoriesForEvent("example-first-event").first())
        assertEquals(ContentLookupResult.NotFound, repository.observeStoriesForEvent("other").first())
        assertEquals(0, repository.retryCount)
        repository.retry()
        assertEquals(1, repository.retryCount)
    }
}
