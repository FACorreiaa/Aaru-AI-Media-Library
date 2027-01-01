package app.aaru.navigation

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.aaru.feature.firstrun.FirstRunRoute
import app.aaru.feature.firstrun.HistoryPlace

/** The first run, on a stack of its own: what it held goes with it, and the next account starts with nothing. */
@Composable
fun FirstRunNavigation(modifier: Modifier = Modifier) {
    val stack = rememberNavBackStack(FirstRunPage)
    NavDisplay(
        entries = rememberEntries(stack) {
            entryProvider { entry<FirstRunPage> { FirstRunRoute { place -> HistoryNavigation(place) } } }
        },
        modifier = modifier,
        onBack = { stack.close() }
    )
}

/** The import and what it leads to, inside the first run. Back from its first page is the flow's own. */
@Composable
private fun HistoryNavigation(place: HistoryPlace, modifier: Modifier = Modifier) {
    val opening = place.opening
    val stack = if (opening == null) {
        rememberNavBackStack(ImportsPage)
    } else {
        rememberNavBackStack(ImportsPage, ImportPage(opening.toString()))
    }
    NavDisplay(
        entries = rememberEntries(stack) {
            entryProvider {
                imports(stack, { stack.open(it) }, place)
                search(stack)
                lists(stack, { stack.open(it) })
                pages(stack, onRemoved = {}, Modifier.safeDrawingPadding())
            }
        },
        modifier = modifier,
        onBack = { stack.close() }
    )
}
