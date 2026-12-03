package app.seerah.userdata

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow

internal class DataStoreDisplaySettingsRepository(private val store: DataStore<DisplaySettings>) :
    DisplaySettingsRepository {
    override fun observeSettings(): Flow<DisplaySettingsResult> = observeStoreResults(
        store = store,
        onSuccess = DisplaySettingsResult::Success,
        onFailure = Throwable::toDisplaySettingsFailure,
    )

    override suspend fun updateSettings(transform: (DisplaySettings) -> DisplaySettings): DisplaySettingsResult =
        updateStoreTransaction(
            store = store,
            transform = transform,
            onSuccess = DisplaySettingsResult::Success,
            onFailure = Throwable::toDisplaySettingsFailure,
        )
}

private fun Throwable.toDisplaySettingsFailure(): DisplaySettingsResult = mapStorageException(
    throwable = this,
    unsupported = DisplaySettingsResult::UnsupportedFormat,
    unreadable = { DisplaySettingsResult.UnreadableData },
    ioFailure = { DisplaySettingsResult.IoFailure },
)
