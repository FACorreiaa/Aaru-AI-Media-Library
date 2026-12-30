package app.aaru.shelf

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.title.Written
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.episode
import app.aaru.rules.key
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** What came of a write, for the toast. */
public sealed interface Said {
    /** The server names no action to take it back by, so the toast leads to History, which does. */
    public sealed interface InHistory : Said

    /** The action that takes it back, when there is one. */
    public val undo: UUID? get() = null

    public data class Stepped(val item: NowItem, val step: NowWrite, override val undo: UUID?) : Said

    public data class Marked(val result: MarkedWatched) : Said {
        override val undo: UUID? get() = result.action
    }

    /** One episode of the first watch, marked or not any more. */
    public data class Episode(
        val title: String,
        val episode: EpisodeRef,
        val watched: Boolean,
        override val undo: UUID?
    ) : Said

    /** Every aired episode of a season. */
    public data class Season(val title: String, val number: Int, override val undo: UUID?) : Said

    /** What an agent asked for, once the user said yes. */
    public data class Applied(val summary: String, override val undo: UUID?) : Said

    /** From the catalog. History takes it back. */
    public data class Added(val title: String, val kind: MediaKind, val status: LibraryStatus) : Said

    public data class Removed(val title: String) : InHistory

    /** Taken off a list, which leaves the library as it is. */
    public data class OffList(val title: String, val list: String) : InHistory

    public data class ListDeleted(val name: String) : InHistory

    public data object Undone : Said

    public data class Failed(val why: CallResult.Failure) : Said
}

/** What a mark of this episode waits under. */
public val CalendarEntry.writing: UUID get() = UUID.nameUUIDFromBytes(key.toString().toByteArray())

/** What a write to a title from the catalog waits under: it has no library item yet. */
public val CatalogHit.writing: UUID get() = UUID.nameUUIDFromBytes(key.toByteArray())

/** The writes a library screen makes: one at a time for each title, and each says what came of it. */
public class LibraryActions @Inject public constructor(private val library: Library) {
    private val writing = MutableStateFlow(emptySet<UUID>())
    private val outcomes = Channel<Said>(Channel.BUFFERED)

    /** The titles with a write on its way: their buttons wait. */
    public val pending: StateFlow<Set<UUID>> = writing.asStateFlow()
    public val said: Flow<Said> = outcomes.receiveAsFlow()

    public suspend fun step(item: NowItem, step: NowWrite): Unit =
        write(item.entry.id, { library.write(item, step) }) { Said.Stepped(item, step, it.action) }

    public suspend fun markWatched(entry: LibraryEntry): Unit = write(entry.id, {
        library.markWatched(entry)
    }, Said::Marked)

    public suspend fun remove(entry: LibraryEntry): Unit =
        write(entry.id, { library.remove(entry.id) }) { Said.Removed(entry.title.title) }

    /** From the catalog, as what. */
    public suspend fun add(hit: CatalogHit, kind: MediaKind, status: LibraryStatus): Unit =
        write(hit.writing, { library.add(hit, status) }) { Said.Added(hit.title, kind, status) }

    public suspend fun undo(action: UUID): Unit = write(action, { library.undo(action) }) { Said.Undone }

    /** One at a time for each episode, so two of one show can be marked one after the other. */
    public suspend fun mark(entry: CalendarEntry, watched: Boolean, send: suspend () -> CallResult<Written>): Unit =
        write(entry.writing, send) { Said.Episode(entry.title.title, entry.episode, watched, it.action) }

    /** Any other write to the title [id]. Null from [say] is a write that says nothing when it works. */
    public suspend fun <T> write(id: UUID, send: suspend () -> CallResult<T>, say: (T) -> Said?) {
        if (id in writing.value) return
        writing.update { it + id }
        try {
            val said = when (val result = send()) {
                is CallResult.Done -> say(result.value)
                is CallResult.Failure -> Said.Failed(result)
            }
            if (said != null) outcomes.send(said)
        } finally {
            writing.update { it - id }
        }
    }
}
