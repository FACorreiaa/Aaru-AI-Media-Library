package app.aaru.data.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.data.calendar.AiringCalendar
import app.aaru.data.calendar.AiringRepository
import app.aaru.data.catalog.CatalogRepository
import app.aaru.data.catalog.CatalogSearch
import app.aaru.data.discover.Discover
import app.aaru.data.discover.DiscoverRepository
import app.aaru.data.history.Journal
import app.aaru.data.history.JournalRepository
import app.aaru.data.home.Home
import app.aaru.data.home.HomeDao
import app.aaru.data.home.HomeFeed
import app.aaru.data.home.HomeRepository
import app.aaru.data.library.Library
import app.aaru.data.library.LibraryDao
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.LibraryRepository
import app.aaru.data.library.SyncedShelf
import app.aaru.data.lists.ListPages
import app.aaru.data.lists.ListRepository
import app.aaru.data.lists.Lists
import app.aaru.data.session.SessionScoped
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.StoredDisplaySettings
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleRepository
import app.aaru.data.widgets.WidgetRepository
import app.aaru.data.widgets.Widgets
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LibraryBindings {
    @Binds
    abstract fun library(library: LibraryRepository): Library

    @Binds
    abstract fun search(catalog: CatalogRepository): CatalogSearch

    @Binds
    abstract fun journal(journal: JournalRepository): Journal

    @Binds
    abstract fun pages(titles: TitleRepository): TitlePages

    @Binds
    abstract fun home(home: HomeRepository): Home

    @Binds
    abstract fun discover(discover: DiscoverRepository): Discover

    @Binds
    abstract fun calendar(calendar: AiringRepository): AiringCalendar

    @Binds
    abstract fun lists(lists: ListRepository): Lists

    @Binds
    abstract fun widgets(widgets: WidgetRepository): Widgets
}

/** What a session holds, and drops when it ends. */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class HeldBindings {
    @Binds
    @IntoSet
    abstract fun listsHeld(lists: ListRepository): SessionScoped

    @Binds
    @IntoSet
    abstract fun homeParts(home: HomeFeed): SessionScoped

    @Binds
    @IntoSet
    abstract fun shelf(shelf: SyncedShelf): SessionScoped
}

@Module
@InstallIn(SingletonComponent::class)
internal object LibraryModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): LibraryDatabase = Room
        .databaseBuilder(context, LibraryDatabase::class.java, "library.db")
        // Android's own SQLite: nothing native to ship.
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(io)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    fun listPages(lists: ListRepository): ListPages = lists.Pages()

    @Provides
    fun libraryDao(database: LibraryDatabase): LibraryDao = database.library()

    @Provides
    fun homeDao(database: LibraryDatabase): HomeDao = database.home()

    /** The time where the user is. */
    @Provides
    fun clock(): Clock = LocalClock

    @Provides
    @Singleton
    fun display(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope): DisplaySettings =
        StoredDisplaySettings(
            PreferenceDataStoreFactory.create(scope = scope) { context.preferencesDataStoreFile("display") }
        )
}
