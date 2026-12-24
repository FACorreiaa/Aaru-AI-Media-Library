package app.aaru.data.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.data.catalog.CatalogRepository
import app.aaru.data.catalog.CatalogSearch
import app.aaru.data.history.Journal
import app.aaru.data.history.JournalRepository
import app.aaru.data.library.Library
import app.aaru.data.library.LibraryDao
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.LibraryRepository
import app.aaru.data.library.SyncedShelf
import app.aaru.data.session.SessionScoped
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.StoredDisplaySettings
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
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
    @IntoSet
    abstract fun shelf(shelf: SyncedShelf): SessionScoped
}

@Module
@InstallIn(SingletonComponent::class)
internal object LibraryModule {
    @Provides
    @Singleton
    fun dao(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): LibraryDao = Room
        .databaseBuilder(context, LibraryDatabase::class.java, "library.db")
        // Android's own SQLite: nothing native to ship.
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(io)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
        .library()

    @Provides
    @Singleton
    fun display(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope): DisplaySettings =
        StoredDisplaySettings(
            PreferenceDataStoreFactory.create(scope = scope) { context.preferencesDataStoreFile("display") }
        )
}
