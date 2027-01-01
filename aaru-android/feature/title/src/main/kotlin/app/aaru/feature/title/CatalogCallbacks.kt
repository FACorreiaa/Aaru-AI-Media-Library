package app.aaru.feature.title

import app.aaru.api.generated.models.LibraryStatus

/** What the user can do on the page. The empty defaults are for previews and pictures. */
internal class CatalogCallbacks(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAdd: (LibraryStatus) -> Unit = {},
    val onList: () -> Unit = {},
    val related: RelatedCallbacks = RelatedCallbacks()
)
