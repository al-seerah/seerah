package app.seerah.content.di

import app.seerah.content.ContentDatabaseManager
import app.seerah.content.ContentDatabaseSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SignedContentSourceModule {
    @Binds
    abstract fun bindContentDatabaseSource(source: ContentDatabaseManager): ContentDatabaseSource
}
