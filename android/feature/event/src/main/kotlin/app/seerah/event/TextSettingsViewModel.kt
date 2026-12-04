package app.seerah.event

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.userdata.DisplaySettings
import app.seerah.userdata.DisplaySettingsRepository
import app.seerah.userdata.DisplaySettingsResult
import app.seerah.userdata.ReaderTextSize
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** Reads and updates persisted reader text size for [TextSettingsSheet]. */
@HiltViewModel
class TextSettingsViewModel @Inject constructor(private val displaySettingsRepository: DisplaySettingsRepository) :
    ViewModel() {
    val selectedSize: StateFlow<ReaderTextSize> = displaySettingsRepository.observeSettings()
        .map { result ->
            (result as? DisplaySettingsResult.Success)?.settings?.readerTextSize ?: ReaderTextSize.MEDIUM
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ReaderTextSize.MEDIUM,
        )

    fun onSelectSize(size: ReaderTextSize) {
        viewModelScope.launch {
            displaySettingsRepository.updateSettings { current ->
                current.copy(readerTextSize = size)
            }
        }
    }
}
