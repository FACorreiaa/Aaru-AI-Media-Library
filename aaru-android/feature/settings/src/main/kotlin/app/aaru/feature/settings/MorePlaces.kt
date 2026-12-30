package app.aaru.feature.settings

/** Where More leads. The empty defaults are for previews and pictures. */
public class MorePlaces(
    public val onImport: () -> Unit = {},
    public val onHistory: () -> Unit = {},
    public val onData: () -> Unit = {},
    public val onAccount: () -> Unit = {}
)
