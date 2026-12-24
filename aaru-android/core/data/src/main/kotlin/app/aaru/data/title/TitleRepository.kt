package app.aaru.data.title

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeWatched
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.StartLibraryRunRequest
import app.aaru.api.generated.models.TitleDetail
import app.aaru.api.generated.models.TitlePreview
import app.aaru.api.generated.models.TitleWatch
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.catalog.ref
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.action
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

@Singleton
internal class TitleRepository @Inject constructor(private val api: DefaultApi, private val writes: ShelfWrites) :
    TitlePages {
    /** Two fast taps reach the server in the order they were made. */
    private val turn = Mutex()

    override suspend fun entry(id: UUID): CallResult<LibraryEntry> = call({ api.getLibraryItem(id) }) { it.body() }

    override suspend fun title(id: UUID): CallResult<TitleDetail> = call({ api.getTitle(id) }) { it.body() }

    override suspend fun resolve(hit: CatalogHit): CallResult<TitlePreview> =
        call({ api.resolveTitle(hit.ref) }) { it.body() }

    override suspend fun places(id: UUID, region: String): CallResult<TitleWatch> =
        call({ api.getTitleWatch(id, region) }) { it.body() }

    override suspend fun write(id: UUID, write: TitleWrite): CallResult<Written> = if (write is TitleWrite.Show) {
        writes.write({ turn.withLock { api.markShow(id, write.run) } }) { answer ->
            answer.body()?.let {
                put(it.entry)
                Written(it.entry, it.action?.id, it.episodes)
            }
        }
    } else {
        writes.write({ turn.withLock { api.send(id, write) } }) { answer ->
            answer.body()?.let {
                put(it)
                Written(it, answer.action)
            }
        }
    }
}

private suspend fun DefaultApi.markShow(id: UUID, run: UUID?) =
    if (run == null) markShowWatched(id) else markRunShowWatched(id, run)

private suspend fun DefaultApi.send(id: UUID, write: TitleWrite): Response<LibraryEntry> = when (write) {
    is TitleWrite.Item -> updateLibraryItem(id, write.patch)

    is TitleWrite.Tick -> tick(id, write)

    is TitleWrite.Season -> {
        val run = write.run
        if (run == null) markSeasonWatched(id, write.number) else markRunSeasonWatched(id, run, write.number)
    }

    is TitleWrite.StartRun -> {
        val mode = if (write.log) StartLibraryRunRequest.Mode.log else StartLibraryRunRequest.Mode.start
        startLibraryRun(id, StartLibraryRunRequest(mode))
    }

    is TitleWrite.Run -> updateLibraryRun(id, write.run, write.patch)

    is TitleWrite.DeleteRun -> deleteLibraryRun(id, write.run)

    is TitleWrite.Show -> error("A whole show answers with more than the item.")
}

private suspend fun DefaultApi.tick(id: UUID, write: TitleWrite.Tick): Response<LibraryEntry> {
    val (season, number) = write.episode
    val watched = EpisodeWatched(write.watched)
    val run = write.run
    return if (run == null) {
        setEpisodeWatched(id, season, number, watched)
    } else {
        setRunEpisodeWatched(id, run, season, number, watched)
    }
}
