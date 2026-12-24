package app.aaru.feature.library

import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.library.NowWrite
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem

/** What the user can do on Library. The empty defaults, here and below, are for previews and pictures. */
internal class LibraryCallbacks(
    val onSearch: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRows: (Boolean) -> Unit = {},
    val onGroup: (NowGroup, MediaKind?, backlog: Boolean) -> Unit = { _, _, _ -> },
    val filter: FilterCallbacks = FilterCallbacks(),
    val titles: TitleCallbacks = TitleCallbacks()
)

internal class FilterCallbacks(val onKind: (MediaKind?) -> Unit = {}, val onStatus: (LibraryStatus?) -> Unit = {})

internal class TitleCallbacks(
    val onOpen: (LibraryEntry) -> Unit = {},
    val onStep: (NowItem, NowWrite) -> Unit = { _, _ -> },
    val onMarkWatched: (LibraryEntry) -> Unit = {},
    val onRemove: (LibraryEntry) -> Unit = {}
)
