package app.seerah.settings

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Optional user-selected category attached to submitted feedback (ADR 0010 D6). */
@Serializable
enum class FeedbackCategory {
    @SerialName("issue")
    ISSUE,

    @SerialName("suggestion")
    SUGGESTION,
}

/** Validated online feedback submission built by `:feature:settings` and uploaded by `:app`. */
@Serializable
data class FeedbackSubmission(val submissionId: String, val category: FeedbackCategory?, val message: String)

/** Outcome returned by [FeedbackGateway.submit] so [FeedbackViewModel] updates UI & draft state cleanly. */
sealed interface FeedbackSubmitResult {
    data object Sent : FeedbackSubmitResult
    data object ValidationError : FeedbackSubmitResult
    data object RateLimited : FeedbackSubmitResult
    data object ServerError : FeedbackSubmitResult
    data object NetworkError : FeedbackSubmitResult
}

/** Abstract transport for user feedback; backed by `OkHttpFeedbackGateway` only in telemetry builds. */
interface FeedbackGateway {
    val isSupported: Boolean
    suspend fun submit(submission: FeedbackSubmission): FeedbackSubmitResult
}

/** Stub bound in `preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease` builds. */
object UnsupportedFeedbackGateway : FeedbackGateway {
    override val isSupported: Boolean = false

    override suspend fun submit(submission: FeedbackSubmission): FeedbackSubmitResult =
        FeedbackSubmitResult.NetworkError
}
