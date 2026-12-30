package app.aaru.feature.discover

import app.aaru.api.generated.models.CatalogHit
import java.util.UUID

/** Where Discover leads: the library's own page of a title, the catalog's, or the search. */
public class DiscoverPlaces(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onSearch: () -> Unit = {}
)
