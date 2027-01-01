package app.aaru.feature.settings

import app.aaru.rules.MediaKind

/** Where More leads. [onKind]: the page of books, manga or music. [onSports] is offered where the server has Sports. The empty defaults are for previews and pictures. */
public class MorePlaces(
    public val onKind: (MediaKind) -> Unit = {},
    public val onSports: () -> Unit = {},
    public val onImport: () -> Unit = {},
    public val onHistory: () -> Unit = {},
    public val onData: () -> Unit = {},
    public val onAccount: () -> Unit = {}
)
