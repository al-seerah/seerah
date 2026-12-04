package app.seerah.explore

import app.seerah.content.PackageFailure
import app.seerah.domain.CertaintyNote
import app.seerah.domain.YearBucket
import app.seerah.map.CameraLimits
import app.seerah.map.MapFiles
import app.seerah.map.MapScene
import app.seerah.model.ContentText
import app.seerah.model.EventDetail
import app.seerah.model.ExplorationCorpus
import app.seerah.model.MapMetadata
import app.seerah.model.Place
import app.seerah.model.SeerahEvent
import app.seerah.model.TimelinePoint
import app.seerah.session.FollowAlongSession
import app.seerah.session.OpenedItem
import app.seerah.session.StoryReplacePrompt
import app.seerah.session.UserDataNotice

/** Active verified map package resolved for rendering [SeerahMap]. */
data class ActiveMapPackage(val files: MapFiles, val metadata: MapMetadata, val limits: CameraLimits)

/** Renderable state for the explore shell, map, timeline, sheets, and dialogs. */
data class ExploreUiState(
    val isRestored: Boolean = false,
    val corpus: ExplorationCorpus? = null,
    val timelineBuckets: List<YearBucket> = emptyList(),
    val exploreTime: TimelinePoint? = null,
    val hasEmptyBounds: Boolean = false,
    val isCurrentYearEmpty: Boolean = false,
    val mapScene: MapScene = MapScene.Empty,
    val activeMap: ActiveMapPackage? = null,
    val isMapUnavailable: Boolean = false,
    val showEventsLayer: Boolean = true,
    val showPlacesLayer: Boolean = true,
    val showIntroductions: Boolean = false,
    val canJumpPreviousEventYear: Boolean = false,
    val canJumpNextEventYear: Boolean = false,
    val openedItem: OpenedItem? = null,
    val openedEvent: SeerahEvent? = null,
    val openedEventDetail: EventDetail? = null,
    val openedEventHasStory: Boolean = false,
    val openedPlace: Place? = null,
    val exploringSituationsEventId: String? = null,
    val yearSummaryData: YearSummaryData? = null,
    val isMapOptionsOpen: Boolean = false,
    val isYearSummaryOpen: Boolean = false,
    val isYearPickerOpen: Boolean = false,
    val verseDialogTextId: String? = null,
    val certaintyNotes: List<app.seerah.domain.CertaintyNote> = emptyList(),
    val followAlong: FollowAlongSession = FollowAlongSession.Inactive,
    val activeStorySceneTitle: String? = null,
    val activeStoryChapterTitle: String? = null,
    val activeStoryTexts: List<ContentText> = emptyList(),
    val userDataNotice: UserDataNotice? = null,
    val contentUpdatedNotice: Boolean = false,
    val openedItemRemoved: Boolean = false,
    val pendingStoryReplace: StoryReplacePrompt? = null,
    val scaleMeters: Int? = null,
    val scaleWidthPx: Int = 0,
    val mapError: PackageFailure? = null,
)
