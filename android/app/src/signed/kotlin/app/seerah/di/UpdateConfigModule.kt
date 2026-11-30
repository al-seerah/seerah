package app.seerah.di

import app.seerah.BuildConfig
import app.seerah.update.UpdateChannel
import app.seerah.update.UpdateConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds the update index directory and channel that the build type fixed at compile time (`app/build.gradle.kts`).
 * Debug builds read the `test` channel and every other build type reads `stable`. Nothing at run time can change it.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object UpdateConfigModule {
    @Provides
    @Singleton
    fun provideUpdateConfig(): UpdateConfig = updateConfigFor(BuildConfig.UPDATE_INDEX_URL, BuildConfig.UPDATE_CHANNEL)
}

/** Builds the [UpdateConfig] from the build's two fields. [channel] is an [UpdateChannel] name. */
internal fun updateConfigFor(indexUrl: String, channel: String): UpdateConfig =
    UpdateConfig(indexUrl, UpdateChannel.valueOf(channel))
