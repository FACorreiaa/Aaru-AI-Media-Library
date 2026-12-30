package app.aaru.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.aaru.feature.firstrun.FirstRunRoute

/** The first run, on a stack of its own: what it held goes with it, and the next account starts with nothing. */
@Composable
fun FirstRunNavigation(modifier: Modifier = Modifier) {
    val stack = rememberNavBackStack(FirstRunPage)
    NavDisplay(
        entries = rememberEntries(stack) { entryProvider { entry<FirstRunPage> { FirstRunRoute() } } },
        modifier = modifier,
        onBack = { stack.close() }
    )
}
