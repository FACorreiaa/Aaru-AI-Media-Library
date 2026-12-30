package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.discover.Discover
import app.aaru.data.library.Library
import app.aaru.rules.LibraryIndex
import app.aaru.rules.Release
import app.aaru.rules.discoverToday
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the user has of what is out there. [pending]: the titles being added. */
internal data class Known(
    val library: LibraryIndex = LibraryIndex(emptyList()),
    val pending: Set<UUID> = emptySet(),
    val today: LocalDate = LocalDate.ofEpochDay(0)
) {
    /** [row] is where the title stands, which its badge goes by. Null for a kind this version does not know. */
    fun card(hit: CatalogHit, row: String? = null): CatalogCard? =
        CatalogCard.of(hit, library, pending, row?.let { Release.of(hit.releaseDate, it, today) })
}

/** Today's [rows], null when none ever came. [problem]: why the last load did not. */
internal data class TodayState(
    val rows: List<DiscoverRow>? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null
)

/** The rows of Today, and the library that all of Discover's cards go by. */
@HiltViewModel
internal class DiscoverViewModel @Inject constructor(
    private val discover: Discover,
    private val library: Library,
    private val actions: LibraryActions,
    private val clock: Clock,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private data class Reading(
        val now: Boolean = true,
        val came: Boolean = false,
        val problem: CallResult.Failure? = null
    )

    private val reading = MutableStateFlow(Reading())

    val today: StateFlow<TodayState> = combine(discover.rows, reading) { rows, reading ->
        TodayState(rows?.let(::discoverToday), reading.now, reading.problem)
    }.flowOn(computation).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), TodayState())

    val known: StateFlow<Known> = combine(
        library.shelf.map { it.entries }.distinctUntilChanged { old, new -> old === new }.map(::LibraryIndex),
        actions.pending
    ) { index, pending -> Known(index, pending, LocalDate.now(clock)) }
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), Known())

    val said: Flow<Said> = actions.said

    /** Discover comes into view: the rows are read once, and again only after a failure. */
    fun open() {
        viewModelScope.launch { library.sync() }
        if (!reading.value.came) refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            reading.value = reading.value.copy(now = true)
            val problem = discover.refresh() as? CallResult.Failure
            reading.value = Reading(now = false, came = problem == null, problem)
        }
    }

    fun add(card: CatalogCard, status: LibraryStatus) {
        viewModelScope.launch { actions.add(card.hit, card.kind, status) }
    }

    fun undo(action: UUID) {
        viewModelScope.launch { actions.undo(action) }
    }
}

internal const val STAYS_MILLIS = 5_000L
