package app.seerah.userdata

import kotlinx.coroutines.flow.Flow

/** Reads and updates locally saved visual display settings. */
interface DisplaySettingsRepository {
    /** Observes committed settings. A failure ends this collection. Collect again to retry. */
    fun observeSettings(): Flow<DisplaySettingsResult>

    /** Atomically applies [transform] to the latest settings and reports the committed value. */
    suspend fun updateSettings(transform: (DisplaySettings) -> DisplaySettings): DisplaySettingsResult
}

/** Outcome of a display-settings read or update. */
sealed interface DisplaySettingsResult {
    data class Success(val settings: DisplaySettings) : DisplaySettingsResult
    data object IoFailure : DisplaySettingsResult
    data object UnreadableData : DisplaySettingsResult
    data class UnsupportedFormat(val version: Int) : DisplaySettingsResult
}
