package app.aaru.feature.title

import app.aaru.api.generated.models.RelationNode
import app.aaru.api.generated.models.RelationOrder

/** What the user can do on the page. The empty defaults are for previews and pictures. */
internal class GraphCallbacks(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpen: (RelationNode) -> Unit = {},
    val onOrder: (RelationOrder) -> Unit = {},
    val onCentre: (RelationNode) -> Unit = {},
    val onPlan: () -> Unit = {}
)
