package app.aaru.feature.library

import app.aaru.api.generated.models.LibraryEntry
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.rules.NowItem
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
internal sealed interface Said {
    /** The action that takes it back, when there is one. */
    val undo: UUID? get() = null

    data class Stepped(val item: NowItem, val step: NowWrite, override val undo: UUID?) : Said

    data class Marked(val result: MarkedWatched) : Said {
        override val undo get() = result.action
    }

    data class Removed(val title: String) : Said

    data object Undone : Said

    data class Failed(val why: CallResult.Failure) : Said
}

/** The writes a library screen makes: one at a time for each title, and each says what came of it. */
internal class LibraryActions @Inject constructor(private val library: Library) {
    private val writing = MutableStateFlow(emptySet<UUID>())
    private val outcomes = Channel<Said>(Channel.BUFFERED)

    /** The titles with a write on its way: their buttons wait. */
    val pending: StateFlow<Set<UUID>> = writing.asStateFlow()
    val said: Flow<Said> = outcomes.receiveAsFlow()

    suspend fun step(item: NowItem, step: NowWrite) =
        write(item.entry.id, { library.write(item, step) }) { Said.Stepped(item, step, it.action) }

    suspend fun markWatched(entry: LibraryEntry) = write(entry.id, { library.markWatched(entry) }, Said::Marked)

    suspend fun remove(entry: LibraryEntry) =
        write(entry.id, { library.remove(entry.id) }) { Said.Removed(entry.title.title) }

    suspend fun undo(action: UUID) = write(action, { library.undo(action) }) { Said.Undone }

    private suspend fun <T> write(id: UUID, send: suspend () -> CallResult<T>, say: (T) -> Said) {
        if (id in writing.value) return
        writing.update { it + id }
        try {
            outcomes.send(
                when (val result = send()) {
                    is CallResult.Done -> say(result.value)
                    is CallResult.Failure -> Said.Failed(result)
                }
            )
        } finally {
            writing.update { it - id }
        }
    }
}
