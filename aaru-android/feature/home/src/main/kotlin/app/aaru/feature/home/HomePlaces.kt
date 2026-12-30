package app.aaru.feature.home

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import java.util.UUID

/**
 * Where Home leads. [onList] opens one list and [onImport] one import, or with null all of them. [onGroup]
 * opens a group's page, narrowed to one kind or not, at its backlog or at its start.
 */
public class HomePlaces(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onGroup: (NowGroup, MediaKind?, Boolean) -> Unit = { _, _, _ -> },
    public val onList: (UUID?) -> Unit = {},
    public val onImport: (UUID?) -> Unit = {},
    public val beyond: BeyondHome = BeyondHome()
)

/** Out of the Home tab. [onLibrary] opens the library, on one status or as it was. */
public class BeyondHome(
    public val onLibrary: (LibraryStatus?) -> Unit = {},
    public val onCalendar: () -> Unit = {},
    public val onSearch: () -> Unit = {},
    public val onHistory: () -> Unit = {}
)
