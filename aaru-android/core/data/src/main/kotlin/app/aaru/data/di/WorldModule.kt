package app.aaru.data.di

import app.aaru.data.worlds.WorldRepository
import app.aaru.data.worlds.Worlds
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WorldModule {
    @Binds
    abstract fun worlds(worlds: WorldRepository): Worlds
}
