package app.seerah.content.preview

import app.seerah.content.ContentDatabaseSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PreviewContentModule {
    @Binds
    abstract fun bindContentDatabaseSource(source: PreviewContentSource): ContentDatabaseSource

    @Binds
    abstract fun bindPreviewContentController(source: PreviewContentSource): PreviewContentController
}
