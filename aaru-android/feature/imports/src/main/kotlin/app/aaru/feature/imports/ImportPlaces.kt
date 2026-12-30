package app.aaru.feature.imports

import androidx.compose.runtime.Composable
import app.aaru.api.generated.models.ImportRow
import app.aaru.rules.MediaKind
import java.util.UUID

/** Where the Import page leads. [end] is what whoever shows it adds to its bar. */
public class ImportsPlaces(
    public val onBack: () -> Unit,
    public val onImport: (UUID) -> Unit,
    public val onCat: () -> Unit,
    public val onStremio: () -> Unit,
    public val end: @Composable () -> Unit = {}
)

/** Where one import leads. [onFind] is the search for the title a row means, in its kind. Without [onHistory] there is no way there. */
public class ImportPlaces(
    public val onBack: () -> Unit,
    public val onFind: (ImportRow, MediaKind?) -> Unit,
    public val onHistory: (() -> Unit)?,
    public val onList: (UUID) -> Unit,
    public val end: @Composable () -> Unit = {}
)
