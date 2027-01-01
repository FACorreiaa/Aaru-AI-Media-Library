package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryItemPatch.Clear
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.di.ApplicationScope
import app.aaru.data.library.Library
import app.aaru.data.title.TitlePages
import app.aaru.data.title.TitleWrite
import app.aaru.data.title.Written
import app.aaru.shelf.Listable
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What came of a write, for the toast. */
internal sealed interface Told {
    /** The action that takes it back, when there is one. */
    val undo: UUID? get() = null

    /** [stopped]: it ended a rewatch or reread that was still open. [finished]: it made the title finished. */
    data class Wrote(
        val write: TitleWrite,
        val result: Written,
        val stopped: Boolean = false,
        val finished: Boolean = false
    ) : Told {
        override val undo get() = result.action
    }

    data object Undone : Told

    data class Failed(val why: CallResult.Failure) : Told

    /** The page has nothing left to show. */
    data class Removed(val title: String) : Told
}

/** One library item and its title. Each write shows at once, and goes back when the server says no. */
@HiltViewModel(assistedFactory = TitleViewModel.Factory::class)
internal class TitleViewModel @AssistedInject constructor(
    @Assisted private val id: UUID,
    pages: TitlePages,
    private val library: Library,
    @param:ApplicationScope private val outliving: CoroutineScope
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: UUID): TitleViewModel
    }

    private val title = OpenTitle(id, pages, library)
    private val outcomes = Channel<Told>(Channel.BUFFERED)
    private var ratingSoon: Job? = null

    val content: StateFlow<TitleContent> =
        title.changes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), title.content)

    val told: Flow<Told> = outcomes.receiveAsFlow()

    /** What the page would put on a list, once it has come. */
    val listable: Listable? get() = title.room?.entry?.title?.let(::Listable)

    init {
        viewModelScope.launch { title.follow() }
    }

    fun refresh(region: String?) {
        viewModelScope.launch { title.refresh(region) }
    }

    fun tick(episode: EpisodeRef) {
        val room = title.room?.takeUnless { it.isTicking(episode) } ?: return
        send(TitleWrite.Tick(episode, episode !in room.watched, room.run))
    }

    /** Every aired episode of [season], or of the whole show, or of its open rewatch. */
    fun mark(season: Int?) {
        val room = title.room ?: return
        when {
            season != null -> send(TitleWrite.Season(season, room.run))
            !room.runBusy -> send(TitleWrite.Show(room.run))
        }
    }

    /** Watched on a show marks every aired episode, and says how many. */
    fun choose(status: LibraryStatus) {
        val room = title.room ?: return
        when {
            status == room.entry.status -> Unit
            status == LibraryStatus.finished && room.isShow -> if (!room.runBusy) send(TitleWrite.Show())
            else -> send(TitleWrite.Item(LibraryItemPatch(status = status)))
        }
    }

    /** Saved a moment after the last change, so a run of key presses is one action. Leaving the page saves it too. */
    fun rate(rating: BigDecimal?) {
        ratingSoon?.cancel()
        val sent = title.ratingSent
        title.rating(rating)
        when {
            rating == null -> if (sent != null) send(TitleWrite.Item(LibraryItemPatch(clear = listOf(Clear.rating))))

            sent?.compareTo(rating) == 0 -> title.rating(null)

            else -> ratingSoon = outliving.launch {
                delay(RATING_MILLIS)
                val write = TitleWrite.Item(LibraryItemPatch(rating = rating))
                withContext(NonCancellable) { outcomes.send(title.write(write)) }
            }
        }
    }

    fun note(text: String) {
        val words = text.trim()
        val patch =
            if (words.isEmpty()) LibraryItemPatch(clear = listOf(Clear.notes)) else LibraryItemPatch(notes = words)
        send(TitleWrite.Item(patch))
    }

    fun send(write: TitleWrite) {
        viewModelScope.launch { outcomes.send(title.write(write)) }
    }

    fun showFirst(shows: Boolean) = title.showFirst(shows)

    fun undo(action: UUID) {
        viewModelScope.launch {
            val answer = library.undo(action)
            if (answer is CallResult.Done) title.readEntry()
            outcomes.send(if (answer is CallResult.Failure) Told.Failed(answer) else Told.Undone)
        }
    }

    fun remove() {
        val name = title.room?.entry?.title?.title ?: return
        viewModelScope.launch {
            val answer = library.remove(id)
            outcomes.send(if (answer is CallResult.Failure) Told.Failed(answer) else Told.Removed(name))
        }
    }

    private companion object {
        /** How long the state is kept up after the screen goes: turning the phone does not start it over. */
        const val STAYS_MILLIS = 5_000L
        const val RATING_MILLIS = 500L
    }
}
