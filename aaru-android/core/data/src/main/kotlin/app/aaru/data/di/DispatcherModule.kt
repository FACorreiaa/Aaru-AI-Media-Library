package app.aaru.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** For reading and writing files and the network. */
@Qualifier
public annotation class IoDispatcher

/** For work that keeps a processor busy: parsing, sorting, matching. */
@Qualifier
public annotation class DefaultDispatcher

/** For work that outlives the screen that started it. */
@Qualifier
public annotation class ApplicationScope

/** The only place that names a real dispatcher (`ModuleBoundaryTest`): everything else is given one. */
@Module
@InstallIn(SingletonComponent::class)
internal object DispatcherModule {
    @Provides
    @IoDispatcher
    fun io(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun computation(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    @ApplicationScope
    fun scope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher)
}
