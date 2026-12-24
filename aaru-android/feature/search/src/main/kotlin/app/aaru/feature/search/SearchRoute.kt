package app.aaru.feature.search

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.CatalogHit
import app.aaru.data.CallResult
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.label
import app.aaru.design.show
import java.util.UUID
import kotlinx.coroutines.flow.collectLatest

/** [onOpen] is told the result, and its library item when it has one. */
@Composable
public fun SearchRoute(onClose: () -> Unit, onOpen: (CatalogHit, UUID?) -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<SearchViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val text = rememberTextFieldState()
    val toasts = remember { SnackbarHostState() }
    val focus = remember { FocusRequester() }
    val words = LocalResources.current
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(text, model) { snapshotFlow { text.text.toString() }.collect(model::type) }
    LaunchedEffect(Unit) {
        // It opens to type into, once: turning the phone does not bring the keyboard back.
        if (!opened) focus.requestFocus()
        opened = true
    }
    LaunchedEffect(model, words) {
        model.added.collectLatest { added ->
            val title = added.hit.title.title
            toasts.show(
                when (val failure = added.failure) {
                    null -> {
                        val status = words.getString(added.status.label(added.hit.kind))
                        Toast(words.getString(Design.string.said_added, title, status))
                    }

                    CallResult.Offline -> Toast(words.getString(Design.string.offline), ToastTone.Problem)

                    is CallResult.Refused ->
                        Toast(failure.message ?: words.getString(R.string.search_not_added, title), ToastTone.Problem)
                }
            )
        }
    }
    SearchScreen(
        state = state,
        text = text,
        focus = focus,
        toasts = toasts,
        on = remember(model, onClose, onOpen) {
            SearchCallbacks(onClose, model::retry, model::choose, model::add) { onOpen(it.title, it.item) }
        },
        modifier = modifier
    )
}
