package app.seerah.session

import app.seerah.domain.FollowAlongState
import app.seerah.domain.ResolvedMapSnapshot
import app.seerah.domain.YearBucket
import app.seerah.model.CameraTransition
import app.seerah.model.ExplorationCorpus
import app.seerah.model.MapTargetRef
import app.seerah.model.ShotSize
import app.seerah.model.Story
import app.seerah.model.StoryStep
import app.seerah.model.TimelinePoint
import app.seerah.userdata.ExploreFocus

/** Named delay before committing continuous time-bar scrubbing to disk. */
const val TIME_SCRUB_DEBOUNCE_MILLIS = 350L

/** Named interval between intermediate years during a `StepTime.TimeLapse` story move. */
const val TIME_LAPSE_STEP_DELAY_MILLIS = 650L

/** Content panel item currently focused from exploration. */
sealed interface OpenedItem {
    data class Event(val eventId: String) : OpenedItem
    data class Place(val placeId: String) : OpenedItem
    data class Year(val yearPoint: TimelinePoint) : OpenedItem
}

/** In-memory follow-along playback session paired with its loaded [Story]. */
sealed interface FollowAlongSession {
    data object Inactive : FollowAlongSession

    data class Active(
        val state: FollowAlongState.Active,
        val story: Story,
        val step: StoryStep,
        val sceneEventId: String?,
    ) : FollowAlongSession

    data class Suspended(val state: FollowAlongState.Suspended, val story: Story, val offerResume: Boolean) :
        FollowAlongSession
}

/** Non-blocking notice surfaced when persisted user data could not be loaded cleanly. */
sealed interface UserDataNotice {
    data object IoFailure : UserDataNotice
    data object UnreadableData : UserDataNotice
    data class UnsupportedFormat(val version: Int) : UserDataNotice
}

/** Confirmation prompt shown before replacing an existing different-story bookmark (D11). */
data class StoryReplacePrompt(val eventId: String, val currentStoryTitle: String, val nextStoryTitle: String)

/** One-time camera instruction delivered to the map without writing camera state to persistence. */
sealed interface MapCameraCommand {
    val transition: CameraTransition

    /** Frames the entire Arabian Peninsula map extent clamped to `map.json` limits (D7). */
    data class FrameWholeMap(override val transition: CameraTransition = CameraTransition.CUT) : MapCameraCommand

    /** Frames [targets] at symbolic [shot] size inside the visible map area. */
    data class FrameTargets(
        val targets: List<MapTargetRef>,
        val shot: ShotSize,
        override val transition: CameraTransition = CameraTransition.AUTO,
    ) : MapCameraCommand {
        init {
            require(targets.isNotEmpty()) { "FrameTargets requires at least one target." }
        }
    }

    /** Frames only the active [fromStationIndex]..[toStationIndex] station slice of [routeId]. */
    data class FollowRoute(
        val routeId: String,
        val fromStationIndex: Int,
        val toStationIndex: Int,
        val shot: ShotSize,
        override val transition: CameraTransition = CameraTransition.AUTO,
    ) : MapCameraCommand {
        init {
            require(routeId.isNotBlank()) { "FollowRoute routeId must not be blank." }
            require(fromStationIndex in 0..toStationIndex) {
                "Invalid FollowRoute station range $fromStationIndex..$toStationIndex."
            }
        }
    }
}

/** App-scoped live exploration and follow-along state observed by features and the map shell. */
data class LiveSessionState(
    val contentGeneration: Long? = null,
    val corpus: ExplorationCorpus? = null,
    val timelineBuckets: List<YearBucket> = emptyList(),
    val exploreTime: TimelinePoint? = null,
    val savedFocus: ExploreFocus? = null,
    val openedItem: OpenedItem? = null,
    val followAlong: FollowAlongSession = FollowAlongSession.Inactive,
    val highlightedTargets: List<MapTargetRef> = emptyList(),
    val mapSnapshot: ResolvedMapSnapshot? = null,
    val showEventsLayer: Boolean = true,
    val showPlacesLayer: Boolean = true,
    val showIntroductions: Boolean = false,
    val userDataNotice: UserDataNotice? = null,
    val contentUpdatedNotice: Boolean = false,
    val openedItemRemoved: Boolean = false,
    val pendingStoryReplace: StoryReplacePrompt? = null,
    val isRestored: Boolean = false,
)
