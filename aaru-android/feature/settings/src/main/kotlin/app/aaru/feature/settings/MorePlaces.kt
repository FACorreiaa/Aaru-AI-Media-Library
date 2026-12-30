package app.aaru.feature.settings

import app.aaru.rules.MediaKind

/** Where More leads. [onKind]: the page of books, manga or music. The empty defaults are for previews and pictures. */
public class MorePlaces(
    public val onKind: (MediaKind) -> Unit = {},
    public val onImport: () -> Unit = {},
    public val onHistory: () -> Unit = {},
    public val onData: () -> Unit = {},
    public val onAccount: () -> Unit = {}
)
