package app.seerah.testing

import app.seerah.userdata.ReadingProgress
import app.seerah.userdata.ReadingProgressRepository
import app.seerah.userdata.ReadingProgressResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-memory [ReadingProgressRepository] with injectable read/write failures for tests. */
class FakeReadingProgressRepository(initial: ReadingProgress = ReadingProgress()) : ReadingProgressRepository {
    private data class StoreState(val progress: ReadingProgress, val readFailure: ReadingProgressResult? = null)

    private val state = MutableStateFlow(StoreState(initial))
    private val writeMutex = Mutex()

    var readFailure: ReadingProgressResult?
        get() = state.value.readFailure
        set(value) {
            require(value !is ReadingProgressResult.Success) { "Use a typed failure or null." }
            state.update { it.copy(readFailure = value) }
        }

    @Volatile
    var writeFailure: ReadingProgressResult? = null
        set(value) {
            require(value !is ReadingProgressResult.Success) { "Use a typed failure or null." }
            field = value
        }

    override fun observeProgress(): Flow<ReadingProgressResult> = state.transformWhile {
        emit(it.readFailure ?: ReadingProgressResult.Success(it.progress))
        it.readFailure == null
    }

    override suspend fun updateProgress(transform: (ReadingProgress) -> ReadingProgress): ReadingProgressResult =
        writeMutex.withLock {
            writeFailure?.let { return@withLock it }
            val next = transform(state.value.progress)
            state.update { it.copy(progress = next) }
            ReadingProgressResult.Success(next)
        }
}
