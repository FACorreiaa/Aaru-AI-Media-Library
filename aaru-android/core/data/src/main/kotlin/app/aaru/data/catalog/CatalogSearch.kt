package app.aaru.data.catalog

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.DefaultApi.TypeSearchCatalog
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.SearchResults
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.rules.MediaKind
import javax.inject.Inject

/** Titles by name, from the catalogs behind the server. */
public interface CatalogSearch {
    /** With no [kind], films, shows and anime at once: the other catalogs are asked one at a time. */
    public suspend fun search(text: String, kind: MediaKind?): CallResult<SearchResults>
}

internal class CatalogRepository @Inject constructor(private val api: DefaultApi) : CatalogSearch {
    override suspend fun search(text: String, kind: MediaKind?): CallResult<SearchResults> =
        call({ api.searchCatalog(text, kind.searchType) }) { it.body() }
}

/** What names the title to the server. */
internal val CatalogHit.ref: MediaRef get() = MediaRef(type = type, ids = ids, title = title, year = year)

private val MediaKind?.searchType: TypeSearchCatalog
    get() = when (this) {
        null -> TypeSearchCatalog.all
        MediaKind.Film -> TypeSearchCatalog.movie
        MediaKind.Show -> TypeSearchCatalog.show
        MediaKind.Anime -> TypeSearchCatalog.anime
        MediaKind.Manga -> TypeSearchCatalog.manga
        MediaKind.Book -> TypeSearchCatalog.book
        MediaKind.Music -> TypeSearchCatalog.album
    }
