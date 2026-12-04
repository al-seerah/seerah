package app.seerah.userdata.di

import android.content.Context
import app.seerah.userdata.DataStoreDisplaySettingsRepository
import app.seerah.userdata.DataStoreReadingProgressRepository
import app.seerah.userdata.DataStoreUserDataRepository
import app.seerah.userdata.DisplaySettingsRepository
import app.seerah.userdata.ReadingProgressRepository
import app.seerah.userdata.UserDataRepository
import app.seerah.userdata.createDisplaySettingsStore
import app.seerah.userdata.createExploreSessionStore
import app.seerah.userdata.createReadingProgressStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private const val SESSION_FILE = "datastore/explore-session.json"
private const val DISPLAY_SETTINGS_FILE = "datastore/display-settings.json"
private const val READING_PROGRESS_FILE = "datastore/reading-progress.json"

/** Dispatcher used for local session storage. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class UserDataIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal object UserDataModule {
    @Provides
    @UserDataIoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun provideUserDataRepository(
        @ApplicationContext context: Context,
        @UserDataIoDispatcher dispatcher: CoroutineDispatcher,
    ): UserDataRepository = DataStoreUserDataRepository(
        createExploreSessionStore(File(context.filesDir, SESSION_FILE), SupervisorJob() + dispatcher),
    )

    @Provides
    @Singleton
    fun provideDisplaySettingsRepository(
        @ApplicationContext context: Context,
        @UserDataIoDispatcher dispatcher: CoroutineDispatcher,
    ): DisplaySettingsRepository = DataStoreDisplaySettingsRepository(
        createDisplaySettingsStore(File(context.filesDir, DISPLAY_SETTINGS_FILE), SupervisorJob() + dispatcher),
    )

    @Provides
    @Singleton
    fun provideReadingProgressRepository(
        @ApplicationContext context: Context,
        @UserDataIoDispatcher dispatcher: CoroutineDispatcher,
    ): ReadingProgressRepository = DataStoreReadingProgressRepository(
        createReadingProgressStore(File(context.filesDir, READING_PROGRESS_FILE), SupervisorJob() + dispatcher),
    )
}
