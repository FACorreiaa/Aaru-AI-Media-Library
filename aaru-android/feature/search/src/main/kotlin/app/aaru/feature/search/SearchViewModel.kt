package app.aaru.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.SearchResults
import app.aaru.data.CallResult
import app.aaru.data.catalog.CatalogSearch
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.library.Library
import app.aaru.rules.LibraryIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.key
import app.aaru.rules.kind
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is searched for, and where. With no [kind], films, shows and anime at once. Asking again is a new [attempt]. */
internal data class Query(val text: String = "", val kind: MediaKind? = null, val attempt: Int = 0) {
    /** One letter would match everything. */
    val asks: Boolean get() = text.length >= SHORTEST

    private companion object {
        const val SHORTEST = 2
    }
}

/** A search result with a kind this version knows. [item]: the library's own, when the title is in it. */
internal data class Hit(val title: CatalogHit, val kind: MediaKind, val item: UUID?, val adding: Boolean) {
    val key: String get() = title.key
}

/**
 * [hits] are the last answer's, and stay while a new one is on its way. [answered] is the query they
 * are for: until it is the one asked, nothing is said about there being none.
 */
internal data class SearchState(
    val query: Query = Query(),
    val hits: List<Hit> = emptyList(),
    val answered: Query? = null,
    val incomplete: Boolean = false,
    val notice: String? = null,
    val problem: CallResult.Failure? = null
) {
    val searching: Boolean get() = query.asks && answered != query
    val nothingFound: Boolean get() = query.asks && !searching && problem == null && hits.isEmpty()
}

/** What came of adding a title. A null [failure] is that it was added. */
internal data class Added(val hit: Hit, val status: LibraryStatus, val failure: CallResult.Failure? = null)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class SearchViewModel @Inject constructor(
    private val catalog: CatalogSearch,
    private val library: Library,
    private val saved: SavedStateHandle,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private data class Answer(val query: Query? = null, val result: CallResult<SearchResults>? = null)

    private val query = MutableStateFlow(Query(kind = MediaKind.entries.find { it.name == saved[KIND] }))
    private val adding = MutableStateFlow(emptySet<String>())
    private val outcomes = Channel<Added>(Channel.BUFFERED)

    val added: Flow<Added> = outcomes.receiveAsFlow()

    /** A new letter drops the search before it. */
    private val answers: Flow<Answer> = query.transformLatest { asked ->
        if (asked.asks) {
            delay(PAUSE_MILLIS)
            emit(Answer(asked, catalog.search(asked.text, asked.kind)))
        } else {
            emit(Answer())
        }
    }

    private val index: Flow<LibraryIndex> =
        library.shelf.map { it.entries }.distinctUntilChanged { old, new -> old === new }.map(::LibraryIndex)

    val state: StateFlow<SearchState> =
        combine(query, answers.onStart { emit(Answer()) }, index, adding, ::searchState)
            .flowOn(computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), SearchState(query.value))

    private fun searchState(query: Query, answer: Answer, library: LibraryIndex, adding: Set<String>): SearchState {
        val found = (answer.result as? CallResult.Done)?.value
        return SearchState(
            query = query,
            hits = found?.items.orEmpty()
                .distinctBy { it.key }
                .mapNotNull { hit -> hit.kind?.let { Hit(hit, it, library.find(hit), hit.key in adding) } },
            answered = answer.query,
            incomplete = found?.incomplete ?: false,
            notice = found?.notice,
            problem = answer.result as? CallResult.Failure
        )
    }

    fun type(text: String) = query.update { it.copy(text = text.trim()) }

    fun choose(kind: MediaKind?) {
        saved[KIND] = kind?.name
        query.update { it.copy(kind = kind) }
    }

    fun retry() = query.update { it.copy(attempt = it.attempt + 1) }

    /** A second tap while one is on its way adds nothing. */
    fun add(hit: Hit, status: LibraryStatus) {
        if (hit.key in adding.value) return
        adding.update { it + hit.key }
        viewModelScope.launch {
            try {
                val result = library.add(hit.title, status)
                outcomes.send(Added(hit, status, result as? CallResult.Failure))
            } finally {
                adding.update { it - hit.key }
            }
        }
    }

    private companion object {
        const val KIND = "kind"
        const val PAUSE_MILLIS = 300L
        const val STAYS_MILLIS = 5_000L
    }
}
