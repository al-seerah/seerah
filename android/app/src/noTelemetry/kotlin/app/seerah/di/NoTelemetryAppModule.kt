package app.seerah.di

import app.seerah.analytics.AnalyticsConsentRepository
import app.seerah.analytics.AnalyticsSessionHost
import app.seerah.analytics.AnalyticsTracker
import app.seerah.analytics.NoOpAnalyticsSessionHost
import app.seerah.analytics.NoOpAnalyticsTracker
import app.seerah.analytics.UnsupportedAnalyticsConsentRepository
import app.seerah.settings.FeedbackGateway
import app.seerah.settings.UnsupportedFeedbackGateway
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** No-op analytics bindings installed in `preview`, `benchmark`, `nonMinifiedRelease`, and `benchmarkRelease`. */
@Module
@InstallIn(SingletonComponent::class)
internal object NoTelemetryAppModule {
    @Provides
    @Singleton
    fun provideAnalyticsTracker(): AnalyticsTracker = NoOpAnalyticsTracker

    @Provides
    @Singleton
    fun provideAnalyticsConsentRepository(): AnalyticsConsentRepository = UnsupportedAnalyticsConsentRepository

    @Provides
    @Singleton
    fun provideAnalyticsSessionHost(): AnalyticsSessionHost = NoOpAnalyticsSessionHost

    @Provides
    @Singleton
    fun provideFeedbackGateway(): FeedbackGateway = UnsupportedFeedbackGateway
}
