package app.aaru.feature.title

import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.api.generated.models.WorldTitle

/** What the user can do on the page. The empty defaults are for previews and pictures. */
internal class WorldCallbacks(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpen: (WorldTitle, WorldLaneKind) -> Unit = { _, _ -> },
    val onShare: (World) -> Unit = {},
    val onPlan: () -> Unit = {}
)
