package app.seerah.update.di

import android.content.Context
import android.net.Network
import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.AvailableSpaceProvider
import app.seerah.content.Ed25519Verifier
import app.seerah.content.PackageInstaller
import app.seerah.content.PackageStorage
import app.seerah.content.TrustedKeyRingSource
import app.seerah.update.AndroidUpdateClock
import app.seerah.update.AndroidUpdateNetwork
import app.seerah.update.DefaultUpdateRepository
import app.seerah.update.PackageDownloadRunner
import app.seerah.update.TransferToken
import app.seerah.update.UpdateConfig
import app.seerah.update.UpdateDownloadScheduler
import app.seerah.update.UpdateEligibility
import app.seerah.update.UpdateHttpClient
import app.seerah.update.UpdateIndexParser
import app.seerah.update.UpdateNotifications
import app.seerah.update.UpdatePackageTransport
import app.seerah.update.UpdateRepository
import app.seerah.update.UpdateRuntime
import app.seerah.update.UpdateTransferCoordinator
import app.seerah.update.createUpdateStateStore
import app.seerah.update.percent
import app.seerah.update.updateClient
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import okhttp3.Dns
import okhttp3.OkHttpClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class UpdateConnection

@Module
@InstallIn(SingletonComponent::class)
internal object UpdateNetworkModule {
    @Provides
    @Singleton
    @UpdateConnection
    fun provideClient(): OkHttpClient = updateClient().build()
}

@Module
@InstallIn(SingletonComponent::class)
internal object UpdateModule {
    @Provides
    @Singleton
    fun provideUpdatePlatform(
        @ApplicationContext context: Context,
        config: UpdateConfig,
        verifier: Ed25519Verifier,
        keyRing: TrustedKeyRingSource,
        packages: PackageStorage,
        appVersion: AppVersionCodeProvider,
        installer: PackageInstaller,
        space: AvailableSpaceProvider,
        @UpdateConnection client: OkHttpClient,
    ): UpdatePlatform {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val directory = File(context.noBackupFilesDir, "updates/${config.channel.wireName}")
        val runtime =
            UpdateRuntime(createUpdateStateStore(File(directory, "state.json"), scope.coroutineContext), scope)
        val parser = UpdateIndexParser(verifier, config.channel)
        val eligibility = UpdateEligibility(parser, keyRing, packages, appVersion)
        val transfers = UpdateTransferCoordinator(
            runtime,
            config,
            eligibility,
            UpdateDownloadScheduler(context),
            installer,
            PackageDownloadRunner(space::availableBytes),
            File(directory, "archives"),
        )
        val repository = DefaultUpdateRepository(
            UpdateHttpClient(config, client.newBuilder()),
            parser,
            runtime,
            eligibility,
            AndroidUpdateClock(context),
            AndroidUpdateNetwork(context),
            transfers,
        )
        return UpdatePlatform(scope, repository, transfers, client)
    }

    @Provides
    fun provideUpdateRepository(platform: UpdatePlatform): UpdateRepository = platform.repository
}

internal class UpdatePlatform(
    val scope: CoroutineScope,
    val repository: UpdateRepository,
    val transfers: UpdateTransferCoordinator,
    private val client: OkHttpClient,
) {
    val state get() = repository.observeState()

    /** Runs [token]'s transfer on [network] and mirrors its progress into [notifications]. */
    suspend fun run(token: TransferToken, network: Network?, notifications: UpdateNotifications) = coroutineScope {
        val progress = launch {
            state.mapNotNull { it.transfer.percent() }.distinctUntilChanged().collect { percent ->
                if (transfers.mayRetry(token)) notifications.progress(percent)
            }
        }
        try {
            transfer(token, network)
        } finally {
            progress.cancel()
        }
    }

    private suspend fun transfer(token: TransferToken, network: Network?) {
        val networkClient = if (network == null) {
            client
        } else {
            client.newBuilder()
                .socketFactory(network.socketFactory)
                .dns(object : Dns {
                    override fun lookup(hostname: String) = network.getAllByName(hostname).toList()
                })
                .build()
        }
        transfers.run(token, UpdatePackageTransport(networkClient))
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface UpdateTransferEntryPoint {
    fun updatePlatform(): UpdatePlatform
}

internal fun updateTransferPlatform(context: Context): UpdatePlatform =
    EntryPointAccessors.fromApplication(context, UpdateTransferEntryPoint::class.java).updatePlatform()
