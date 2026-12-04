package app.seerah.userdata

import kotlinx.coroutines.flow.Flow

/** Reads and updates locally stored reading completion marks (D3). */
interface ReadingProgressRepository {
    /** Observes committed progress. A failure ends this collection. Collect again to retry. */
    fun observeProgress(): Flow<ReadingProgressResult>

    /** Atomically applies [transform] to the latest progress and reports the committed value. */
    suspend fun updateProgress(transform: (ReadingProgress) -> ReadingProgress): ReadingProgressResult
}

/** Outcome of a reading-progress read or update. */
sealed interface ReadingProgressResult {
    data class Success(val progress: ReadingProgress) : ReadingProgressResult
    data object IoFailure : ReadingProgressResult
    data object UnreadableData : ReadingProgressResult
    data class UnsupportedFormat(val version: Int) : ReadingProgressResult
}
