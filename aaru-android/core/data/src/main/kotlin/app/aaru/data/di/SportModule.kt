package app.aaru.data.di

import app.aaru.data.session.SessionScoped
import app.aaru.data.sports.SportMarkKeeper
import app.aaru.data.sports.SportMarks
import app.aaru.data.sports.SportRepository
import app.aaru.data.sports.Sports
import app.aaru.data.sports.SportsHere
import app.aaru.data.sports.SportsHereRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SportModule {
    @Binds
    abstract fun sports(sports: SportRepository): Sports

    @Binds
    abstract fun marks(marks: SportMarkKeeper): SportMarks

    @Binds
    @IntoSet
    abstract fun heldMarks(marks: SportMarkKeeper): SessionScoped

    @Binds
    abstract fun here(here: SportsHereRepository): SportsHere

    @Binds
    @IntoSet
    abstract fun heldSetting(here: SportsHereRepository): SessionScoped
}
