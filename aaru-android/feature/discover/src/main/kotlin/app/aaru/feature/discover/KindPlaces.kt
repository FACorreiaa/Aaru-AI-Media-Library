package app.aaru.feature.discover

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.shelf.CatalogTaps
import java.util.UUID

/**
 * Where a kind's page leads. [onLibrary] opens the library on this kind and one status, and [onImport] one
 * import, or with null all of them.
 */
public class KindPlaces(
    public val onBack: () -> Unit = {},
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onSearch: () -> Unit = {},
    public val onLibrary: (LibraryStatus) -> Unit = {},
    public val onImport: (UUID?) -> Unit = {}
)

/** [onAdd] opens the import box in a sheet. */
internal class KindCallbacks(
    val to: KindPlaces = KindPlaces(),
    val onRefresh: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val cards: CatalogTaps = CatalogTaps()
)
