package app.seerah.testing

import app.seerah.userdata.DisplaySettings
import app.seerah.userdata.DisplaySettingsRepository
import app.seerah.userdata.DisplaySettingsResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-memory [DisplaySettingsRepository] with injectable read/write failures for tests. */
class FakeDisplaySettingsRepository(initial: DisplaySettings = DisplaySettings()) : DisplaySettingsRepository {
    private data class StoreState(val settings: DisplaySettings, val readFailure: DisplaySettingsResult? = null)

    private val state = MutableStateFlow(StoreState(initial))
    private val writeMutex = Mutex()

    var readFailure: DisplaySettingsResult?
        get() = state.value.readFailure
        set(value) {
            require(value !is DisplaySettingsResult.Success) { "Use a typed failure or null." }
            state.update { it.copy(readFailure = value) }
        }

    @Volatile
    var writeFailure: DisplaySettingsResult? = null
        set(value) {
            require(value !is DisplaySettingsResult.Success) { "Use a typed failure or null." }
            field = value
        }

    override fun observeSettings(): Flow<DisplaySettingsResult> = state.transformWhile {
        emit(it.readFailure ?: DisplaySettingsResult.Success(it.settings))
        it.readFailure == null
    }

    override suspend fun updateSettings(transform: (DisplaySettings) -> DisplaySettings): DisplaySettingsResult =
        writeMutex.withLock {
            writeFailure?.let { return@withLock it }
            val next = transform(state.value.settings)
            state.update { it.copy(settings = next) }
            DisplaySettingsResult.Success(next)
        }
}
