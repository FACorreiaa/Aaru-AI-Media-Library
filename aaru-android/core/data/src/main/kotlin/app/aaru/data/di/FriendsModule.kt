package app.aaru.data.di

import app.aaru.data.friends.Friends
import app.aaru.data.friends.FriendsKeeper
import app.aaru.data.session.SessionScoped
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class FriendsModule {
    @Binds
    abstract fun friends(friends: FriendsKeeper): Friends

    @Binds
    @IntoSet
    abstract fun forgets(friends: FriendsKeeper): SessionScoped
}
