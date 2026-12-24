package app.aaru.feature.settings

import app.aaru.api.generated.models.Action

/** What the user can do on History. The empty defaults are for previews and pictures. */
internal class HistoryCallbacks(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onUndo: (Action) -> Unit = {}
)
