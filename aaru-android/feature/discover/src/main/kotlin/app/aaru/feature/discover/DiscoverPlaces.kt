package app.aaru.feature.discover

import app.aaru.api.generated.models.CatalogHit
import app.aaru.rules.MediaKind
import java.util.UUID

/** Where Explore leads: the library's own page of a title, the catalog's, the search, or a kind's own page. */
public class DiscoverPlaces(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onSearch: () -> Unit = {},
    public val onKind: (MediaKind) -> Unit = {},
    public val onSports: () -> Unit = {}
)
