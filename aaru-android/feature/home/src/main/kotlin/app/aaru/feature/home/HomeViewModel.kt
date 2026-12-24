package app.aaru.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.home.Home
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.Pick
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    private val home: Home,
    private val library: Library,
    private val actions: LibraryActions,
    private val clock: Clock,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    val state: StateFlow<HomeState> =
        combine(
            home.parts,
            library.shelf.map {
                it.entries
            }.distinctUntilChanged(),
            actions.pending
        ) { parts, entries, pending ->
            homeState(parts, entries, pending, ZonedDateTime.now(clock))
        }.flowOn(computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), HomeState(ZonedDateTime.now(clock)))

    val said: Flow<Said> = actions.said

    /** While Home is on screen: it is read again when it comes into view and when the library changes, if it has to be. */
    suspend fun follow(): Unit = coroutineScope {
        launch { library.sync() }
        library.shelf.map { it.changes }.distinctUntilChanged().collect { home.refresh() }
    }

    fun refresh() {
        viewModelScope.launch { library.sync() }
        viewModelScope.launch { home.refresh(asked = true) }
    }

    fun tick(card: ContinueEntry) = write {
        actions.write(card.libraryItemId, { home.tick(card) }) {
            Said.Stepped(NowItem(it.entry, card.title.kind ?: MediaKind.Show), NowWrite.Tick(card.next), it.action)
        }
    }

    fun markSeason(card: ContinueEntry) = write {
        actions.write(card.libraryItemId, { home.markSeason(card) }) {
            Said.Season(card.title.title, card.next.season, it.action)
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

    private fun write(work: suspend () -> Unit) {
        viewModelScope.launch { work() }
    }

    private companion object {
        const val STAYS_MILLIS = 5_000L
    }
}
