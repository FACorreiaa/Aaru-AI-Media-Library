package app.aaru.data.di

import app.aaru.data.listens.ListenRepository
import app.aaru.data.listens.Listens
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ListenModule {
    @Binds
    abstract fun listens(listens: ListenRepository): Listens
}
