package app.aaru.feature.search

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
import app.aaru.rules.MediaKind
import java.util.UUID

internal fun catalogHit(title: String, type: MediaType, tmdb: String, year: Int, by: String? = null) =
    CatalogHit(type, title, false, ExternalIds(tmdb = tmdb), year = year, byline = by)

internal val dune = catalogHit("Dune", MediaType.movie, "438631", 2021)
internal val prophecy = catalogHit("Dune: Prophecy", MediaType.show, "90228", 2024)
internal val messiah = catalogHit("Dune Messiah", MediaType.book, "1", 1969, "Frank Herbert")

internal val hits = listOf(
    Hit(dune, MediaKind.Film, item = UUID(0, 2), adding = false),
    Hit(prophecy, MediaKind.Show, item = null, adding = false),
    Hit(messiah, MediaKind.Book, item = null, adding = false)
)
