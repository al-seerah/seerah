package app.seerah.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.seerah.analytics.AnalyticsConsentRepository
import app.seerah.content.ContentRepository
import app.seerah.content.ContentState
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import app.seerah.model.MapCredit
import app.seerah.model.SourceWork
import app.seerah.userdata.DisplaySettingsRepository
import app.seerah.userdata.DisplaySettingsResult
import app.seerah.userdata.ReaderTextSize
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

@Immutable
data class SettingsUiState(
    val contentVersion: String? = null,
    val installedContentPackageVersion: Int? = null,
    val installedMapPackageVersion: Int? = null,
    val textSize: ReaderTextSize = ReaderTextSize.MEDIUM,
    val sources: List<SourceWork> = emptyList(),
    val mapCredits: List<MapCredit> = emptyList(),
    val updatesSupported: Boolean = false,
    val updateSnapshot: SettingsUpdateSnapshot = SettingsUpdateSnapshot(),
    val isCheckingNow: Boolean = false,
    val oneShotCheckError: SettingsCheckFailure? = null,
    val analyticsSupported: Boolean = false,
    val analyticsEnabled: Boolean = false,
    val feedbackSupported: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    contentRepository: ContentRepository,
    private val packageStorage: PackageStorage,
    displaySettingsRepository: DisplaySettingsRepository,
    private val updateGateway: SettingsUpdateGateway,
    private val analyticsConsentRepository: AnalyticsConsentRepository,
    private val feedbackGateway: FeedbackGateway,
) : ViewModel() {
    private val isCheckingNow = MutableStateFlow(false)
    private val oneShotCheckError = MutableStateFlow<SettingsCheckFailure?>(null)

    init {
        viewModelScope.launch { packageStorage.currentInstalled(PackageKind.CONTENT) }
        viewModelScope.launch { packageStorage.currentInstalled(PackageKind.MAP) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val mapCreditsFlow: Flow<List<MapCredit>> =
        packageStorage.observeInstalled(PackageKind.MAP).transformLatest { installed ->
            when (installed) {
                is InstalledPackageState.Installed -> {
                    val credits = when (val meta = packageStorage.readActiveMapMetadata(installed.info)) {
                        is PackageResult.Success -> meta.value.credits
                        is PackageResult.Failure -> emptyList()
                    }
                    emit(credits)
                }

                InstalledPackageState.Loading,
                InstalledPackageState.NotInstalled,
                -> emit(emptyList())
            }
        }

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            contentRepository.observeContentState(),
            packageStorage.observeInstalled(PackageKind.CONTENT),
            packageStorage.observeInstalled(PackageKind.MAP),
            displaySettingsRepository.observeSettings(),
            mapCreditsFlow,
        ) { content, contentPkg, mapPkg, display, credits ->
            BaseInfo(content, contentPkg, mapPkg, display, credits)
        },
        updateGateway.state,
        analyticsConsentRepository.consentEnabled,
        isCheckingNow,
        oneShotCheckError,
    ) { base, updates, consentEnabled, checking, checkError ->
        val readyCorpus = (base.content as? ContentState.Ready)?.corpus
        val sources = readyCorpus?.sources?.values
            ?.sortedWith(compareBy<SourceWork> { it.kind.ordinal }.thenBy { it.work }.thenBy { it.id })
            .orEmpty()
        SettingsUiState(
            contentVersion = readyCorpus?.summary?.contentVersion,
            installedContentPackageVersion = (base.contentPkg as? InstalledPackageState.Installed)?.info?.version,
            installedMapPackageVersion = (base.mapPkg as? InstalledPackageState.Installed)?.info?.version,
            textSize = (base.display as? DisplaySettingsResult.Success)?.settings?.readerTextSize
                ?: ReaderTextSize.MEDIUM,
            sources = sources,
            mapCredits = base.credits,
            updatesSupported = updateGateway.isSupported,
            updateSnapshot = updates,
            isCheckingNow = checking,
            oneShotCheckError = checkError,
            analyticsSupported = analyticsConsentRepository.isSupported,
            analyticsEnabled = consentEnabled,
            feedbackSupported = feedbackGateway.isSupported,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        SettingsUiState(
            analyticsSupported = analyticsConsentRepository.isSupported,
            analyticsEnabled = analyticsConsentRepository.consentEnabled.value,
            feedbackSupported = feedbackGateway.isSupported,
        ),
    )

    fun onCheckNow() {
        if (!updateGateway.isSupported || isCheckingNow.value) return
        viewModelScope.launch {
            isCheckingNow.value = true
            oneShotCheckError.value = null
            when (val outcome = updateGateway.checkNow()) {
                SettingsCheckOutcome.Checked -> Unit
                is SettingsCheckOutcome.Failed -> oneShotCheckError.value = outcome.reason
            }
            isCheckingNow.value = false
        }
    }

    fun onStartDownload(offerId: String) {
        if (!updateGateway.isSupported) return
        viewModelScope.launch {
            oneShotCheckError.value = null
            updateGateway.startDownload(offerId)
        }
    }

    fun onResumeDownload() {
        if (!updateGateway.isSupported) return
        viewModelScope.launch {
            oneShotCheckError.value = null
            updateGateway.resumeDownload()
        }
    }

    fun onCancelDownload() {
        if (!updateGateway.isSupported) return
        viewModelScope.launch {
            updateGateway.cancelDownload()
        }
    }

    private data class BaseInfo(
        val content: ContentState,
        val contentPkg: InstalledPackageState,
        val mapPkg: InstalledPackageState,
        val display: DisplaySettingsResult,
        val credits: List<MapCredit>,
    )
}
