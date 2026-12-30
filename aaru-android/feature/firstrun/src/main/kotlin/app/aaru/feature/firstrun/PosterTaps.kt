package app.aaru.feature.firstrun

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.addableStatuses

/** What a poster does. [offers] is what holding it lists, and a null status takes it off. */
internal class PosterTaps(
    val onTap: () -> Unit,
    val onStatus: (LibraryStatus?) -> Unit,
    val offers: List<LibraryStatus> = addableStatuses
)
