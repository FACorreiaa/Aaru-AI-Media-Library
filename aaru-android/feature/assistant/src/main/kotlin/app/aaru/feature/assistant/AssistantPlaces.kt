package app.aaru.feature.assistant

import app.aaru.api.generated.models.CatalogHit
import java.util.UUID

/** Where the card leads: a title in the library or the catalog, the lists, an import to review, and History. */
public class AssistantPlaces(
    public val onOpen: (UUID) -> Unit = {},
    public val onHit: (CatalogHit) -> Unit = {},
    public val onList: (CatalogHit) -> Unit = {},
    public val onImport: (UUID) -> Unit = {},
    public val onHistory: () -> Unit = {}
)
