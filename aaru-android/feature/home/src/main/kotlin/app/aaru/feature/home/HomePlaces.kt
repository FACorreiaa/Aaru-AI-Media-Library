package app.aaru.feature.home

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.NowGroup
import java.util.UUID

/** Where Home leads. [onLibrary] opens the library, on one status or as it was. */
public class HomePlaces(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onGroup: (NowGroup) -> Unit = {},
    public val onLibrary: (LibraryStatus?) -> Unit = {},
    public val onCalendar: () -> Unit = {},
    public val onSearch: () -> Unit = {}
)
