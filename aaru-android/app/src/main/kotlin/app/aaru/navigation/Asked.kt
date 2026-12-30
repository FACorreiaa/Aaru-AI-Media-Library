package app.aaru.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.feature.library.LibraryView
import app.aaru.rules.MediaKind

/** What another tab wants the library opened on, until it has been. It outlives the app being closed in between. */
@Composable
internal fun rememberAsked(): MutableState<LibraryView?> =
    rememberSaveable(stateSaver = viewSaver) { mutableStateOf(null) }

private val viewSaver = listSaver<LibraryView?, Enum<*>?>(
    save = { view -> view?.let { listOf(it.status, it.kind) }.orEmpty() },
    restore = { (status, kind) -> LibraryView(status as LibraryStatus, kind as MediaKind?) }
)
