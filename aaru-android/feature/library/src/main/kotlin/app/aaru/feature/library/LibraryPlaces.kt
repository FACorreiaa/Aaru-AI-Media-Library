package app.aaru.feature.library

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import java.util.UUID

/** Where Library leads. The empty defaults are for previews and pictures. */
public class LibraryPlaces(
    public val onSearch: () -> Unit = {},
    public val onLists: () -> Unit = {},
    public val onWorlds: () -> Unit = {},
    public val onGroup: (NowGroup, MediaKind?, backlog: Boolean) -> Unit = { _, _, _ -> },
    public val onOpen: (UUID) -> Unit = {},
    public val onHistory: () -> Unit = {},
    public val onImport: () -> Unit = {}
)

/** The library narrowed to one [status], and to one [kind] or to none. */
public data class LibraryView(public val status: LibraryStatus, public val kind: MediaKind? = null)
