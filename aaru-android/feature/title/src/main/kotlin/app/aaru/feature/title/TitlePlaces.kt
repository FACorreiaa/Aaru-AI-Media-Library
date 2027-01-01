package app.aaru.feature.title

import app.aaru.api.generated.models.CatalogHit
import java.util.UUID

/**
 * Where a title's page and its graph lead.
 *
 * @property onRemoved is told the title's name once it has left the library.
 * @property onOpen a library item's page, and [onHit] that of a title not in the library.
 * @property story where the story around a title is drawn.
 * @property onImport the import a chain waits in to be reviewed.
 */
public class TitlePlaces(
    public val onBack: () -> Unit,
    public val onRemoved: (String) -> Unit,
    public val onOpen: (UUID) -> Unit,
    public val onHit: (CatalogHit) -> Unit,
    public val story: StoryPlaces,
    public val onImport: (UUID) -> Unit
)

/** A title's relation graph, and the World it is part of. Both by the title's own id, not its library item's. */
public class StoryPlaces(public val onGraph: (UUID) -> Unit, public val onWorld: (UUID) -> Unit)
