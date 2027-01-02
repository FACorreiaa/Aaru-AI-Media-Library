package app.aaru.feature.firstrun

import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AddLibraryItem
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.DiscoverRowKind
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportStats
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.OnboardingPicked
import app.aaru.api.generated.models.OnboardingPickedItem
import app.aaru.api.generated.models.OnboardingRelatedItem
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.FirstPicks
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.firstrun.FirstRunStands
import app.aaru.data.firstrun.Standing
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.Imports
import app.aaru.data.imports.ImportsIndex
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Saved
import app.aaru.data.library.Shelf
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal fun hit(title: String, type: MediaType = MediaType.movie, year: Int? = 2021, by: String? = null) =
    CatalogHit(type, title, false, ExternalIds(tmdb = title), year = year, byline = by)

internal val dune = hit("Dune")
internal val arrival = hit("Arrival", year = 2016)
internal val severance = hit("Severance", MediaType.show, 2022)
internal val partTwo = hit("Dune: Part Two", year = 2024)
internal val messiah = hit("Dune Messiah", MediaType.book, 1969, "Frank Herbert")

/** What the server calls the title. */
internal val CatalogHit.serverId: UUID get() = UUID.nameUUIDFromBytes(title.toByteArray())

internal fun row(title: String, vararg hits: CatalogHit, note: String? = null) =
    DiscoverRow(title, DiscoverRowKind.film, title, hits.toList(), note)

internal fun related(hit: CatalogHit, from: CatalogHit) =
    OnboardingRelatedItem(hit, Relation.sequel, from.serverId, from.title)

private val added = OffsetDateTime.parse("2026-01-01T00:00:00Z")

internal fun entry(hit: CatalogHit, status: LibraryStatus = LibraryStatus.finished, rating: String? = null) =
    LibraryEntry(
        id = UUID.nameUUIDFromBytes("item ${hit.title}".toByteArray()),
        title = TitleSummary(hit.serverId, hit.type, hit.title, hit.isAnime, hit.ids, year = hit.year),
        status = status,
        isOwned = false,
        addedAt = added,
        updatedAt = added,
        inBacklog = false,
        rating = rating?.let(::BigDecimal)
    )

internal fun job(state: ImportJob.State, source: ImportJob.Source = ImportJob.Source.trakt, days: Long = 0) = ImportJob(
    UUID.nameUUIDFromBytes("$state $source $days".toByteArray()),
    source,
    state,
    ImportStats(0, 0, 0, 0),
    added.plusDays(days),
    added,
    0,
    0
)

/** What [index] holds is all there is: nothing here starts an import. */
internal class FakeImports(vararg jobs: ImportJob) : Imports {
    override val index = MutableStateFlow(ImportsIndex(jobs.toList()))
    var refreshed = 0

    override suspend fun refresh() {
        refreshed++
    }

    override suspend fun watch() = error("not here")

    override suspend fun settled(id: UUID) = error("not here")

    override suspend fun start(start: ImportStart): CallResult<ImportJob> = error("not here")
}

internal class FakeFirstRun(sharing: AISharing.State? = AISharing.State.allowed) :
    FirstRun,
    AiSharing {
    override val standing = MutableStateFlow(Standing(FirstRunStands.Pending, sharing))
    val finished = mutableListOf<String>()
    val answers = mutableListOf<Boolean>()
    var answer: CallResult<Unit> = CallResult.Done(Unit)
    var gate = CompletableDeferred(Unit)

    override fun check() = Unit

    override fun putOff() = error("not from the first run")

    override fun finish(skipped: Boolean) {
        finished += if (skipped) "skipped" else "finished"
    }

    override suspend fun look(): CallResult<Unit> = error("not here")

    override suspend fun answer(allowed: Boolean): CallResult<Unit> {
        answers += allowed
        gate.await()
        return answer
    }

    override fun refused() = error("not here")
}

/** Saves everything it is given but what is [unknown]. */
internal class FakePicks : FirstPicks {
    val asked = mutableListOf<String>()
    var rows: CallResult<List<DiscoverRow>> = CallResult.Done(listOf(row("Popular", dune, arrival)))
    var unknown = emptySet<String>()
    var failure: CallResult.Failure? = null
    var gate = CompletableDeferred(Unit)
    var relatedGate = CompletableDeferred(Unit)
    var related: CallResult<List<OnboardingRelatedItem>> = CallResult.Done(emptyList())

    override suspend fun rows(kind: MediaKind): CallResult<List<DiscoverRow>> {
        asked += "rows $kind"
        return rows
    }

    override suspend fun add(picks: List<AddLibraryItem>): CallResult<OnboardingPicked> {
        asked += "add " + picks.joinToString { "${it.mediaRef.title} ${it.status}" }
        gate.await()
        failure?.let { return it }
        val found = picks.withIndex().filter { it.value.mediaRef.title !in unknown }
        return CallResult.Done(
            OnboardingPicked(
                found.map { (index, pick) ->
                    val title = UUID.nameUUIDFromBytes(pick.mediaRef.title.orEmpty().toByteArray())
                    OnboardingPickedItem(index, UUID(1, index.toLong()), title)
                },
                missed = picks.size - found.size
            )
        )
    }

    override suspend fun related(titles: List<UUID>): CallResult<List<OnboardingRelatedItem>> {
        asked += "related ${titles.size}"
        relatedGate.await()
        return related
    }

    override suspend fun star(kind: MediaKind, titles: List<MediaRef>): CallResult<Unit> {
        asked += "star $kind ${titles.size}"
        return failure ?: CallResult.Done(Unit)
    }
}

internal class FakeLibrary(entries: List<LibraryEntry> = emptyList()) : Library {
    override val shelf = MutableStateFlow(Shelf(entries))
    var onSync: () -> Unit = {}

    override suspend fun sync() = onSync()

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> = error("not here")

    override suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved> = error("not here")

    override suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched> = error("not here")

    override suspend fun remove(id: UUID): CallResult<Unit> = error("not here")

    override suspend fun undo(action: UUID): CallResult<Unit> = error("not here")

    override suspend fun watching(): CallResult<List<WatchingItem>> = error("not here")
}
