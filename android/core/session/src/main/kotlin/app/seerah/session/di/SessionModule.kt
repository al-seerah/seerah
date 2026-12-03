package app.seerah.session.di

import app.seerah.session.DefaultSeerahSessionController
import app.seerah.session.SeerahSessionController
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Internal scope used for `:core:session` state observation and debounced persistence. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class SessionScope

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SessionBindingsModule {
    @Binds
    abstract fun bindSessionController(impl: DefaultSeerahSessionController): SeerahSessionController
}

@Module
@InstallIn(SingletonComponent::class)
internal object SessionProvidesModule {
    @Provides
    @Singleton
    @SessionScope
    fun provideSessionScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
