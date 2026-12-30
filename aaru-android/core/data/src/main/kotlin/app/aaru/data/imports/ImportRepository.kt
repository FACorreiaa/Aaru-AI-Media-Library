package app.aaru.data.imports

import app.aaru.api.ImportUploads
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.DefaultApi.KindCreateCaptureImport
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.CreateAniListImportRequest
import app.aaru.api.generated.models.CreateCATFeedImportRequest
import app.aaru.api.generated.models.CreateCaptureImportRequest
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LeaveOutImportRow200Response
import app.aaru.api.generated.models.LeaveOutImportRowRequest
import app.aaru.api.generated.models.ListenAccount
import app.aaru.api.generated.models.ResolveImportRowRequest
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.catalog.ref
import app.aaru.data.di.ApplicationScope
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.lists.ListRepository
import app.aaru.data.session.SessionScoped
import app.aaru.rules.Capture
import app.aaru.rules.ImportSource
import app.aaru.rules.isImported
import app.aaru.rules.isListens
import app.aaru.rules.isWorking
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

/** The user's imports, in memory only. One for the app, so every screen shows the same. */
@Singleton
internal class ImportRepository @Inject constructor(
    private val api: DefaultApi,
    private val uploads: ImportUploads,
    private val writes: ShelfWrites,
    private val shelf: SyncedShelf,
    private val lists: ListRepository,
    @param:ApplicationScope private val scope: CoroutineScope
) : Imports,
    SessionScoped {
    private val held = MutableStateFlow(HeldImports())

    /**
     * Changes to a plan go one at a time: each is answered with the whole import's counts, so the last answer has
     * to be the last change's.
     */
    private val turn = Mutex()

    override val index: Flow<ImportsIndex> = held.map { it.index }.distinctUntilChanged()

    /** Asks again when a write ended meanwhile: the answer may be from before it. */
    private suspend fun <R, T : Any> read(
        request: suspend () -> Response<R>,
        value: (R) -> T,
        keep: (HeldImports, T) -> HeldImports
    ): CallResult<T> {
        while (true) {
            val before = held.value
            val answer = call(request) { it.body()?.let(value) }
            if (answer !is CallResult.Done) return answer
            val now = held.updateAndGet {
                if (it.session == before.session && it.settled == before.settled) keep(it, answer.value) else it
            }
            if (now.session != before.session || now.settled == before.settled) return answer
        }
    }

    private suspend fun <R, T : Any> write(
        request: suspend () -> Response<R>,
        value: (Response<R>) -> T?,
        keep: (HeldImports, T) -> HeldImports
    ): CallResult<T> = writes.outlivingTheScreen {
        val session = held.value.session
        call(request, value).also { answer ->
            held.keep(session) {
                val done = it.copy(settled = it.settled + 1)
                if (answer is CallResult.Done) keep(done, answer.value) else done
            }
        }
    }

    override suspend fun refresh() {
        val session = held.value.session
        val answer = read({ api.listImports() }, { it.items }) { now, jobs -> now.with(jobs) }
        if (answer is CallResult.Failure) held.keep(session) { it.copy(index = it.index.copy(problem = answer)) }
    }

    override suspend fun watch() {
        refresh()
        while (held.value.index.jobs.orEmpty().any { it.isWorking }) {
            delay(PAUSE)
            refresh()
        }
    }

    override suspend fun settled(id: UUID) {
        refresh()
        // Also when it did not come: the next one may.
        while (held.value.index.jobs?.any { it.id == id && it.isWorking } != false) {
            delay(PAUSE)
            refresh()
        }
    }

    override suspend fun start(start: ImportStart): CallResult<ImportJob> =
        write({ send(start) }, { it.body() }) { now, job -> now.with(job) }

    private suspend fun send(start: ImportStart): Response<ImportJob> = when (start) {
        is ImportStart.Export ->
            uploads.export(start.source.asked, start.file.name, start.file.bytes.toRequestBody(start.source.mediaType))

        is ImportStart.Account -> when (start.source) {
            ImportSource.AniList -> api.createAniListImport(CreateAniListImportRequest(start.username))
            ImportSource.LastFm -> api.createLastFMImport(ListenAccount(start.username))
            ImportSource.ListenBrainz -> api.createListenBrainzImport(ListenAccount(start.username))
            else -> error("${start.source} is not read by username")
        }

        is ImportStart.CatLink -> api.createCATFeedImport(CreateCATFeedImportRequest(start.url))

        is ImportStart.CatShows -> uploads.cat(start.text.toRequestBody("text/plain".toMediaType()))

        ImportStart.Trakt -> api.createTraktImport()
    }

    override fun reset(): Unit = held.update { HeldImports(session = it.session + 1) }

    /** One import's part, apart so neither has more to it than one can take in. */
    internal inner class Plans : ImportPlans {
        override fun detail(id: UUID): Flow<ImportDetail?> = held.map { it.details[id] }.distinctUntilChanged()

        override suspend fun read(id: UUID) = read({ api.getImport(id) }, { it }) { now, detail -> now.with(detail) }

        private suspend fun <R, T : Any> change(
            request: suspend () -> Response<R>,
            value: (Response<R>) -> T?,
            keep: (HeldImports, T) -> HeldImports
        ): CallResult<T> = writes.outlivingTheScreen { turn.withLock { write(request, value, keep) } }

        private suspend fun changeRow(
            request: suspend () -> Response<LeaveOutImportRow200Response>
        ): CallResult<LeaveOutImportRow200Response> =
            change(request, { it.body() }) { now, answer -> now.with(answer.job, listOf(answer.row)) }

        override suspend fun approve(id: UUID): CallResult<ImportJob> = writes.outlivingTheScreen {
            val sent = change({ api.applyImport(id) }, { it.body() }) { now, job -> now.with(job) }
            // Its rows say what became of them. After a no, or no answer, it says what the import is now.
            val now = (read(id) as? CallResult.Done)?.value?.job
            val job = (sent as? CallResult.Done)?.value
                ?: now?.takeIf { sent == CallResult.Offline && it.isImported }
            if (job == null) {
                sent
            } else {
                if (!job.isListens) catchUp()
                CallResult.Done(job)
            }
        }

        override suspend fun discard(id: UUID) = change({ api.deleteImport(id) }, { }) { now, _ -> now.without(id) }

        override suspend fun undoListens(id: UUID) =
            change({ api.undoListenImport(id) }, { }) { now, _ -> now.without(id) }

        override suspend fun match(id: UUID, row: Int, hit: CatalogHit): CallResult<Unit> = writes.outlivingTheScreen {
            val answer = changeRow { api.resolveImportRow(id, row, ResolveImportRowRequest(hit.ref)) }
            if (answer is CallResult.Done && answer.value.job.isImported) catchUp()
            answer.done()
        }

        override suspend fun guess(id: UUID): CallResult<Int> {
            val answer = change({ api.matchAllImportRows(id) }, { it.body() }) { now, all ->
                now.with(all.job, all.rows)
            }
            return when (answer) {
                is CallResult.Done -> CallResult.Done(answer.value.remaining)
                is CallResult.Failure -> answer
            }
        }

        override suspend fun leaveOut(id: UUID, row: Int, leftOut: Boolean): CallResult<Unit> =
            changeRow { api.leaveOutImportRow(id, row, LeaveOutImportRowRequest(leftOut)) }.done()
    }

    /** What was approved is in the library and on the lists. Nobody waits for them. */
    private fun catchUp() {
        scope.launch { shelf.sync() }
        scope.launch { lists.refresh() }
    }

    internal inner class Stremio : StremioLinks {
        override suspend fun start() = call({ api.startStremioLink() }) { it.body() }

        override suspend fun poll(code: String): StremioPoll {
            // 204 is not yet, and an answer without a body otherwise is none at all.
            val answer = write({ api.pollStremioLink(code) }, { StremioAnswer(it.body()) }) { now, (job) ->
                if (job == null) now else now.with(job)
            }
            return when (answer) {
                is CallResult.Done -> answer.value.job?.let(StremioPoll::Approved) ?: StremioPoll.Pending
                CallResult.Offline -> StremioPoll.Pending
                is CallResult.Refused -> StremioPoll.Ended(answer)
            }
        }
    }

    internal inner class Sending : Captures {
        override suspend fun send(capture: Capture, booksOnly: Boolean): CallResult<CaptureAnswer> =
            writes.outlivingTheScreen {
                val session = held.value.session
                val answer = call(
                    { post(capture, KindCreateCaptureImport.book.takeIf { booksOnly }) },
                    refused = { if (it.code == SHARING_REQUIRED) CaptureAnswer.SharingNeeded else null }
                ) { said -> said.body()?.let(CaptureAnswer::Started) }
                held.keep(session) {
                    val done = it.copy(settled = it.settled + 1)
                    ((answer as? CallResult.Done)?.value as? CaptureAnswer.Started)?.let { done.with(it.job) } ?: done
                }
                answer
            }

        private suspend fun post(capture: Capture, kind: KindCreateCaptureImport?): Response<ImportJob> =
            when (capture) {
                is Capture.Text -> api.createCaptureImport(CreateCaptureImportRequest(text = capture.text), kind)
                is Capture.Link -> api.createCaptureImport(CreateCaptureImportRequest(url = capture.url), kind)
                is Capture.Pictures -> uploads.pictures(capture.jpegs.toBody(), kind?.value)
            }
    }

    private data class StremioAnswer(val job: ImportJob?)

    private companion object {
        val PAUSE = 2.seconds
        const val SHARING_REQUIRED = "ai_sharing_required"
    }
}

/** Changes what is held, unless someone else signed in meanwhile. */
private fun MutableStateFlow<HeldImports>.keep(session: Int, change: (HeldImports) -> HeldImports) =
    update { if (it.session == session) change(it) else it }

private fun CallResult<*>.done(): CallResult<Unit> = when (this) {
    is CallResult.Done -> CallResult.Done(Unit)
    is CallResult.Failure -> this
}
