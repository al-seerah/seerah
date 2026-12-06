package app.seerah.di

import android.content.Context
import app.seerah.BuildConfig
import app.seerah.analytics.AnalyticsConsentRepository
import app.seerah.analytics.AnalyticsSessionHost
import app.seerah.analytics.AnalyticsTracker
import app.seerah.analytics.TelemetryFormFactor
import app.seerah.analytics.TelemetryMetadataProvider
import app.seerah.content.PackageKind
import app.seerah.content.PackageStorage
import app.seerah.settings.FeedbackGateway
import app.seerah.telemetry.DefaultTelemetryRuntime
import app.seerah.telemetry.TelemetryChannel
import app.seerah.telemetry.TelemetryConnection
import app.seerah.telemetry.TelemetryEndpointConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient

private const val TABLET_SMALLEST_WIDTH_DP = 600

/**
 * Binds `:core:telemetry` in `debug` and `release` builds with compile-time endpoint configuration
 * and metadata resolved from [PackageStorage] and device display width.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object TelemetryAppModule {
    @Provides
    @Singleton
    fun provideTelemetryEndpointConfig(): TelemetryEndpointConfig = telemetryConfigFor(
        baseUrl = BuildConfig.TELEMETRY_BASE_URL,
        channel = BuildConfig.TELEMETRY_CHANNEL,
        appVersion = BuildConfig.VERSION_NAME,
        appVersionCode = BuildConfig.VERSION_CODE,
    )

    @Provides
    @Singleton
    fun provideTelemetryMetadataProvider(
        @ApplicationContext context: Context,
        packageStorage: PackageStorage,
    ): TelemetryMetadataProvider = object : TelemetryMetadataProvider {
        override suspend fun currentContentVersion(): Int? =
            packageStorage.currentInstalled(PackageKind.CONTENT)?.version

        override suspend fun currentMapVersion(): Int? = packageStorage.currentInstalled(PackageKind.MAP)?.version

        override fun formFactor(): TelemetryFormFactor =
            if (context.resources.configuration.smallestScreenWidthDp >= TABLET_SMALLEST_WIDTH_DP) {
                TelemetryFormFactor.TABLET
            } else {
                TelemetryFormFactor.PHONE
            }
    }

    @Provides
    @Singleton
    fun provideAnalyticsTracker(runtime: DefaultTelemetryRuntime): AnalyticsTracker = runtime

    @Provides
    @Singleton
    fun provideAnalyticsConsentRepository(runtime: DefaultTelemetryRuntime): AnalyticsConsentRepository = runtime

    @Provides
    @Singleton
    fun provideAnalyticsSessionHost(runtime: DefaultTelemetryRuntime): AnalyticsSessionHost = runtime

    @Provides
    @Singleton
    fun provideFeedbackGateway(
        @TelemetryConnection client: OkHttpClient,
        config: TelemetryEndpointConfig,
        metadataProvider: TelemetryMetadataProvider,
    ): FeedbackGateway = OkHttpFeedbackGateway(
        baseClient = client,
        config = config,
        metadataProvider = metadataProvider,
    )
}

/** Builds [TelemetryEndpointConfig] from compile-time `BuildConfig` fields. */
internal fun telemetryConfigFor(
    baseUrl: String,
    channel: String,
    appVersion: String,
    appVersionCode: Int,
): TelemetryEndpointConfig = TelemetryEndpointConfig(
    baseUrl = baseUrl,
    channel = TelemetryChannel.valueOf(channel),
    appVersion = appVersion,
    appVersionCode = appVersionCode,
)
