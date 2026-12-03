package app.seerah.userdata

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow

internal class DataStoreUserDataRepository(private val store: DataStore<ExploreSession>) : UserDataRepository {
    override fun observeSession(): Flow<UserDataResult> = observeStoreResults(
        store = store,
        onSuccess = UserDataResult::Success,
        onFailure = Throwable::toUserDataFailure,
    )

    override suspend fun updateSession(transform: (ExploreSession) -> ExploreSession): UserDataResult =
        updateStoreTransaction(
            store = store,
            transform = transform,
            onSuccess = UserDataResult::Success,
            onFailure = Throwable::toUserDataFailure,
        )
}

private fun Throwable.toUserDataFailure(): UserDataResult = mapStorageException(
    throwable = this,
    unsupported = UserDataResult::UnsupportedFormat,
    unreadable = { UserDataResult.UnreadableData },
    ioFailure = { UserDataResult.IoFailure },
)
