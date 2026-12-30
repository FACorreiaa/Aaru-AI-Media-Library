package app.aaru.feature.firstrun

import androidx.compose.runtime.Composable
import java.util.UUID

/** What the import pages are given inside the first run: the import to open at, the way out, and Skip for their bar. */
public class HistoryPlace(
    public val opening: UUID?,
    public val onBack: () -> Unit,
    public val skip: @Composable () -> Unit
)
