package app.seerah.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.analytics.AnalyticsConsentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val PRIVACY_STOP_TIMEOUT_MILLIS = 5_000L

@Immutable
data class PrivacyUiState(val analyticsSupported: Boolean = false, val analyticsEnabled: Boolean = false)

@HiltViewModel
class PrivacyViewModel @Inject constructor(private val consentRepository: AnalyticsConsentRepository) : ViewModel() {
    val uiState: StateFlow<PrivacyUiState> = consentRepository.consentEnabled
        .map { enabled ->
            PrivacyUiState(
                analyticsSupported = consentRepository.isSupported,
                analyticsEnabled = enabled,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(PRIVACY_STOP_TIMEOUT_MILLIS),
            initialValue = PrivacyUiState(
                analyticsSupported = consentRepository.isSupported,
                analyticsEnabled = consentRepository.consentEnabled.value,
            ),
        )

    fun onSetAnalyticsEnabled(enabled: Boolean) {
        if (!consentRepository.isSupported) return
        viewModelScope.launch {
            consentRepository.setConsentEnabled(enabled)
        }
    }
}
