package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.di.DefaultDispatcher
import app.aaru.rules.discoverToday
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.Said
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The rows of Today, and the library that all of Discover's cards go by. */
@HiltViewModel
internal class DiscoverViewModel @Inject constructor(
    private val rows: RowsReader,
    private val library: Shelved,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    val today: StateFlow<RowsState> = rows.of(::discoverToday)
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), RowsState())

    val known: StateFlow<Known> = library.known
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), Known())

    val said: Flow<Said> = library.said

    /** Discover comes into view. */
    fun open() {
        viewModelScope.launch { library.sync() }
        viewModelScope.launch { rows.open() }
    }

    fun refresh() {
        viewModelScope.launch { rows.refresh() }
    }

    fun add(card: CatalogCard, status: LibraryStatus) {
        viewModelScope.launch { library.add(card, status) }
    }

    fun undo(action: UUID) {
        viewModelScope.launch { library.undo(action) }
    }
}

internal const val STAYS_MILLIS = 5_000L
