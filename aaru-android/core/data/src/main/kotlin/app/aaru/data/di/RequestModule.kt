package app.aaru.data.di

import app.aaru.data.requests.RequestRepository
import app.aaru.data.requests.Requests
import app.aaru.data.session.SessionScoped
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RequestModule {
    @Binds
    abstract fun requests(requests: RequestRepository): Requests

    @Binds
    @IntoSet
    abstract fun held(requests: RequestRepository): SessionScoped
}
