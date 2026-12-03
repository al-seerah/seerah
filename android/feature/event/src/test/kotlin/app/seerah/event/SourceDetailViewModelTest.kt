package app.seerah.event

import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.content.ContentState
import app.seerah.model.EventDetail
import app.seerah.model.Story
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleRichEventDetail
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceDetailViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun resolvesMatchingTextAndSourceWorkWhenEventIdProvided() = runTest {
        val detail = exampleRichEventDetail()
        val repo = fakeContentRepo(ContentLookupResult.Found(detail, generation = 1L))
        val vm = SourceDetailViewModel(
            eventId = detail.event.id,
            textId = "example-narration-full",
            contentRepository = repo,
        )
        val job = backgroundScope.launch { vm.uiState.collect() }
        runCurrent()

        assertEquals("example-narration-full", vm.uiState.value.text?.id)
        assertEquals("example-book", vm.uiState.value.sourceWork?.id)
        job.cancel()
    }

    @Test
    fun emitsEmptyStateWhenEventIdMissing() = runTest {
        val repo = fakeContentRepo(ContentLookupResult.Loading)
        val vm = SourceDetailViewModel(
            eventId = null,
            textId = "example-narration-full",
            contentRepository = repo,
        )
        val job = backgroundScope.launch { vm.uiState.collect() }
        runCurrent()

        assertNull(vm.uiState.value.text)
        assertNull(vm.uiState.value.sourceWork)
        job.cancel()
    }

    private fun fakeContentRepo(result: ContentLookupResult<EventDetail>): ContentRepository =
        object : ContentRepository {
            override fun observeContentState(): MutableStateFlow<ContentState> = MutableStateFlow(ContentState.Loading)

            override fun observeEventDetail(eventId: String): Flow<ContentLookupResult<EventDetail>> =
                MutableStateFlow(result)

            override fun observeStory(storyId: String): Flow<ContentLookupResult<Story>> = emptyFlow()

            override fun observeStoriesForEvent(eventId: String): Flow<ContentLookupResult<List<Story>>> = emptyFlow()

            override fun retry() = Unit
        }
}
