package app.seerah.update.di

import android.content.Context
import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.Ed25519Verifier
import app.seerah.content.PackageStorage
import app.seerah.content.TrustedKeyRingSource
import app.seerah.update.AndroidUpdateClock
import app.seerah.update.AndroidUpdateNetwork
import app.seerah.update.DefaultUpdateRepository
import app.seerah.update.UpdateConfig
import app.seerah.update.UpdateHttpClient
import app.seerah.update.UpdateIndexParser
import app.seerah.update.UpdateRepository
import app.seerah.update.createUpdateStateStore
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

@Module
@InstallIn(SingletonComponent::class)
internal object UpdateModule {
    @Provides
    @Singleton
    fun provideUpdateRepository(
        @ApplicationContext context: Context,
        config: UpdateConfig,
        verifier: Ed25519Verifier,
        keyRing: TrustedKeyRingSource,
        packages: PackageStorage,
        appVersion: AppVersionCodeProvider,
    ): UpdateRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = createUpdateStateStore(
            File(context.noBackupFilesDir, "updates/${config.channel.wireName}/state.json"),
            scope.coroutineContext,
        )
        return DefaultUpdateRepository(
            UpdateHttpClient(config),
            UpdateIndexParser(verifier, config.channel),
            store,
            keyRing,
            packages,
            appVersion,
            AndroidUpdateClock(context),
            AndroidUpdateNetwork(context),
            scope,
        )
    }
}
