package app.seerah.di

import app.seerah.analytics.AnalyticsSessionHost
import app.seerah.content.ContentRepository
import app.seerah.content.PackageStorageMaintenance
import app.seerah.startup.StartupCoordinator
import app.seerah.update.UpdateRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
internal object StartupModule {
    @Provides
    @Singleton
    fun provideStartupCoordinator(
        content: ContentRepository,
        maintenance: PackageStorageMaintenance,
        updates: Provider<UpdateRepository>,
        analyticsSessionHost: AnalyticsSessionHost,
    ): StartupCoordinator = StartupCoordinator(
        content = content,
        maintenance = maintenance,
        updates = updates,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        ioDispatcher = Dispatchers.IO,
        analyticsSessionHost = analyticsSessionHost,
    )
}
