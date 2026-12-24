package app.aaru.data.library

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.AddLibraryItem
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeWatched
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryRunPatch
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.rules.NowItem
import app.aaru.data.library.SyncedShelf.Writer
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import retrofit2.Response

/** The library's writes against `/v1/library`; [SyncedShelf] holds what they answer. */
@Singleton
internal class LibraryRepository @Inject constructor(
    private val api: DefaultApi,
    private val synced: SyncedShelf,
    @param:ApplicationScope private val scope: CoroutineScope
) : Library {
    override val shelf: StateFlow<Shelf> get() = synced.shelf

    override suspend fun sync() = synced.sync()

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        val title = MediaRef(type = hit.type, ids = hit.ids, title = hit.title, year = hit.year)
        return write({ api.addLibraryItem(AddLibraryItem(title, status)) }) { answer -> answer.body()?.let(::put) }
    }

    override suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved> = write({
        val run = item.run
        if (run == null) send(item.entry.id, step) else send(item.entry.id, run, step)
    }) { answer -> answer.body()?.let { Saved(put(it), answer.action) } }

    private suspend fun send(id: UUID, step: NowWrite): Response<LibraryEntry> = when (step) {
        is NowWrite.Tick ->
            api.setEpisodeWatched(id, step.episode.season, step.episode.number, EpisodeWatched(watched = true))

        is NowWrite.Page -> api.updateLibraryItem(id, LibraryItemPatch(bookPage = step.number))

        is NowWrite.Chapter -> api.updateLibraryItem(id, LibraryItemPatch(mangaChapter = step.number))

        NowWrite.Finish -> api.updateLibraryItem(id, LibraryItemPatch(status = LibraryStatus.finished))
    }

    private suspend fun send(id: UUID, run: UUID, step: NowWrite): Response<LibraryEntry> = when (step) {
        is NowWrite.Tick -> {
            val episode = step.episode
            api.setRunEpisodeWatched(id, run, episode.season, episode.number, EpisodeWatched(watched = true))
        }

        is NowWrite.Page -> api.updateLibraryRun(id, run, LibraryRunPatch(bookPage = step.number))

        is NowWrite.Chapter -> api.updateLibraryRun(id, run, LibraryRunPatch(mangaChapter = step.number))

        NowWrite.Finish -> api.updateLibraryRun(id, run, LibraryRunPatch(finished = true))
    }

    override suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched> =
        if (entry.title.type == MediaType.show) {
            write({ api.markShowWatched(entry.id) }) { answer ->
                answer.body()?.let { MarkedWatched(put(it.entry), it.episodes, it.action?.id) }
            }
        } else {
            write({ send(entry.id, NowWrite.Finish) }) { answer ->
                answer.body()?.let { MarkedWatched(put(it), episodes = 0, answer.action) }
            }
        }

    override suspend fun remove(id: UUID): CallResult<Unit> = write({ api.deleteLibraryItem(id) }) { remove(id) }

    /** What the action touched is read again, so the shelf shows it as it was before. */
    override suspend fun undo(action: UUID): CallResult<Unit> = outlivingTheScreen {
        val writer = synced.writer()
        val undone = call({ api.undoAction(action) }) { it.body() }
        if (undone is CallResult.Done) {
            undone.value.itemIds.forEach { id -> call({ api.getLibraryItem(id) }) { it.body()?.let(writer::put) } }
        }
        when (undone) {
            is CallResult.Done -> CallResult.Done(Unit)
            is CallResult.Failure -> undone
        }
    }

    override suspend fun watching(): CallResult<List<WatchingItem>> = call({ api.listWatching() }) { it.body()?.items }

    /** [keep] puts what the server saved on the shelf. */
    private suspend fun <R, T : Any> write(
        request: suspend () -> Response<R>,
        keep: Writer.(Response<R>) -> T?
    ): CallResult<T> = outlivingTheScreen {
        val writer = synced.writer()
        call(request) { writer.keep(it) }
    }

    /** Leaving the screen that asked must not lose what the server went on to save. */
    private suspend fun <T> outlivingTheScreen(work: suspend () -> T): T = scope.async { work() }.await()
}

/** The journaled action a write made, which an undo takes back. */
private val Response<*>.action: UUID?
    get() = try {
        headers()["Aaru-Action"]?.let(UUID::fromString)
    } catch (_: IllegalArgumentException) {
        null
    }
