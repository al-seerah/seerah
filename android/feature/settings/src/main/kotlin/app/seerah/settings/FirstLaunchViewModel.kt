package app.seerah.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.analytics.AnalyticsConsentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val FIRST_LAUNCH_STOP_TIMEOUT_MILLIS = 5_000L

@Immutable
sealed interface FirstLaunchStep {
    data object Welcome : FirstLaunchStep
    data object Checking : FirstLaunchStep
    data class NoConnection(val reason: SettingsCheckFailure) : FirstLaunchStep
    data object EmptyChannel : FirstLaunchStep
    data class DownloadReady(val offer: SettingsUpdateOffer) : FirstLaunchStep
    data class NeedsAppUpdate(val requiredAppVersion: Int) : FirstLaunchStep
    data class Transferring(val status: SettingsTransferStatus) : FirstLaunchStep
}

@HiltViewModel
class FirstLaunchViewModel @Inject constructor(
    private val updateGateway: SettingsUpdateGateway,
    private val consentRepository: AnalyticsConsentRepository,
) : ViewModel() {
    private val hasStartedSetup = MutableStateFlow(false)
    private val isChecking = MutableStateFlow(false)
    private val checkFailure = MutableStateFlow<SettingsCheckFailure?>(null)

    val analyticsSupported: Boolean = consentRepository.isSupported
    val analyticsEnabled: StateFlow<Boolean> = consentRepository.consentEnabled

    val step: StateFlow<FirstLaunchStep> = combine(
        hasStartedSetup,
        isChecking,
        checkFailure,
        updateGateway.state,
    ) { started, checking, error, updateState ->
        resolveFirstLaunchStep(started, checking, error, updateState)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(FIRST_LAUNCH_STOP_TIMEOUT_MILLIS), FirstLaunchStep.Welcome)

    /** Begins the D1 setup flow with an explicit `checkNow()` request (never `checkIfDue()`). */
    fun onStartSetup() {
        if (isChecking.value) return
        hasStartedSetup.value = true
        viewModelScope.launch {
            isChecking.value = true
            checkFailure.value = null
            when (val outcome = updateGateway.checkNow()) {
                SettingsCheckOutcome.Checked -> Unit
                is SettingsCheckOutcome.Failed -> checkFailure.value = outcome.reason
            }
            isChecking.value = false
        }
    }

    fun onStartDownload(offerId: String) {
        viewModelScope.launch {
            updateGateway.startDownload(offerId)
        }
    }

    fun onResumeDownload() {
        viewModelScope.launch {
            updateGateway.resumeDownload()
        }
    }

    fun onCancelDownload() {
        viewModelScope.launch {
            updateGateway.cancelDownload()
        }
    }

    fun onSetAnalyticsEnabled(enabled: Boolean) {
        if (!consentRepository.isSupported) return
        viewModelScope.launch {
            consentRepository.setConsentEnabled(enabled)
        }
    }

    private fun resolveFirstLaunchStep(
        started: Boolean,
        checking: Boolean,
        error: SettingsCheckFailure?,
        updateState: SettingsUpdateSnapshot,
    ): FirstLaunchStep {
        val transfer = updateState.transfer
        if (transfer is SettingsTransferStatus.Queued ||
            transfer is SettingsTransferStatus.Downloading ||
            transfer is SettingsTransferStatus.Installing ||
            transfer is SettingsTransferStatus.Paused ||
            transfer is SettingsTransferStatus.Failed
        ) {
            return FirstLaunchStep.Transferring(transfer)
        }
        if (checking) return FirstLaunchStep.Checking
        val offer = updateState.offer
        if (!started && offer == null) return FirstLaunchStep.Welcome
        if (offer != null) {
            val needsApp = offer.packages.firstOrNull { it.availability == SettingsOfferAvailability.NEEDS_NEWER_APP }
            if (needsApp != null) return FirstLaunchStep.NeedsAppUpdate(needsApp.requiredAppVersion)
            if (offer.packages.any { it.availability == SettingsOfferAvailability.AVAILABLE }) {
                return FirstLaunchStep.DownloadReady(offer)
            }
            if (error == null) return FirstLaunchStep.EmptyChannel
        }
        if (error != null) return FirstLaunchStep.NoConnection(error)
        return FirstLaunchStep.Welcome
    }
}
