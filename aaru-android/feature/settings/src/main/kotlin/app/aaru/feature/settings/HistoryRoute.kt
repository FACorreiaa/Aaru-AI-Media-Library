package app.aaru.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.CallResult
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import kotlinx.coroutines.flow.collectLatest

/** History, read again each time it comes into view. */
@Composable
public fun HistoryRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<HistoryViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val toasts = remember { SnackbarHostState() }
    val words = LocalResources.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    LaunchedEffect(model, toasts, words) {
        model.noted.collectLatest { came ->
            toasts.show(
                when (came) {
                    Noted.Undone -> Toast(words.getString(Design.string.said_undone), ToastTone.Quiet)

                    is Noted.Failed -> {
                        val why = (came.why as? CallResult.Refused)?.message
                        val otherwise = when {
                            came.why == CallResult.Offline -> Design.string.offline
                            came.undoing -> Design.string.said_not_saved
                            else -> Design.string.went_wrong
                        }
                        Toast(why ?: words.getString(otherwise), ToastTone.Problem)
                    }
                }
            )
        }
    }
    HistoryScreen(
        state = state,
        toasts = toasts,
        on = remember(model, onBack) { HistoryCallbacks(onBack, model::refresh, model::undo) },
        modifier = modifier
    )
}
