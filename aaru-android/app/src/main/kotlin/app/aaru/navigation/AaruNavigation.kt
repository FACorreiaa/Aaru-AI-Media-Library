package app.aaru.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.aaru.design.ToastHost
import app.aaru.feature.assistant.AssistantHost
import app.aaru.feature.assistant.AssistantPlaces
import app.aaru.feature.search.SearchRoute
import app.aaru.feature.settings.AccountHost
import app.aaru.rules.AppLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Everything a signed-in device shows: the tabs, and over them what takes the whole window. */
@Composable
fun AaruNavigation(links: LinkInbox, modifier: Modifier = Modifier) {
    val stack = rememberNavBackStack(Tabs)
    val said = remember { SnackbarHostState() }
    val onRemoved = rememberSaysRemoved(said) { stack.open(History) }
    val place by links.place.collectAsStateWithLifecycle()
    LaunchedEffect(place) {
        place?.let {
            stack.open(it.page)
            links.placeDone()
        }
    }
    Box(modifier) {
        AssistantHost(remember(stack, links) { assistantPlaces(stack, links.arrived) }) {
            NavDisplay(
                entries = rememberEntries(stack) {
                    entryProvider {
                        entry<Tabs> {
                            AccountHost({ stack.open(SettingsHome) }) { AaruShell(onSearch = { stack.open(it) }) }
                        }
                        account(stack, Modifier.safeDrawingPadding())
                        overTabs(stack, onRemoved, Modifier.safeDrawingPadding())
                    }
                },
                onBack = { stack.close() }
            )
        }
        ToastHost(
            said,
            Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
        )
    }
}

/** Where a link from outside leads. */
internal val AppLink.page: NavKey
    get() = when (this) {
        is AppLink.Title -> TitlePage(item.toString())
        is AppLink.Sport -> SportEventPage(event)
    }

/** All that can cover the tabs: what Search leads to, and a match from a link with the pages that follow it. */
internal fun EntryProviderScope<NavKey>.overTabs(
    stack: NavBackStack<NavKey>,
    onRemoved: (String) -> Unit,
    inside: Modifier = Modifier
) {
    fromSearch(stack, onRemoved, inside)
    sports(stack, inside)
}

/** Over everything, as Search's pages are, so Back leads to where the card was opened. */
internal fun assistantPlaces(stack: NavBackStack<NavKey>, interrupted: Flow<Unit> = emptyFlow()) = AssistantPlaces(
    onOpen = { stack.open(TitlePage(it.toString())) },
    onHit = { stack.open(CatalogTitle(it)) },
    onImport = { stack.openImport(it) },
    onHistory = { stack.open(History) },
    interrupted = interrupted
)

/**
 * Search, and every page a title found in it leads to: its graph, the import a chain is reviewed in, and the list
 * that makes. A page opened here and not listed here would close the app.
 */
internal fun EntryProviderScope<NavKey>.fromSearch(
    stack: NavBackStack<NavKey>,
    onRemoved: (String) -> Unit,
    inside: Modifier = Modifier
) {
    search(stack)
    pages(stack, onRemoved, inside)
    imports(stack, { stack.open(it) }, modifier = inside)
    lists(stack, { stack.open(it) }, inside)
}

internal fun EntryProviderScope<NavKey>.search(stack: NavBackStack<NavKey>) = entry<Search> { search ->
    SearchRoute(
        onClose = { stack.close() },
        onOpen = { hit, item -> stack.open(if (item == null) CatalogTitle(hit) else TitlePage(item.toString())) },
        purpose = remember(search) { search.purpose }
    )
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
