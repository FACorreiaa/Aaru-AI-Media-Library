package app.aaru.data.library

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.AddLibraryItem
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeWatched
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryRunPatch
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.catalog.ref
import app.aaru.rules.NowItem
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import retrofit2.Response

/** The library's writes against `/v1/library`; [SyncedShelf] holds what they answer. */
@Singleton
internal class LibraryRepository @Inject constructor(
    private val api: DefaultApi,
    private val synced: SyncedShelf,
    private val writes: ShelfWrites
) : Library {
    override val shelf: StateFlow<Shelf> get() = synced.shelf

    override suspend fun sync() = synced.sync()

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> =
        writes.write({ api.addLibraryItem(AddLibraryItem(hit.ref, status)) }) { answer -> answer.body()?.let(::put) }

    override suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved> = writes.write({
        val run = item.run
        if (run == null) api.send(item.entry.id, step) else api.send(item.entry.id, run, step)
    }) { answer -> answer.body()?.let { Saved(put(it), answer.action) } }

    override suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched> =
        if (entry.title.type == MediaType.show) {
            writes.write({ api.markShowWatched(entry.id) }) { answer ->
                answer.body()?.let { MarkedWatched(put(it.entry), it.episodes, it.action?.id) }
            }
        } else {
            writes.write({ api.send(entry.id, NowWrite.Finish) }) { answer ->
                answer.body()?.let { MarkedWatched(put(it), episodes = 0, answer.action) }
            }
        }

    override suspend fun remove(id: UUID): CallResult<Unit> = writes.write({ api.deleteLibraryItem(id) }) { remove(id) }

    /** The next sync names all it touched: what it put back, what it changed and what it took away. */
    override suspend fun undo(action: UUID): CallResult<Unit> = writes.outlivingTheScreen {
        when (val undone = call({ api.undoAction(action) }) { it.body() }) {
            is CallResult.Failure -> undone

            is CallResult.Done -> {
                synced.sync()
                CallResult.Done(Unit)
            }
        }
    }

    override suspend fun watching(): CallResult<List<WatchingItem>> {
        val shelf = synced.writer()
        val answer = call({ api.listWatching() }) { it.body()?.items }
        if (answer is CallResult.Done) shelf.refresh(answer.value.map { it.entry })
        return answer
    }
}

private suspend fun DefaultApi.send(id: UUID, step: NowWrite): Response<LibraryEntry> = when (step) {
    is NowWrite.Tick ->
        setEpisodeWatched(id, step.episode.season, step.episode.number, EpisodeWatched(watched = true))

    is NowWrite.Page -> updateLibraryItem(id, LibraryItemPatch(bookPage = step.number))

    is NowWrite.Chapter -> updateLibraryItem(id, LibraryItemPatch(mangaChapter = step.number))

    NowWrite.Finish -> updateLibraryItem(id, LibraryItemPatch(status = LibraryStatus.finished))
}

private suspend fun DefaultApi.send(id: UUID, run: UUID, step: NowWrite): Response<LibraryEntry> = when (step) {
    is NowWrite.Tick -> {
        val episode = step.episode
        setRunEpisodeWatched(id, run, episode.season, episode.number, EpisodeWatched(watched = true))
    }

    is NowWrite.Page -> updateLibraryRun(id, run, LibraryRunPatch(bookPage = step.number))

    is NowWrite.Chapter -> updateLibraryRun(id, run, LibraryRunPatch(mangaChapter = step.number))

    NowWrite.Finish -> updateLibraryRun(id, run, LibraryRunPatch(finished = true))
}
