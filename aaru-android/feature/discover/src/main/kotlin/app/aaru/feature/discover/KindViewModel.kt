package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.books.BooksYear
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.imports.Imports
import app.aaru.data.library.Shelf
import app.aaru.rules.KindShelf
import app.aaru.rules.MediaKind
import app.aaru.rules.discoverOf
import app.aaru.rules.isWaitingCapture
import app.aaru.rules.kind
import app.aaru.rules.kindShelves
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.Said
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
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
import kotlinx.coroutines.launch

/**
 * One kind's page.
 *
 * @property holdsNothing nothing on the shelf, which is only said once the library is known.
 * @property books what the page of books has above its shelf, and null for another kind.
 */
internal data class KindState(
    val kind: MediaKind,
    val shelves: List<KindShelf> = emptyList(),
    val holdsNothing: Boolean = false,
    val rows: RowsState = RowsState(),
    val known: Known = Known(),
    val books: BooksState? = null
)

/**
 * @property waiting the captures being read or with a plan, newest first.
 * @property none a sync said that there is no book, of any status: the page opens on the import box.
 */
internal data class BooksState(
    val read: Int = 0,
    val reading: Int = 0,
    val planned: Int = 0,
    val waiting: List<ImportJob> = emptyList(),
    val none: Boolean = false
) {
    val hasYear: Boolean get() = read + reading + planned > 0
}

/** What the page of books reads besides its shelf. */
internal class BooksReader @Inject constructor(private val year: BooksYear, private val imports: Imports) {
    private val read = MutableStateFlow(0)

    /** How many were read this year, and the captures that wait. */
    val all: Flow<Pair<Int, List<ImportJob>>> = combine(read, imports.index) { read, imports ->
        read to imports.jobs.orEmpty().filter { it.isWaitingCapture }.sortedByDescending { it.createdAt }
    }.distinctUntilChanged()

    /** The last figure stays when the next does not come. */
    suspend fun count() {
        (year.read() as? CallResult.Done)?.let { read.value = it.value }
    }

    suspend fun refresh(): Unit = coroutineScope {
        launch { count() }
        launch { imports.refresh() }
    }

    /** The captures, for as long as one is worked on. */
    suspend fun watch(): Unit = imports.watch()
}

@HiltViewModel(assistedFactory = KindViewModel.Factory::class)
internal class KindViewModel @AssistedInject constructor(
    @Assisted private val kind: MediaKind,
    private val rows: RowsReader,
    private val books: BooksReader,
    private val library: Shelved,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(kind: MediaKind): KindViewModel
    }

    val state: StateFlow<KindState> = combine(
        library.shelf,
        rows.of { discoverOf(it, kind) },
        library.known,
        books.all
    ) { shelf, rows, known, (read, waiting) ->
        kindState(kind, shelf).copy(rows = rows, known = known).let {
            it.copy(books = it.books?.copy(read = read, waiting = waiting))
        }
    }.flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), KindState(kind))

    val said: Flow<Said> = library.said

    /** While the page is on screen. Books read this year are counted again when the library changes. */
    suspend fun follow(): Unit = coroutineScope {
        launch { library.sync() }
        launch { rows.open() }
        if (kind == MediaKind.Book) {
            launch { books.watch() }
            library.shelf.map { it.changes }.distinctUntilChanged().collect { books.count() }
        }
    }

    fun refresh() {
        viewModelScope.launch { library.sync() }
        viewModelScope.launch { rows.refresh() }
        if (kind == MediaKind.Book) viewModelScope.launch { books.refresh() }
    }

    fun add(card: CatalogCard, status: LibraryStatus) {
        viewModelScope.launch { library.add(card, status) }
    }

    fun undo(action: UUID) {
        viewModelScope.launch { library.undo(action) }
    }
}

/** What the [shelf] alone says of the page. */
internal fun kindState(kind: MediaKind, shelf: Shelf): KindState {
    val shelves = kindShelves(shelf.entries, kind)
    val books = BooksState(
        reading = shelves.count(LibraryStatus.inProgress),
        planned = shelves.count(LibraryStatus.wishlist),
        none = shelf.synced && shelf.entries.none { it.title.kind == kind }
    )
    return KindState(
        kind,
        shelves,
        holdsNothing = shelves.isEmpty() && (shelf.synced || shelf.entries.isNotEmpty()),
        books = books.takeIf { kind == MediaKind.Book }
    )
}

private fun List<KindShelf>.count(status: LibraryStatus): Int = find { it.status == status }?.all ?: 0
