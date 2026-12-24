package app.aaru.feature.search

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind

/** What the user can do on Search. The empty defaults are for previews and pictures. */
internal class SearchCallbacks(
    val onClose: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onKind: (MediaKind?) -> Unit = {},
    val onAdd: (Hit, LibraryStatus) -> Unit = { _, _ -> },
    val onOpen: (Hit) -> Unit = {}
)
