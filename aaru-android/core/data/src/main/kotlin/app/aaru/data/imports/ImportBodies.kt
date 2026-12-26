package app.aaru.data.imports

import app.aaru.api.generated.DefaultApi.SourceCreateCSVImport
import app.aaru.rules.ImportAsk
import app.aaru.rules.ImportSource
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType

/** What the server calls it. */
internal val ImportSource.asked: String
    get() = when (this) {
        ImportSource.Imdb -> SourceCreateCSVImport.imdb
        ImportSource.Letterboxd -> SourceCreateCSVImport.letterboxd
        ImportSource.Netflix -> SourceCreateCSVImport.netflix
        ImportSource.TvTime -> SourceCreateCSVImport.tvtime
        ImportSource.Goodreads -> SourceCreateCSVImport.goodreads
        ImportSource.Kindle -> SourceCreateCSVImport.kindle
        ImportSource.MyAnimeList -> SourceCreateCSVImport.mal
        ImportSource.AnyCsv -> SourceCreateCSVImport.auto
        ImportSource.Spotify -> SourceCreateCSVImport.spotify
        ImportSource.YouTube -> SourceCreateCSVImport.youtube
        else -> error("$this is not a file")
    }.value

/** Tells the server which door the file is for. It reads what is inside itself, and unpacks a gzip. */
internal val ImportSource.mediaType: MediaType
    get() = when {
        asks == ImportAsk.History -> "application/octet-stream"
        this == ImportSource.MyAnimeList -> "application/xml"
        else -> "text/csv"
    }.toMediaType()
