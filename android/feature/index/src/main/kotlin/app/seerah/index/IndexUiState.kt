package app.seerah.index

import app.seerah.model.PlaceLocation
import app.seerah.model.SeerahEvent
import app.seerah.model.TimelinePoint
import app.seerah.userdata.EventReadingStatus
import app.seerah.userdata.PhaseReadingProgress

/** Active tab inside the index panel. */
enum class IndexTab {
    PHASES,
    PLACES,
}

/** Last reading or exploration target surfaced at the top of the index. */
sealed interface IndexResumeItem {
    val title: String

    data class StoryBookmark(val storyId: String, override val title: String, val chapterTitle: String?) :
        IndexResumeItem

    data class SavedEvent(val event: SeerahEvent) : IndexResumeItem {
        override val title: String get() = event.title
    }

    data class SavedPlace(val placeId: String, override val title: String) : IndexResumeItem
}

/** Event entry displayed inside a phase section with its D3 progress status. */
data class IndexEventItem(
    val event: SeerahEvent,
    val status: EventReadingStatus,
    val isOffMap: Boolean,
    val isLocationUnknown: Boolean,
)

/** One phase heading paired with its D3 progress summary and ordered events. */
data class IndexPhaseSection(
    val phaseId: String,
    val title: String,
    val skippable: Boolean,
    val progress: PhaseReadingProgress,
    val events: List<IndexEventItem>,
)

/** One corpus place rendered in the Places tab so every place is reachable without the map. */
data class IndexPlaceItem(
    val placeId: String,
    val activeName: String,
    val relatedEventCount: Int,
    val isOffMap: Boolean,
    val isUnknownLocation: Boolean,
)

/** Non-blocking notice when `reading-progress.json` cannot be read. */
sealed interface ReadingProgressNotice {
    data object IoFailure : ReadingProgressNotice
    data object UnreadableData : ReadingProgressNotice
    data class UnsupportedFormat(val version: Int) : ReadingProgressNotice
}

/** Immutable screen state for [IndexScreen]. */
data class IndexUiState(
    val selectedTab: IndexTab = IndexTab.PHASES,
    val hasEmptyBounds: Boolean = false,
    val exploreTime: TimelinePoint? = null,
    val resumeItem: IndexResumeItem? = null,
    val phases: List<IndexPhaseSection> = emptyList(),
    val places: List<IndexPlaceItem> = emptyList(),
    val progressNotice: ReadingProgressNotice? = null,
)

internal fun PlaceLocation.isOffMapLocation(): Boolean = this is PlaceLocation.OffMap

internal fun PlaceLocation.isUnknownLocation(): Boolean = this is PlaceLocation.Unknown
