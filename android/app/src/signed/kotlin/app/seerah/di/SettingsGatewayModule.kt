package app.seerah.di

import app.seerah.settings.SettingsCheckFailure
import app.seerah.settings.SettingsCheckOutcome
import app.seerah.settings.SettingsOfferAvailability
import app.seerah.settings.SettingsPackageOffer
import app.seerah.settings.SettingsTransferFailure
import app.seerah.settings.SettingsTransferOutcome
import app.seerah.settings.SettingsTransferStatus
import app.seerah.settings.SettingsUpdateGateway
import app.seerah.settings.SettingsUpdateOffer
import app.seerah.settings.SettingsUpdateSnapshot
import app.seerah.update.OfferId
import app.seerah.update.PackageUpdate
import app.seerah.update.TransferFailure
import app.seerah.update.TransferState
import app.seerah.update.UpdateAvailability
import app.seerah.update.UpdateCheckFailure
import app.seerah.update.UpdateCheckResult
import app.seerah.update.UpdateOffer
import app.seerah.update.UpdateRepository
import app.seerah.update.UpdateState
import app.seerah.update.UpdateTransferResult
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val OFFER_PREFIX = "seerah-offer:"

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsGatewayModule {
    @Provides
    @Singleton
    fun provideSettingsUpdateGateway(repository: UpdateRepository): SettingsUpdateGateway = SignedSettingsUpdateGateway(
        repository = repository,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )
}

internal class SignedSettingsUpdateGateway(private val repository: UpdateRepository, scope: CoroutineScope) :
    SettingsUpdateGateway {
    override val isSupported: Boolean = true

    private val offerTokens = mutableMapOf<String, OfferId>()

    override val state: StateFlow<SettingsUpdateSnapshot> = repository.observeState()
        .map { updateState ->
            updateState.offer?.let { offer ->
                val key = offerKey(offer)
                synchronized(offerTokens) {
                    offerTokens[key] = offer.id
                }
            }
            updateState.toGatewaySnapshot()
        }
        .stateIn(scope, SharingStarted.Eagerly, repository.observeState().value.toGatewaySnapshot())

    override suspend fun checkNow(): SettingsCheckOutcome = when (val result = repository.checkNow()) {
        is UpdateCheckResult.Checked -> SettingsCheckOutcome.Checked
        is UpdateCheckResult.Failed -> SettingsCheckOutcome.Failed(result.reason.toGatewayFailure())
        is UpdateCheckResult.Skipped -> SettingsCheckOutcome.Failed(SettingsCheckFailure.NETWORK)
    }

    override suspend fun startDownload(offerId: String): SettingsTransferOutcome {
        val resolved = synchronized(offerTokens) { offerTokens[offerId] }
            ?: return SettingsTransferOutcome.StaleOffer
        return repository.startDownload(resolved).toGatewayOutcome()
    }

    override suspend fun resumeDownload(): SettingsTransferOutcome = repository.resumeDownload().toGatewayOutcome()

    override suspend fun cancelDownload(): SettingsTransferOutcome = repository.cancelDownload().toGatewayOutcome()

    private fun offerKey(offer: UpdateOffer): String = buildString {
        append(OFFER_PREFIX)
        append(offer.totalDownloadBytes)
        for (pkg in offer.packages) {
            append('|')
            append(pkg.kind.wireName)
            append(':')
            append(pkg.availableVersion)
            append(':')
            append(pkg.availability.name)
        }
    }
}

internal fun UpdateState.toGatewaySnapshot(): SettingsUpdateSnapshot {
    val mappedOffer = offer?.let { liveOffer ->
        SettingsUpdateOffer(
            id = buildString {
                append(OFFER_PREFIX)
                append(liveOffer.totalDownloadBytes)
                for (pkg in liveOffer.packages) {
                    append('|')
                    append(pkg.kind.wireName)
                    append(':')
                    append(pkg.availableVersion)
                    append(':')
                    append(pkg.availability.name)
                }
            },
            packages = liveOffer.packages.map(PackageUpdate::toGatewayPackage),
            totalDownloadBytes = liveOffer.totalDownloadBytes,
        )
    }
    return SettingsUpdateSnapshot(
        isLoading = isLoading,
        offer = mappedOffer,
        latestCheckFailure = (latestCheck as? UpdateCheckResult.Failed)?.reason?.toGatewayFailure(),
        transfer = transfer.toGatewayTransfer(),
    )
}

private fun PackageUpdate.toGatewayPackage(): SettingsPackageOffer = SettingsPackageOffer(
    kind = kind,
    availability = when (availability) {
        UpdateAvailability.UP_TO_DATE -> SettingsOfferAvailability.UP_TO_DATE
        UpdateAvailability.AVAILABLE -> SettingsOfferAvailability.AVAILABLE
        UpdateAvailability.NEEDS_NEWER_APP -> SettingsOfferAvailability.NEEDS_NEWER_APP
    },
    installedVersion = installedVersion,
    availableVersion = availableVersion,
    requiredAppVersion = requiredAppVersion,
    archiveBytes = archiveBytes,
)

internal fun TransferState.toGatewayTransfer(): SettingsTransferStatus = when (this) {
    TransferState.Idle -> SettingsTransferStatus.Idle
    is TransferState.Queued -> SettingsTransferStatus.Queued(totalBytes)
    is TransferState.Running -> SettingsTransferStatus.Downloading(transferredBytes, totalBytes)
    is TransferState.Installing -> SettingsTransferStatus.Installing(kind)
    is TransferState.Paused -> SettingsTransferStatus.Paused(reason.toGatewayFailure(), canResume, neededBytes)
    TransferState.Complete -> SettingsTransferStatus.Complete
    TransferState.Cancelled -> SettingsTransferStatus.Cancelled
    is TransferState.Failed -> SettingsTransferStatus.Failed(reason.toGatewayFailure())
}

private fun UpdateCheckFailure.toGatewayFailure(): SettingsCheckFailure = when (this) {
    UpdateCheckFailure.KEY_RING_UNAVAILABLE -> SettingsCheckFailure.KEY_RING_UNAVAILABLE
    UpdateCheckFailure.NETWORK -> SettingsCheckFailure.NETWORK
    UpdateCheckFailure.INDEX_SIGNATURE -> SettingsCheckFailure.INDEX_SIGNATURE
    UpdateCheckFailure.INVALID_INDEX -> SettingsCheckFailure.INVALID_INDEX
    UpdateCheckFailure.UNSUPPORTED_FORMAT -> SettingsCheckFailure.UNSUPPORTED_FORMAT
    UpdateCheckFailure.STALE_INDEX -> SettingsCheckFailure.STALE_INDEX
    UpdateCheckFailure.LOCAL_STATE -> SettingsCheckFailure.LOCAL_STATE
}

private fun TransferFailure.toGatewayFailure(): SettingsTransferFailure = when (this) {
    TransferFailure.NETWORK -> SettingsTransferFailure.NETWORK
    TransferFailure.HTTP -> SettingsTransferFailure.HTTP
    TransferFailure.BAD_RANGE -> SettingsTransferFailure.BAD_RANGE
    TransferFailure.INTEGRITY -> SettingsTransferFailure.INTEGRITY
    TransferFailure.STORAGE -> SettingsTransferFailure.STORAGE
    TransferFailure.LOCAL_STATE -> SettingsTransferFailure.LOCAL_STATE
    TransferFailure.PACKAGE_REJECTED -> SettingsTransferFailure.PACKAGE_REJECTED
    TransferFailure.OFFER_CHANGED -> SettingsTransferFailure.OFFER_CHANGED
    TransferFailure.SCHEDULER -> SettingsTransferFailure.SCHEDULER
    TransferFailure.INTERRUPTED -> SettingsTransferFailure.INTERRUPTED
}

private fun UpdateTransferResult.toGatewayOutcome(): SettingsTransferOutcome = when (this) {
    UpdateTransferResult.Started,
    UpdateTransferResult.AlreadyActive,
    -> SettingsTransferOutcome.Started

    UpdateTransferResult.Busy -> SettingsTransferOutcome.Failed(SettingsTransferFailure.SCHEDULER)

    UpdateTransferResult.StaleOffer -> SettingsTransferOutcome.StaleOffer

    UpdateTransferResult.NoActiveTransfer -> SettingsTransferOutcome.NoActiveTransfer

    UpdateTransferResult.Cancelled -> SettingsTransferOutcome.Cancelled

    is UpdateTransferResult.Failed -> SettingsTransferOutcome.Failed(reason.toGatewayFailure())
}
