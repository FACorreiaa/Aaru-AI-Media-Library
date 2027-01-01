package app.aaru.feature.title

import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.Shelf
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleWrite
import java.math.BigDecimal
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Item [id] as its page has it: what the library's shelf says, what was read for the page, and what is being sent. */
internal class OpenTitle(private val id: UUID, private val pages: TitlePages, private val library: Library) {
    private val held = MutableStateFlow(Held())

    val changes: Flow<TitleContent> = combine(library.shelf, held, ::contentOf)

    /** What the page shows now, whether or not anyone is collecting it. */
    val content: TitleContent get() = contentOf(library.shelf.value, held.value)
    val room: TitleContent.Room? get() = content as? TitleContent.Room

    /** The rating without the one only let go of. */
    val ratingSent: BigDecimal?
        get() = (contentOf(library.shelf.value, held.value.copy(rating = null)) as? TitleContent.Room)?.entry?.rating

    private fun Shelf.entry(): LibraryEntry? = entries.find { it.id == id }

    private fun contentOf(shelf: Shelf, held: Held) = titleContent(shelf.entry(), held, ZonedDateTime.now())

    fun showFirst(shows: Boolean): Unit = held.update { it.copy(showsFirst = shows) }

    fun rating(letGo: BigDecimal?): Unit = held.update { it.copy(rating = letGo) }

    /** Reads the ticks again when the item was changed elsewhere. A write of this page's reaches the shelf first too. */
    suspend fun follow(): Nothing = library.shelf.collect { shelf ->
        val whole = held.value.entry?.takeIf { held.value.sending.isEmpty() }
        if (whole != null && shelf.entry()?.updatedAt?.isAfter(whole.updatedAt) == true) readEntry()
    }

    /** [region]: where the user is, for where to watch, or null when the device does not say. */
    suspend fun refresh(region: String?) {
        held.update { it.copy(loading = true) }
        coroutineScope {
            launch {
                val synced = async { library.sync() }
                val answer = readEntry()
                synced.await()
                // Only a shelf that is level with the server can say the item is not there.
                val shelf = library.shelf.value
                val gone = answer is CallResult.Refused && shelf.problem == null && shelf.entry() == null
                held.update { it.copy(gone = gone) }
            }
            launch { readTitle(region) }
        }
        held.update { it.copy(loading = false) }
    }

    suspend fun readEntry(): CallResult<LibraryEntry> {
        val sent = held.value.sent
        return pages.entry(id).also { answer ->
            held.update {
                when (answer) {
                    // What a write answered in the meantime is newer, though it may be of the same second.
                    is CallResult.Done -> (if (it.sent == sent) it.with(answer.value) else it).copy(entryProblem = null)

                    is CallResult.Failure -> it.copy(entryProblem = answer)
                }
            }
        }
    }

    private suspend fun readTitle(region: String?) {
        // After the app was closed the page opens before the shelf is back from the disk.
        val known = held.value.entry ?: library.shelf.value.entry() ?: (pages.entry(id) as? CallResult.Done)?.value
        val title = known?.title ?: return
        coroutineScope {
            launch {
                val answer = pages.title(title.id)
                held.update {
                    when (answer) {
                        is CallResult.Done -> it.copy(title = answer.value, titleProblem = null)
                        is CallResult.Failure -> it.copy(titleProblem = answer)
                    }
                }
            }
            if (region != null && (title.type == MediaType.movie || title.type == MediaType.show)) {
                launch {
                    val answer = pages.places(title.id, region)
                    if (answer is CallResult.Done) held.update { it.copy(places = answer.value) }
                }
            }
        }
    }

    /** On the page from the start, and gone from it again if it is refused. */
    suspend fun write(write: TitleWrite): Told {
        val sending = Sending(write)
        val stops = write is TitleWrite.DeleteRun && write.run == room?.entry?.activeRun?.id
        val patch: LibraryItemPatch? = (write as? TitleWrite.Item)?.patch
        held.update {
            it.copy(sending = it.sending + sending, rating = it.rating.takeIf { patch?.rating == null })
        }
        val onShelf = library.shelf.value.entry()?.status
        val answer = pages.write(id, write)
        // As the server last said it, so of two writes on their way only the one that finished it did.
        val before = held.value.entry?.status ?: onShelf
        held.update {
            val left = it.copy(sending = it.sending - sending, sent = it.sent + 1)
            if (answer is CallResult.Done) left.with(answer.value.entry) else left
        }
        return when (answer) {
            is CallResult.Done -> {
                val finished = answer.value.entry.status == LibraryStatus.finished && before != LibraryStatus.finished
                Told.Wrote(write, answer.value, stops, finished)
            }

            is CallResult.Failure -> Told.Failed(answer)
        }
    }
}
