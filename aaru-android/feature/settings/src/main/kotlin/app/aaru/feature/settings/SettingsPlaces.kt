package app.aaru.feature.settings

/** Where Settings leads. The empty defaults are for previews and pictures. */
public class SettingsPlaces(
    public val onBack: () -> Unit = {},
    public val onImport: () -> Unit = {},
    public val onData: () -> Unit = {},
    public val onAccount: () -> Unit = {}
)
