package app.seerah.testing

import app.seerah.content.ContentLookupResult
import app.seerah.content.ContentRepository
import app.seerah.content.ContentState
import app.seerah.model.EventDetail
import app.seerah.model.Story
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Drives content and lookup observers from in-memory values. */
class FakeContentRepository(initialState: ContentState = ContentState.Loading) : ContentRepository {
    /** Content availability seen by repository consumers. */
    val state = MutableStateFlow(initialState)

    private val eventDetails = MutableStateFlow<Map<String, ContentLookupResult<EventDetail>>>(emptyMap())
    private val stories = MutableStateFlow<Map<String, ContentLookupResult<Story>>>(emptyMap())
    private val storiesForEvent = MutableStateFlow<Map<String, ContentLookupResult<List<Story>>>>(emptyMap())

    /** Number of times [retry] has been called on this repository. */
    var retryCount: Int = 0
        private set

    /** Updates the event lookup result for [eventId], including for existing collectors. */
    fun setEventDetailResult(eventId: String, result: ContentLookupResult<EventDetail>) {
        eventDetails.update { it + (eventId to result) }
    }

    /** Updates the story lookup result for [storyId], including for existing collectors. */
    fun setStoryResult(storyId: String, result: ContentLookupResult<Story>) {
        stories.update { it + (storyId to result) }
    }

    /** Updates the stories-for-event lookup result for [eventId], including for existing collectors. */
    fun setStoriesForEventResult(eventId: String, result: ContentLookupResult<List<Story>>) {
        storiesForEvent.update { it + (eventId to result) }
    }

    override fun observeContentState(): StateFlow<ContentState> = state.asStateFlow()

    override fun observeEventDetail(eventId: String): Flow<ContentLookupResult<EventDetail>> =
        eventDetails.map { it[eventId] ?: ContentLookupResult.NotFound }.distinctUntilChanged()

    override fun observeStory(storyId: String): Flow<ContentLookupResult<Story>> =
        stories.map { it[storyId] ?: ContentLookupResult.NotFound }.distinctUntilChanged()

    override fun observeStoriesForEvent(eventId: String): Flow<ContentLookupResult<List<Story>>> =
        storiesForEvent.map { it[eventId] ?: ContentLookupResult.NotFound }.distinctUntilChanged()

    override fun retry() {
        retryCount += 1
    }
}
