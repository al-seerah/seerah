package app.seerah.userdata

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow

internal class DataStoreReadingProgressRepository(private val store: DataStore<ReadingProgress>) :
    ReadingProgressRepository {
    override fun observeProgress(): Flow<ReadingProgressResult> = observeStoreResults(
        store = store,
        onSuccess = ReadingProgressResult::Success,
        onFailure = Throwable::toReadingProgressFailure,
    )

    override suspend fun updateProgress(transform: (ReadingProgress) -> ReadingProgress): ReadingProgressResult =
        updateStoreTransaction(
            store = store,
            transform = transform,
            onSuccess = ReadingProgressResult::Success,
            onFailure = Throwable::toReadingProgressFailure,
        )
}

private fun Throwable.toReadingProgressFailure(): ReadingProgressResult = mapStorageException(
    throwable = this,
    unsupported = ReadingProgressResult::UnsupportedFormat,
    unreadable = { ReadingProgressResult.UnreadableData },
    ioFailure = { ReadingProgressResult.IoFailure },
)
