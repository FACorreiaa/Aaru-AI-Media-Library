package app.aaru.feature.lists

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListSummary
import java.util.UUID

/** What the user can do on the screen. The empty defaults are for previews and pictures. */
internal class ListsCallbacks(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onOpen: (ListSummary) -> Unit = {},
    val onName: (Naming?) -> Unit = {},
    val onSave: (String) -> Unit = {},
    val onDelete: (ListSummary) -> Unit = {}
)

/** What the user can do on the list. The empty defaults, here and below, are for previews and pictures. */
internal class ListCallbacks(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onAddTitles: () -> Unit = {},
    val onGraph: () -> Unit = {},
    val members: MemberCallbacks = MemberCallbacks()
)

/** [onMove] puts a title right before another, or last with null. */
internal class MemberCallbacks(
    val onOpen: (Member) -> Unit = {},
    val onAdd: (Member, LibraryStatus) -> Unit = { _, _ -> },
    val onRemove: (Member) -> Unit = {},
    val onMove: (Member, UUID?) -> Unit = { _, _ -> }
)

/** A tap on a row opens the title; a long press shows what can be done with it on this list. */
internal class RowTaps(val members: MemberCallbacks, val onMore: (Member) -> Unit)
