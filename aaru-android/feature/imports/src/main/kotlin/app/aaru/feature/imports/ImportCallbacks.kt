package app.aaru.feature.imports

import app.aaru.api.generated.models.ImportRow
import java.util.UUID

/** What the user can do on the page. The empty defaults are for previews and pictures. */
internal class ImportCallbacks(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val plan: PlanCallbacks = PlanCallbacks(),
    val rows: RowCallbacks = RowCallbacks(),
    val leads: ImportLeads = ImportLeads()
)

/** What becomes of the plan. [onUndoListens] takes back listens that are in already. */
internal class PlanCallbacks(
    val onApprove: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onUndoListens: () -> Unit = {}
)

/** What can be done about a row. [onLeaveOut] says whether it is left out now. */
internal class RowCallbacks(
    val onLeaveOut: (ImportRow, Boolean) -> Unit = { _, _ -> },
    val onFind: (ImportRow) -> Unit = {},
    val onMatchAll: () -> Unit = {}
)

/** Where a finished import leads. */
internal class ImportLeads(val onHistory: (() -> Unit)? = {}, val onList: (UUID) -> Unit = {})
