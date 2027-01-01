package app.aaru.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.design.R as Design
import app.aaru.design.Toast
import app.aaru.design.show
import app.aaru.feature.settings.HistoryRoute
import app.aaru.feature.title.CatalogRoute
import app.aaru.feature.title.GraphOf
import app.aaru.feature.title.GraphRoute
import app.aaru.feature.title.StoryPlaces
import app.aaru.feature.title.TitlePlaces
import app.aaru.feature.title.TitleRoute
import app.aaru.feature.title.WorldRoute
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * The pages that open over a tab as well as over Search. They lead to imports too, so whoever shows these shows
 * those. [onRemoved] is told the name of a title that is gone.
 */
internal fun EntryProviderScope<NavKey>.pages(
    stack: NavBackStack<NavKey>,
    onRemoved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val close = { stack.close() }
    val places = TitlePlaces(
        onBack = close,
        onRemoved = { title ->
            stack.close()
            onRemoved(title)
        },
        onOpen = { stack.open(TitlePage(it.toString())) },
        onHit = { stack.open(CatalogTitle(it)) },
        story = StoryPlaces(
            onGraph = { stack.open(TitleGraph(it.toString())) },
            onWorld = { stack.open(WorldPage(it.toString())) }
        ),
        onImport = { stack.openImport(it) }
    )
    entry<TitlePage> { (id) -> TitleRoute(UUID.fromString(id), places, modifier) }
    entry<CatalogTitle> { page -> CatalogRoute(remember(page) { page.read() }, places, modifier) }
    entry<TitleGraph> { (id) -> GraphRoute(GraphOf.Title(UUID.fromString(id)), places, modifier) }
    entry<ListGraph> { (id) -> GraphRoute(GraphOf.List(UUID.fromString(id)), places, modifier) }
    entry<WorldPage> { (id) -> WorldRoute(UUID.fromString(id), places, modifier) }
    entry<History> { HistoryRoute(close, modifier) }
}

/** The page that removed a title has closed, so what is under it says so, and leads to where that is undone (UX-061). */
@Composable
internal fun rememberSaysRemoved(toasts: SnackbarHostState, onHistory: () -> Unit): (String) -> Unit {
    val words = LocalResources.current
    val scope = rememberCoroutineScope()
    val history by rememberUpdatedState(onHistory)
    return remember(toasts, words, scope) {
        { title ->
            scope.launch {
                val message = words.getString(Design.string.removed, title)
                if (toasts.show(Toast(message, actionLabel = words.getString(Design.string.history)))) history()
            }
        }
    }
}
