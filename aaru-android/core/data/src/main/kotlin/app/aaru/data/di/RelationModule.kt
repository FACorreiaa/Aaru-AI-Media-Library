package app.aaru.data.di

import app.aaru.data.relations.RelationRepository
import app.aaru.data.relations.Relations
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RelationModule {
    @Binds
    abstract fun relations(relations: RelationRepository): Relations
}
