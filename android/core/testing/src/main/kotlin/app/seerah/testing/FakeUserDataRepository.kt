package app.seerah.testing

import app.seerah.userdata.ExploreSession
import app.seerah.userdata.UserDataRepository
import app.seerah.userdata.UserDataResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps a committed explore session in memory and lets tests inject typed failures. */
class FakeUserDataRepository(initialSession: ExploreSession = ExploreSession()) : UserDataRepository {
    private data class SessionState(val session: ExploreSession, val readFailure: UserDataResult? = null)

    private val state = MutableStateFlow(SessionState(initialSession))
    private val writeMutex = Mutex()

    /** Failure emitted once per collection before it ends. Set to null to let a new collection retry. */
    var readFailure: UserDataResult?
        get() = state.value.readFailure
        set(value) {
            require(value !is UserDataResult.Success) { "Use a typed failure or null." }
            state.update { it.copy(readFailure = value) }
        }

    /** Failure returned from updates before running the transform. Set to null to allow writes. */
    @Volatile
    var writeFailure: UserDataResult? = null
        set(value) {
            require(value !is UserDataResult.Success) { "Use a typed failure or null." }
            field = value
        }

    override fun observeSession(): Flow<UserDataResult> = state.transformWhile {
        emit(it.readFailure ?: UserDataResult.Success(it.session))
        it.readFailure == null
    }

    override suspend fun updateSession(transform: (ExploreSession) -> ExploreSession): UserDataResult =
        writeMutex.withLock {
            writeFailure?.let { return@withLock it }

            val session = transform(state.value.session)
            state.update { it.copy(session = session) }
            UserDataResult.Success(session)
        }
}
