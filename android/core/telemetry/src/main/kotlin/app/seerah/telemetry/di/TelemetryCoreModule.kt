package app.seerah.telemetry.di

import android.content.Context
import androidx.datastore.core.DataStore
import app.seerah.analytics.TelemetryMetadataProvider
import app.seerah.telemetry.AndroidTelemetryNetworkPolicy
import app.seerah.telemetry.DefaultTelemetryRuntime
import app.seerah.telemetry.OkHttpAnalyticsUploader
import app.seerah.telemetry.PersistedAnalyticsState
import app.seerah.telemetry.SystemTelemetryClock
import app.seerah.telemetry.TelemetryClock
import app.seerah.telemetry.TelemetryConnection
import app.seerah.telemetry.TelemetryEndpointConfig
import app.seerah.telemetry.TelemetryNetworkPolicy
import app.seerah.telemetry.buildHardenedTelemetryOkHttpClient
import app.seerah.telemetry.createAnalyticsStateStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
internal object TelemetryCoreModule {
    @Provides
    @Singleton
    @TelemetryConnection
    fun provideTelemetryOkHttpClient(): OkHttpClient = buildHardenedTelemetryOkHttpClient()

    @Provides
    @Singleton
    fun provideAnalyticsStateStore(@ApplicationContext context: Context): DataStore<PersistedAnalyticsState> =
        createAnalyticsStateStore(
            file = File(context.noBackupFilesDir, "analytics/state.json"),
            context = SupervisorJob() + Dispatchers.IO,
        )

    @Provides
    @Singleton
    fun provideTelemetryNetworkPolicy(@ApplicationContext context: Context): TelemetryNetworkPolicy =
        AndroidTelemetryNetworkPolicy(context)

    @Provides
    @Singleton
    fun provideTelemetryClock(): TelemetryClock = SystemTelemetryClock

    @Provides
    @Singleton
    fun provideOkHttpAnalyticsUploader(
        @TelemetryConnection client: OkHttpClient,
        config: TelemetryEndpointConfig,
    ): OkHttpAnalyticsUploader = OkHttpAnalyticsUploader(client, config)

    @Provides
    @Singleton
    fun provideDefaultTelemetryRuntime(
        stateStore: DataStore<PersistedAnalyticsState>,
        metadataProvider: TelemetryMetadataProvider,
        networkPolicy: TelemetryNetworkPolicy,
        uploader: OkHttpAnalyticsUploader,
        clock: TelemetryClock,
    ): DefaultTelemetryRuntime = DefaultTelemetryRuntime(
        stateStore = stateStore,
        metadataProvider = metadataProvider,
        networkPolicy = networkPolicy,
        uploader = uploader,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        ioDispatcher = Dispatchers.IO,
        clock = clock,
    )
}
