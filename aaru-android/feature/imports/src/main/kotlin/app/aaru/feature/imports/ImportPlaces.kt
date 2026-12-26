package app.aaru.feature.imports

import app.aaru.api.generated.models.ImportRow
import app.aaru.rules.MediaKind
import java.util.UUID

/** Where the Import page leads. */
public class ImportsPlaces(
    public val onBack: () -> Unit,
    public val onImport: (UUID) -> Unit,
    public val onCat: () -> Unit,
    public val onStremio: () -> Unit
)

/** Where one import leads. [onFind] is the search for the title a row means, in its kind. */
public class ImportPlaces(
    public val onBack: () -> Unit,
    public val onFind: (ImportRow, MediaKind?) -> Unit,
    public val onHistory: () -> Unit,
    public val onList: (UUID) -> Unit
)
