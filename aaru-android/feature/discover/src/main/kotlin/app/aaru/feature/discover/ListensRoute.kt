package app.aaru.feature.discover

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.rules.LibraryIndex
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Music's listens. They are read each time the user turns to them, and stay as they were behind a title's page
 * or a turned phone.
 */
@Composable
internal fun ListensRoute(library: LibraryIndex, onOpen: (UUID) -> Unit) {
    val model = hiltViewModel<ListensViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(model) {
        model.open(anew = !opened)
        opened = true
    }
    ListensPane(
        state,
        library,
        ZonedDateTime.now(),
        remember(model, onOpen) {
            ListensCallbacks(
                onOpen = onOpen,
                onRefresh = model::refresh,
                onRecent = model::read,
                onMore = model::more,
                onTop = model::rank,
                choose = ChooseCallbacks({ model.choose(rank = it) }, { model.choose(span = it) })
            )
        }
    )
}
