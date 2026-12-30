package app.aaru.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.FirstPicks
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.firstrun.PicksRepository
import app.aaru.data.firstrun.StandingRepository
import app.aaru.data.session.SessionScoped
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

/** What this device remembers of the signed-in account. Signing out empties it. */
@Qualifier
internal annotation class AccountStore

@Module
@InstallIn(SingletonComponent::class)
internal abstract class FirstRunBindings {
    @Binds
    abstract fun firstRun(standing: StandingRepository): FirstRun

    @Binds
    abstract fun sharing(standing: StandingRepository): AiSharing

    @Binds
    abstract fun picks(picks: PicksRepository): FirstPicks

    @Binds
    @IntoSet
    abstract fun standingHeld(standing: StandingRepository): SessionScoped
}

@Module
@InstallIn(SingletonComponent::class)
internal object FirstRunModule {
    @Provides
    @Singleton
    @AccountStore
    fun store(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope) { context.preferencesDataStoreFile("account") }
}
