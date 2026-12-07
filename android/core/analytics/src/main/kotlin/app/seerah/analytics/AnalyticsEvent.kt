package app.seerah.analytics

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
private val AnalyticsPayloadJson = Json {
    encodeDefaults = true
    explicitNulls = true
}

/** Foreground usage mode recorded on sessions and situation opens (PRD §9). */
@Serializable
enum class AnalyticsMode {
    @SerialName("explore")
    EXPLORE,

    @SerialName("story")
    STORY,
}

/** Kind of optional text detail expanded by the reader (PRD §9). */
@Serializable
enum class TextDetailKind {
    @SerialName("explanation")
    EXPLANATION,

    @SerialName("full_narration")
    FULL_NARRATION,
}

/** Screen-width classification reported on analytics batch envelopes (ADR 0002). */
@Serializable
enum class TelemetryFormFactor {
    @SerialName("phone")
    PHONE,

    @SerialName("tablet")
    TABLET,
}

/**
 * Closed compile-time allowlist of the eight PRD §9 usage analytics events
 * ([v1-feedback-and-analytics-spec](../../../docs/design/v1-feedback-and-analytics-spec.md)).
 *
 * Arbitrary key-value maps and free-text user strings are excluded by design.
 */
sealed interface AnalyticsEvent {
    val eventTypeName: String

    fun encodePayloadJson(): String

    @Serializable
    data class SessionStarted(@SerialName("mode") val mode: AnalyticsMode) : AnalyticsEvent {
        override val eventTypeName: String get() = "session_started"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class SessionEnded(
        @SerialName("explore_seconds") val exploreSeconds: Int,
        @SerialName("story_seconds") val storySeconds: Int,
    ) : AnalyticsEvent {
        override val eventTypeName: String get() = "session_ended"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class EventOpened(@SerialName("event_id") val eventId: String) : AnalyticsEvent {
        override val eventTypeName: String get() = "event_opened"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class SituationOpened(
        @SerialName("event_id") val eventId: String,
        @SerialName("situation_id") val situationId: String,
        @SerialName("mode") val mode: AnalyticsMode,
    ) : AnalyticsEvent {
        override val eventTypeName: String get() = "situation_opened"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class StoryStarted(@SerialName("story_id") val storyId: String, @SerialName("resumed") val resumed: Boolean) :
        AnalyticsEvent {
        override val eventTypeName: String get() = "story_started"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class StoryStepViewed(
        @SerialName("story_id") val storyId: String,
        @SerialName("step_index") val stepIndex: Int,
        @SerialName("total_steps") val totalSteps: Int,
        @SerialName("is_last_step") val isLastStep: Boolean,
    ) : AnalyticsEvent {
        override val eventTypeName: String get() = "story_step_viewed"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class EventCompleted(@SerialName("event_id") val eventId: String) : AnalyticsEvent {
        override val eventTypeName: String get() = "event_completed"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }

    @Serializable
    data class TextDetailOpened(
        @SerialName("kind") val kind: TextDetailKind,
        @SerialName("event_id") val eventId: String,
        @SerialName("situation_id") val situationId: String?,
        @SerialName("text_id") val textId: String,
    ) : AnalyticsEvent {
        override val eventTypeName: String get() = "text_detail_opened"

        override fun encodePayloadJson(): String = AnalyticsPayloadJson.encodeToString(this)
    }
}
