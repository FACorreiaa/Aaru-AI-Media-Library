package app.aaru.data.di

import app.aaru.data.books.BooksYear
import app.aaru.data.books.BooksYearRepository
import app.aaru.data.imports.CapturePictures
import app.aaru.data.imports.Captures
import app.aaru.data.imports.ContentFiles
import app.aaru.data.imports.DecodedPictures
import app.aaru.data.imports.ImportFiles
import app.aaru.data.imports.ImportPlans
import app.aaru.data.imports.ImportRepository
import app.aaru.data.imports.Imports
import app.aaru.data.imports.StremioLinks
import app.aaru.data.imports.TraktAccount
import app.aaru.data.imports.TraktRepository
import app.aaru.data.session.SessionScoped
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ImportBindings {
    @Binds
    abstract fun imports(imports: ImportRepository): Imports

    @Binds
    abstract fun files(files: ContentFiles): ImportFiles

    @Binds
    abstract fun pictures(pictures: DecodedPictures): CapturePictures

    @Binds
    abstract fun booksYear(year: BooksYearRepository): BooksYear

    @Binds
    abstract fun trakt(trakt: TraktRepository): TraktAccount

    @Binds
    @IntoSet
    abstract fun importsHeld(imports: ImportRepository): SessionScoped

    @Binds
    @IntoSet
    abstract fun traktHeld(trakt: TraktRepository): SessionScoped
}

@Module
@InstallIn(SingletonComponent::class)
internal object ImportModule {
    @Provides
    fun plans(imports: ImportRepository): ImportPlans = imports.Plans()

    @Provides
    fun captures(imports: ImportRepository): Captures = imports.Sending()

    @Provides
    fun stremio(imports: ImportRepository): StremioLinks = imports.Stremio()
}
