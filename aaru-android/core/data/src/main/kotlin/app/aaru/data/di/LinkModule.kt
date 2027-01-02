package app.aaru.data.di

import app.aaru.data.links.OpenedLinks
import app.aaru.data.links.OpenedLinksRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LinkModule {
    @Binds
    abstract fun links(links: OpenedLinksRepository): OpenedLinks
}
