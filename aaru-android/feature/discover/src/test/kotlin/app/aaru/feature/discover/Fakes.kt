package app.aaru.feature.discover

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverOnAir
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.SeasonPage
import app.aaru.data.CallResult
import app.aaru.data.books.BooksYear
import app.aaru.data.discover.Discover
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.Imports
import app.aaru.data.imports.ImportsIndex
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.rules.NowItem
import app.aaru.rules.SeasonKind
import app.aaru.rules.SeasonOfYear
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/** Notes what it was asked. Every read waits for [gate], and fails with [failure] while there is one. */
internal class FakeDiscover : Discover {
    override val rows = MutableStateFlow<List<DiscoverRow>?>(null)
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var sent = app.aaru.feature.discover.rows
    var failure: CallResult.Failure? = null
    var pages: (Int) -> SeasonPage = { page(frieren, number = it) }

    private suspend fun <T> read(what: String, value: () -> T): CallResult<T> {
        asked += what
        gate.await()
        return failure ?: CallResult.Done(value())
    }

    override suspend fun refresh(): CallResult<Unit> = read("rows") { rows.value = sent }

    override suspend fun onAir(region: String?): CallResult<DiscoverOnAir> =
        read("on air in $region") { DiscoverOnAir(channels) }

    override suspend fun season(kind: SeasonKind, season: SeasonOfYear, page: Int): CallResult<SeasonPage> =
        read("$kind ${season.season} ${season.year} page $page") { pages(page) }
}

internal class FakeLibrary : Library {
    override val shelf = MutableStateFlow(Shelf(listOf(entry)))
    val asked = mutableListOf<String>()

    override suspend fun sync() {
        asked += "sync"
    }

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        asked += "add ${hit.title} $status"
        return CallResult.Done(entry)
    }

    override suspend fun undo(action: UUID) = error("not from Discover")

    override suspend fun write(item: NowItem, step: NowWrite) = error("not from Discover")

    override suspend fun markWatched(entry: LibraryEntry) = error("not from Discover")

    override suspend fun remove(id: UUID) = error("not from Discover")

    override suspend fun watching() = error("not from Discover")
}

internal class FakeYear : BooksYear {
    var answer: CallResult<Int> = CallResult.Done(7)
    var asked = 0

    override suspend fun read(): CallResult<Int> = answer.also { asked++ }
}

internal class FakeImports(vararg jobs: ImportJob) : Imports {
    override val index = MutableStateFlow(ImportsIndex(jobs.toList()))
    var reads = 0

    override suspend fun refresh() {
        reads++
    }

    override suspend fun watch() = refresh()

    override suspend fun settled(id: UUID) = error("not from a kind's page")

    override suspend fun start(start: ImportStart) = error("not from a kind's page")
}
