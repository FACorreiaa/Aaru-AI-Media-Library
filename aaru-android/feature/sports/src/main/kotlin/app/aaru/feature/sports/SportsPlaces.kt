package app.aaru.feature.sports

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.data.CallResult
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.ToastTone
import app.aaru.design.show
import app.aaru.rules.SportRef
import kotlinx.coroutines.launch

/**
 * Where a page of Sports leads. [onEvent] opens a match or card by its id, [onEntity] a league, team or player by
 * its name. The empty defaults are for previews and pictures.
 */
public class SportsPlaces(
    public val onBack: () -> Unit = {},
    public val onEvent: (String) -> Unit = {},
    public val onEntity: (SportRef, String) -> Unit = { _, _ -> },
    public val onFind: () -> Unit = {}
)

/** Following and starring, from any page of Sports. */
internal class SportTaps(
    val onFollow: (SportRef, Boolean) -> Unit = { _, _ -> },
    val onStar: (String, Boolean) -> Unit = { _, _ -> }
)

/** [marking]'s taps, and a toast for each that was not saved. */
@Composable
internal fun rememberTaps(marking: Marking, toasts: SnackbarHostState): SportTaps {
    val words = LocalResources.current
    LaunchedEffect(marking, toasts, words) {
        marking.problems.collect { why ->
            val says = when (why) {
                CallResult.Offline -> null
                is CallResult.Refused -> why.message
            }
            toasts.show(Toast(says ?: words.getString(Design.string.said_not_saved), ToastTone.Problem))
        }
    }
    val scope = rememberCoroutineScope()
    return remember(marking, scope) {
        SportTaps(
            onFollow = { whom, follow -> scope.launch { marking.follow(whom, follow) } },
            onStar = { event, star -> scope.launch { marking.star(event, star) } }
        )
    }
}

/** Runs [follow] while the page is on screen. */
@Composable
internal fun Following(key: Any, follow: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(key, lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { follow() } }
}
