package app.aaru.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.home.Home
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.Pick
import app.aaru.rules.key
import app.aaru.rules.kind
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    private val home: Home,
    private val library: Library,
    private val sides: HomeSides,
    private val actions: LibraryActions,
    private val clock: Clock,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private val opened = MutableStateFlow<CalendarEntry?>(null)

    val state: StateFlow<HomeState> =
        combine(
            home.parts,
            library.shelf.map { it.entries }.distinctUntilChanged(),
            actions.pending,
            opened,
            sides.all
        ) { parts, entries, pending, opened, sides ->
            homeState(parts, entries, pending, ZonedDateTime.now(clock), opened, sides)
        }.flowOn(computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), HomeState(ZonedDateTime.now(clock)))

    val said: Flow<Said> = actions.said

    /** While Home is on screen: it is read again when it comes into view and when the library changes, if it has to be. */
    suspend fun follow(): Unit = coroutineScope {
        launch { library.sync() }
        launch { sides.follow() }
        library.shelf.map { it.changes }.distinctUntilChanged().collect { home.refresh() }
    }

    fun refresh() {
        viewModelScope.launch { library.sync() }
        viewModelScope.launch { sides.refresh() }
        viewModelScope.launch { home.refresh(asked = true) }
    }

    /** The next episode of a show, or with [season] the whole season that one is in. */
    fun tick(card: ContinueEntry, season: Boolean = false) = write {
        actions.write(card.libraryItemId, { if (season) home.markSeason(card) else home.tick(card) }) {
            if (season) {
                Said.Season(card.title.title, card.next.season, it.action)
            } else {
                Said.Stepped(NowItem(it.entry, card.title.kind ?: MediaKind.Show), NowWrite.Tick(card.next), it.action)
            }
        }
    }

    /** A film, or all that has aired of a show. */
    fun markWatched(entry: LibraryEntry) = write { actions.markWatched(entry) }

    /** Shows an airing up close, or with null closes it. */
    fun open(airing: CalendarEntry?) {
        opened.value = airing
    }

    fun mark(airing: CalendarEntry, watched: Boolean) = write {
        actions.mark(airing, watched) {
            home.mark(airing, watched).also { result ->
                if (result is CallResult.Done) {
                    opened.update { if (it?.key == airing.key) airing.copy(watched = watched) else it }
                }
            }
        }
    }

    /** It leaves Tonight at once, which says enough. */
    fun setAside(pick: Pick, verdict: Verdict) = write {
        actions.write(pick.item, { home.setAside(pick.item, verdict) }) { null }
    }

    fun step(item: NowItem, step: NowWrite) = write { actions.step(item, step) }

    fun add(hit: CatalogHit, kind: MediaKind, status: LibraryStatus) = write {
        actions.write(hit.writing, { library.add(hit, status) }) { Said.Added(hit.title, kind, status) }
    }

    fun undo(action: UUID) = write { actions.undo(action) }

    private companion object {
        const val STAYS_MILLIS = 5_000L
    }
}

private fun ViewModel.write(work: suspend () -> Unit) {
    viewModelScope.launch { work() }
}
