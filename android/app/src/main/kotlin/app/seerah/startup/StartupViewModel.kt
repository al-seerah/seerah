package app.seerah.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.content.ContentRepository
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** How long the state stays active after the last collector leaves, so a rotation does not restart the work. */
private const val STOP_TIMEOUT_MILLIS = 5_000L

/** Exposes the one [StartupUiState] built from the content state and the installed map package. */
@HiltViewModel
class StartupViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    private val packageStorage: PackageStorage,
) : ViewModel() {
    /** The current screen state. It is [StartupUiState.Loading] until both inputs have reported. */
    val uiState: StateFlow<StartupUiState> = combine(
        contentRepository.observeContentState(),
        observeMapAvailability(),
        ::startupUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), StartupUiState.Loading)

    init {
        // The storage reports Loading until something reads the installed packages from disk. Signed builds do that
        // through the content manager, but the startup state must not depend on another component's side effect.
        viewModelScope.launch { packageStorage.currentInstalled(PackageKind.MAP) }
    }

    /** Retries loading or repairing active content after a transient or recoverable failure. */
    fun retryContent() {
        contentRepository.retry()
    }

    /**
     * An installed map counts only when its metadata can be read. A read failure means the map is broken.
     *
     * An installed map reports [MapAvailability.Checking] first, so a slow read never holds back a content state that
     * does not depend on the map. A newer installed state cancels an older read, so a superseded read is never shown.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeMapAvailability(): Flow<MapAvailability> =
        packageStorage.observeInstalled(PackageKind.MAP).transformLatest { installed ->
            when (installed) {
                InstalledPackageState.Loading -> emit(MapAvailability.Checking)

                InstalledPackageState.NotInstalled -> emit(MapAvailability.Unavailable)

                is InstalledPackageState.Installed -> {
                    emit(MapAvailability.Checking)
                    emit(packageStorage.readActiveMapMetadata(installed.info).toMapAvailability())
                }
            }
        }

    private fun PackageResult<*>.toMapAvailability(): MapAvailability = when (this) {
        is PackageResult.Success -> MapAvailability.Available
        is PackageResult.Failure -> MapAvailability.Unavailable
    }
}
