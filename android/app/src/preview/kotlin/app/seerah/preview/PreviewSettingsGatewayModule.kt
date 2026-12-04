package app.seerah.preview

import app.seerah.settings.SettingsCheckFailure
import app.seerah.settings.SettingsCheckOutcome
import app.seerah.settings.SettingsTransferOutcome
import app.seerah.settings.SettingsUpdateGateway
import app.seerah.settings.SettingsUpdateSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Preview-only stub keeping `:core:update` completely out of the local preview APK. */
@Module
@InstallIn(SingletonComponent::class)
internal object PreviewSettingsGatewayModule {
    @Provides
    @Singleton
    fun provideSettingsUpdateGateway(): SettingsUpdateGateway = object : SettingsUpdateGateway {
        private val snapshot = MutableStateFlow(SettingsUpdateSnapshot())
        override val isSupported: Boolean = false
        override val state: StateFlow<SettingsUpdateSnapshot> = snapshot.asStateFlow()
        override suspend fun checkNow() = SettingsCheckOutcome.Failed(SettingsCheckFailure.NETWORK)
        override suspend fun startDownload(offerId: String) = SettingsTransferOutcome.NoActiveTransfer
        override suspend fun resumeDownload() = SettingsTransferOutcome.NoActiveTransfer
        override suspend fun cancelDownload() = SettingsTransferOutcome.NoActiveTransfer
    }
}
