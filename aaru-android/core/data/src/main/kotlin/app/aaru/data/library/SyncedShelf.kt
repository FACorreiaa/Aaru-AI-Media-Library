package app.aaru.data.library

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibrarySync
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.session.SessionScoped
import app.aaru.data.session.attempt
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The shelf in memory, kept level with `/v1/library/sync` and written through to [cache].
 *
 * Each sign-in is a [session]. What was asked for in one is dropped when its answer comes in another:
 * it belongs to someone else.
 */
@Singleton
internal class SyncedShelf @Inject constructor(
    private val api: DefaultApi,
    private val cache: LibraryCache,
    @param:ApplicationScope private val scope: CoroutineScope
) : SessionScoped {
    private val current = MutableStateFlow(Shelf())
    val shelf: StateFlow<Shelf> = current.asStateFlow()

    // All of these are held by `lock`.
    private val lock = Any()
    private var session = 0
    private var entries = emptyMap<UUID, LibraryEntry>()
    private var token: String? = null
    private var running: Job? = null

    /** A sync was asked for during a sync, which may have started before the change it is wanted for. */
    private var again = false

    /** Changed in memory and not yet on disk. */
    private val unsaved = mutableSetOf<UUID>()

    /** One disk write at a time. Each writes what memory holds by then, so the last change wins. */
    private val disk = Mutex()

    /** Over once memory has what the disk had. */
    val loading: Job = scope.launch { load() }

    private suspend fun load() {
        val started = synchronized(lock) { session }
        val stored = disk.withLock { attempt { cache.load() } } ?: return
        synchronized(lock) {
            if (started != session) return
            // What was written while the disk was read is newer than what the disk held.
            entries = stored.entries.associateBy { it.id } - unsaved + entries
            token = stored.token
            publish()
        }
    }

    suspend fun sync() {
        val run = synchronized(lock) {
            again = true
            running ?: scope.launch(start = CoroutineStart.LAZY) { run(session) }.also { running = it }
        }
        run.join()
    }

    private suspend fun run(started: Int) {
        loading.join()
        while (wanted(started)) {
            val since = synchronized(lock) { token }
            pulled(started, call({ api.syncLibrary(since) }) { it.body() })
        }
    }

    /** Whether to ask (once more), and says so on the shelf. */
    private fun wanted(started: Int): Boolean = synchronized(lock) {
        if (started != session) return false
        val go = again
        again = false
        if (!go) running = null
        current.update { it.copy(syncing = go) }
        go
    }

    private fun pulled(started: Int, answer: CallResult<LibrarySync>): Unit = synchronized(lock) {
        if (started != session) return
        when (answer) {
            is CallResult.Failure -> current.update { it.copy(problem = answer) }

            is CallResult.Done -> {
                token = answer.value.token
                val first = !current.value.synced
                current.update { it.copy(synced = true, problem = null) }
                change(answer.value.items, answer.value.deleted, counts = !first)
            }
        }
    }

    /** For a write made in this session. */
    fun writer(): Writer = Writer(synchronized(lock) { session })

    inner class Writer(private val started: Int) {
        /** The entry as the shelf holds it: only a title's own page needs each episode and run. */
        fun put(entry: LibraryEntry): LibraryEntry {
            val kept = entry.held()
            written(listOf(kept), emptyList())
            return kept
        }

        fun remove(id: UUID) = written(emptyList(), listOf(id))

        /**
         * Brings the titles the shelf holds level with [fresh], which was only read. A sync names what was
         * written, so what the server works out by the day (the next episode, the backlog) grows old without
         * it. It never undoes a later write or brings back what was removed, and is not one of [Shelf.changes].
         */
        suspend fun refresh(fresh: List<LibraryEntry>) {
            loading.join()
            synchronized(lock) {
                if (started != session) return
                val newer = fresh.map { it.held() }.filter { entry ->
                    entries[entry.id]?.let { it != entry && !it.updatedAt.isAfter(entry.updatedAt) } ?: false
                }
                if (newer.isNotEmpty()) change(newer, emptyList(), counts = false)
            }
        }

        private fun LibraryEntry.held() = copy(watchedEpisodes = null, runs = null)

        /** The server was reached, so a shelf that says it is behind catches up now. */
        private fun written(put: List<LibraryEntry>, removed: List<UUID>): Unit = synchronized(lock) {
            if (started != session) return
            change(put, removed, counts = true)
            if (current.value.problem != null) scope.launch { sync() }
        }
    }

    /** Called with `lock` held. A sync gives back the app's own writes, which [counts] only once. */
    private fun change(put: List<LibraryEntry>, removed: List<UUID>, counts: Boolean) {
        val differs = put.any { entries[it.id] != it } || removed.any { it in entries }
        if (counts && differs) current.update { it.copy(changes = it.changes + 1) }
        entries = entries - removed.toSet() + put.associateBy { it.id }
        unsaved += removed
        unsaved += put.map { it.id }
        publish()
        scope.launch { save() }
    }

    private fun publish() {
        current.update { shelf -> shelf.copy(entries = entries.values.sortedByDescending { it.updatedAt }) }
    }

    private suspend fun save() {
        // Until then `unsaved` tells what is newer than the disk, and there is no token to keep.
        loading.join()
        disk.withLock {
            val started: Int
            val everything: Map<UUID, LibraryEntry>
            val changed: Set<UUID>
            val upTo: String?
            synchronized(lock) {
                started = session
                everything = entries
                changed = unsaved.toSet()
                upTo = token
                unsaved.clear()
            }
            // A full disk costs the cache, not the change. What was not saved goes with the next write.
            attempt { cache.save(everything, changed, upTo) }
                ?: synchronized(lock) { if (started == session) unsaved += changed }
        }
    }

    /** Memory is empty when this returns. The disk follows, before anything of the next user's. */
    override fun reset() {
        synchronized(lock) {
            session++
            entries = emptyMap()
            token = null
            running?.cancel()
            running = null
            again = false
            unsaved.clear()
            current.value = Shelf()
        }
        scope.launch { disk.withLock { attempt { cache.clear() } } }
    }
}
