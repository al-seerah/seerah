package app.seerah.content

import app.seerah.model.EventDetail
import app.seerah.model.ExplorationCorpus
import app.seerah.model.Story
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Availability state of the offline Seerah content database exposed to the app. */
sealed interface ContentState {
    /** Cold-start disk hydration or database preparation is in progress off the main thread. */
    data object Loading : ContentState

    /** The active content source has no usable content. */
    data object NotInstalled : ContentState

    /** A generation-consistent [ExplorationCorpus] is ready for exploration and domain resolution. */
    data class Ready(val corpus: ExplorationCorpus, val generation: Long = corpus.summary.generation) : ContentState {
        init {
            require(generation == corpus.summary.generation) {
                "ContentState.Ready generation ($generation) must match corpus.summary.generation " +
                    "(${corpus.summary.generation})."
            }
        }
    }

    /** Active package verification or disposable Room rebuild failed with typed [failure]. */
    data class Error(val failure: PackageFailure) : ContentState
}

/** Lazy lookup state for heavy content records fetched on demand from Room 3. */
sealed interface ContentLookupResult<out T> {
    /** Content database is still preparing or querying the requested record. */
    data object Loading : ContentLookupResult<Nothing>

    /** Requested record [value] was loaded cleanly from content [generation]. */
    data class Found<out T>(val value: T, val generation: Long) : ContentLookupResult<T>

    /** No record with that ID exists in the active package (or no content package is installed). */
    data object NotFound : ContentLookupResult<Nothing>

    /** Content database preparation or lookup failed with typed [failure]. */
    data class Error(val failure: PackageFailure) : ContentLookupResult<Nothing>
}

/** Reactive repository exposing offline exploration data, lazy event details, and story scripts. */
interface ContentRepository {
    /** Observes the live, tear-free [ContentState] of the active offline content generation. */
    fun observeContentState(): StateFlow<ContentState>

    /** Lazily observes the complete [EventDetail] bundle for [eventId] across package updates. */
    fun observeEventDetail(eventId: String): Flow<ContentLookupResult<EventDetail>>

    /** Lazily observes the complete directed [Story] script for [storyId] across package updates. */
    fun observeStory(storyId: String): Flow<ContentLookupResult<Story>>

    /**
     * Lazily observes full [Story] scripts containing at least one scene anchored to [eventId],
     * ordered by story display order.
     */
    fun observeStoriesForEvent(eventId: String): Flow<ContentLookupResult<List<Story>>>

    /** Retries opening or rebuilding content when content preparation failed. */
    fun retry()
}
