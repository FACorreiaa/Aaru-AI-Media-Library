package app.aaru.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.aaru.design.ToastHost
import app.aaru.feature.search.SearchRoute
import java.util.UUID

/** Everything a signed-in device shows: the tabs, and over them what takes the whole window. */
@Composable
fun AaruNavigation(modifier: Modifier = Modifier) {
    val stack = rememberNavBackStack(Tabs)
    val said = remember { SnackbarHostState() }
    val onRemoved = rememberSaysRemoved(said) { stack.open(History) }
    Box(modifier) {
        NavDisplay(
            entries = rememberEntries(stack) {
                entryProvider {
                    entry<Tabs> { AaruShell(onSearch = { list -> stack.open(Search(list?.toString())) }) }
                    entry<Search> { (list) ->
                        SearchRoute(
                            onClose = { stack.close() },
                            onOpen = { hit, item ->
                                stack.open(if (item == null) CatalogTitle(hit) else TitlePage(item.toString()))
                            },
                            into = list?.let(UUID::fromString)
                        )
                    }
                    pages(stack, onRemoved, Modifier.safeDrawingPadding())
                }
            },
            onBack = { stack.close() }
        )
        ToastHost(
            said,
            Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
        )
    }
}

/** A stack's screens, each keeping its own state and view models for as long as it is on the stack. */
@Composable
internal fun rememberEntries(
    stack: NavBackStack<NavKey>,
    screens: () -> (NavKey) -> NavEntry<NavKey>
): List<NavEntry<NavKey>> = rememberDecoratedNavEntries(
    backStack = stack,
    entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator()
    ),
    entryProvider = screens()
)

/** A second tap on the way there opens nothing twice. */
internal fun NavBackStack<NavKey>.open(place: NavKey) {
    if (lastOrNull() != place) add(place)
}

/** The first screen stays. */
internal fun NavBackStack<NavKey>.close() {
    if (size > 1) removeAt(lastIndex)
}
