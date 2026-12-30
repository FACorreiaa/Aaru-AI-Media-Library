package app.aaru.feature.home

import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ListSummary
import app.aaru.data.imports.Imports
import app.aaru.data.lists.Lists
import app.aaru.rules.isWaitingCapture
import app.aaru.rules.newestImport
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** What Home shows beside its rows, from elsewhere in the app. */
internal data class Sides(
    val lists: List<ListSummary> = emptyList(),
    val lastImport: ImportJob? = null,
    val waiting: List<ImportJob> = emptyList()
)

internal class HomeSides @Inject constructor(private val lists: Lists, private val imports: Imports) {
    val all: Flow<Sides> = combine(lists.index, imports.index) { lists, imports ->
        val jobs = imports.jobs.orEmpty()
        val waiting = jobs.filter { it.isWaitingCapture }.sortedByDescending { it.createdAt }
        Sides(lists.lists.orEmpty(), jobs.newestImport(), waiting)
    }.distinctUntilChanged()

    suspend fun refresh(): Unit = coroutineScope {
        launch { lists.refresh() }
        launch { imports.refresh() }
    }

    /** Reads both, and an import again for as long as it is worked on. */
    suspend fun follow(): Unit = coroutineScope {
        launch { lists.refresh() }
        launch { imports.watch() }
    }
}
