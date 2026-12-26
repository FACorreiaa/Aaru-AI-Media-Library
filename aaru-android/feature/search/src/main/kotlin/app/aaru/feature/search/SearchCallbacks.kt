package app.aaru.feature.search

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind

/**
 * What the user can do on Search. The empty defaults are for previews and pictures.
 *
 * @property onOpen a tap on a result: opens it, or for an import's row says that this is the one.
 */
internal class SearchCallbacks(
    val onClose: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onKind: (MediaKind?) -> Unit = {},
    val onAdd: (Hit, LibraryStatus) -> Unit = { _, _ -> },
    val lists: ListCallbacks = ListCallbacks(),
    val onOpen: (Hit) -> Unit = {}
)

/** [onAdd] puts a result on the list that is searched for, and [onChoose] asks which list. */
internal class ListCallbacks(val onAdd: (Hit) -> Unit = {}, val onChoose: (Hit) -> Unit = {})
