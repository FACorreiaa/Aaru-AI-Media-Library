package app.aaru.feature.assistant

import app.aaru.api.generated.models.CatalogHit
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Where the card leads: a title in the library or the catalog, an import to review, and History.
 *
 * @property interrupted each time something from outside opens. The card closes for it, microphone and all.
 */
public class AssistantPlaces(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onImport: (UUID) -> Unit = {},
    public val onHistory: () -> Unit = {},
    public val interrupted: Flow<Unit> = emptyFlow()
)
