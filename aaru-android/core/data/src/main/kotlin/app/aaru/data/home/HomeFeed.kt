package app.aaru.data.home

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.DefaultApi.SpanGetStats
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.library.SyncedShelf
import app.aaru.data.session.SessionScoped
import app.aaru.rules.AiringWindow
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/** Home in memory, written through to [cache]. Each sign-in is a [session], as [SyncedShelf]'s are. */
@Singleton
internal class HomeFeed @Inject constructor(
    private val api: DefaultApi,
    private val cache: HomeCache,
    private val shelf: SyncedShelf,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope
) : SessionScoped {
    private val current = MutableStateFlow(HomeParts())
    val parts: StateFlow<HomeParts> = current.asStateFlow()

    /** What a read started from. */
    private class Read(val changes: Int, val at: ZonedDateTime) {
        /** A day that has turned changes what airs today and what Tonight is. */
        fun holds(changes: Int, now: ZonedDateTime): Boolean = changes == this.changes &&
            at.toLocalDate() == now.toLocalDate() &&
            Duration.between(at, now) <= FRESH
    }

    // All of these are held by `lock`.
    private val lock = Any()
    private var session = 0
    private var running: Job? = null
    private var read: Read? = null

    /** The rows of Discover on their way, and the session they are for. */
    private var asking: Pair<Int, Deferred<CallResult<Unit>>>? = null

    /** A refresh was asked for during one, which may have started before the change it is wanted for. */
    private var again = false

    private val disk = Mutex()

    /** Over once memory has what the disk had. */
    val loading: Job = scope.launch {
        val started = synchronized(lock) { session }
        val stored = disk.withLock { cache.load() }
        put(started) { stored.copy(loading = it.loading) }
    }

    /** Drops what was asked for in a session that has ended: it is someone else's. */
    private fun put(started: Int, change: (HomeParts) -> HomeParts): Boolean = synchronized(lock) {
        if (started == session) current.update(change)
        started == session
    }

    /** [asked] for by the user, or only when something may have changed since. */
    suspend fun refresh(asked: Boolean) {
        val run = synchronized(lock) {
            val failed = running == null && current.value.problem != null
            val holds = read?.holds(shelf.shelf.value.changes, ZonedDateTime.now(clock)) ?: false
            if (!asked && holds && !failed) return
            again = true
            running ?: scope.launch(start = CoroutineStart.LAZY) { run(session) }.also { running = it }
        }
        run.join()
    }

    private suspend fun run(started: Int) {
        loading.join()
        while (wanted(started)) {
            // Not waited for: a server that has none kept takes its time over them, and nothing else is about them.
            scope.launch(start = CoroutineStart.UNDISPATCHED) { Writer(started).askDiscover() }
            coroutineScope {
                launch { core(started) }
                launch {
                    // The shelf says what is in progress, and this what is left of it: they are kept level.
                    val shelf = shelf.writer()
                    keep(started, HomeCache.watching, { api.listWatching() }, { it.items }) { copy(watching = it) }
                        ?.let { items -> shelf.refresh(items.map { it.entry }) }
                }
                launch {
                    keep(started, HomeCache.week, {
                        api.getStats(span = SpanGetStats.last7, tz = zone)
                    }, { it }) { copy(week = it) }
                }
                launch { tonight(started) }
            }
        }
    }

    private val zone: String get() = clock.zone.id

    private fun wanted(started: Int): Boolean = synchronized(lock) {
        if (started != session) return false
        val go = again
        again = false
        if (go) read = Read(shelf.shelf.value.changes, ZonedDateTime.now(clock)) else running = null
        current.update { it.copy(loading = go) }
        go
    }

    /** The user's own rows and what airs, which are only right together. */
    private suspend fun core(started: Int) = coroutineScope {
        val (from, to) = AiringWindow.of(ZonedDateTime.now(clock))
        val airs = async { call({ api.getCalendar(from, to) }) { it.body()?.items } }
        val next = call({ api.getUpNext() }) { it.body() }
        val airing = airs.await()
        if (next is CallResult.Done && airing is CallResult.Done) {
            if (put(started) { it.copy(upNext = next.value, airing = airing.value, problem = null) }) {
                save(started, HomeCache.upNext, next.value)
                save(started, HomeCache.airing, airing.value)
            }
        } else {
            put(started) { it.copy(problem = next as? CallResult.Failure ?: airing as CallResult.Failure) }
        }
    }

    /** For a change made in this session, or a part of it read alone. */
    fun writer(): Writer = Writer(synchronized(lock) { session })

    inner class Writer(private val started: Int) {
        fun put(change: (HomeParts) -> HomeParts) {
            this@HomeFeed.put(started, change)
        }

        suspend fun askTonight() = tonight(started)

        /** Only what the widgets show, for when Home is not looked at. */
        suspend fun askWidgets(): Unit = coroutineScope {
            loading.join()
            launch { core(started) }
            launch { keep(started, HomeCache.streak, { api.getProgress() }, { it.streak }) { copy(streak = it) } }
        }

        /** Home and Discover share one read of the rows. */
        suspend fun askDiscover(): CallResult<Unit> = synchronized(lock) {
            asking?.takeIf { (session, answer) -> session == started && answer.isActive }
                ?: (started to scope.async { discover() }).also { asking = it }
        }.second.await()

        private suspend fun discover(): CallResult<Unit> {
            // What the disk had comes first, or it would replace what is read here.
            loading.join()
            val answer = call({ api.getDiscover() }) { it.body()?.rows }
            if (answer !is CallResult.Done) return answer as CallResult.Failure
            if (put(started) { it.copy(discover = answer.value) }) save(started, HomeCache.discover, answer.value)
            return CallResult.Done(Unit)
        }
    }

    private suspend fun tonight(started: Int) {
        val hidden = current.value.hidden
        // What is set aside while this is on its way stays so: the answer may not know of it yet.
        keep(started, HomeCache.tonight, { api.getTonight(zone) }, { it }) {
            copy(tonight = it, hidden = this.hidden - hidden)
        }
    }

    /** Asks for a part that says nothing when it does not come. Null when it did not, or is someone else's. */
    private suspend fun <R, T : Any> keep(
        started: Int,
        part: HomeCache.Part<T>,
        request: suspend () -> Response<R>,
        value: (R & Any) -> T,
        change: HomeParts.(T) -> HomeParts
    ): T? {
        val answer = call(request) { response -> response.body()?.let(value) } as? CallResult.Done ?: return null
        val kept = put(started) { it.change(answer.value) }
        if (kept) save(started, part, answer.value)
        return answer.value.takeIf { kept }
    }

    private suspend fun <T> save(started: Int, part: HomeCache.Part<T>, value: T) = disk.withLock {
        if (synchronized(lock) { started == session }) cache.save(part, value)
    }

    /** Memory is empty when this returns. The disk follows, before anything of the next user's. */
    override fun reset() {
        synchronized(lock) {
            session++
            running?.cancel()
            running = null
            asking?.second?.cancel()
            asking = null
            read = null
            again = false
            current.value = HomeParts()
        }
        scope.launch { disk.withLock { cache.clear() } }
    }

    private companion object {
        /** How long what was read is taken as still so, when nothing here changed. */
        val FRESH: Duration = Duration.ofMinutes(30)
    }
}
