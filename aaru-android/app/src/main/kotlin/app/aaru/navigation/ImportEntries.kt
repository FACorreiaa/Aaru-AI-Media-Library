package app.aaru.navigation

import androidx.compose.runtime.remember
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import app.aaru.feature.imports.CatRoute
import app.aaru.feature.imports.ImportPlaces
import app.aaru.feature.imports.ImportRoute
import app.aaru.feature.imports.ImportsPlaces
import app.aaru.feature.imports.ImportsRoute
import app.aaru.feature.imports.StremioRoute
import java.util.UUID

/** Bringing a history in, over whichever tab it was opened from. */
internal fun EntryProviderScope<NavKey>.imports(stack: NavBackStack<NavKey>, onSearch: (Search) -> Unit) {
    entry<ImportsPage> {
        val places = remember(stack) {
            ImportsPlaces(
                onBack = { stack.close() },
                onImport = { stack.openImport(it) },
                onCat = { stack.open(CatPage) },
                onStremio = { stack.open(StremioPage) }
            )
        }
        ImportsRoute(places)
    }
    // Once its import began, a page that only starts one has nothing more to say.
    entry<CatPage> { page -> CatRoute({ stack.close() }, { stack.replace(page, ImportPage(it.toString())) }) }
    entry<StremioPage> { page -> StremioRoute({ stack.close() }, { stack.replace(page, ImportPage(it.toString())) }) }
    entry<ImportPage> { page ->
        val places = remember(stack, page, onSearch) {
            ImportPlaces(
                onBack = { stack.close() },
                onFind = { row, kind ->
                    onSearch(Search(row = Search.Row(page.id, row.index, row.title, row.year, kind)))
                },
                onHistory = { stack.open(History) },
                onList = { stack.open(ListPage(it.toString())) }
            )
        }
        ImportRoute(remember(page) { UUID.fromString(page.id) }, places)
    }
}

/** The import, or with null all of them. */
internal fun NavBackStack<NavKey>.openImport(id: UUID?) =
    open(if (id == null) ImportsPage else ImportPage(id.toString()))

/** [next] takes the place of [page], wherever that is by now. Gone already, it was left on purpose. */
internal fun NavBackStack<NavKey>.replace(page: NavKey, next: NavKey) {
    val at = lastIndexOf(page)
    if (at >= 0) set(at, next)
}
