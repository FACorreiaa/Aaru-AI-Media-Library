package app.aaru.data.di

import app.aaru.data.concerts.ConcertRepository
import app.aaru.data.concerts.Concerts
import app.aaru.data.concerts.DeviceWhereabouts
import app.aaru.data.concerts.Whereabouts
import app.aaru.data.session.SessionScoped
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ConcertModule {
    @Binds
    abstract fun concerts(concerts: ConcertRepository): Concerts

    @Binds
    @IntoSet
    abstract fun held(concerts: ConcertRepository): SessionScoped

    @Binds
    abstract fun whereabouts(device: DeviceWhereabouts): Whereabouts
}
