package app.aaru.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.SearchResults
import app.aaru.data.CallResult
import app.aaru.data.catalog.CatalogSearch
import app.aaru.data.catalog.ref
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.library.Library
import app.aaru.data.lists.ListPages
import app.aaru.rules.LibraryIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.holds
import app.aaru.rules.key
import app.aaru.rules.kind
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

/** The list that is searched for, by its [name] once that is known. */
internal data class Into(val name: String?)

/**
 * A search result with a kind this version knows. [item]: the library's own, when the title is in it.
 * [onList]: the list that is searched for has it.
 */
internal data class Hit(
    val title: CatalogHit,
    val kind: MediaKind,
    val item: UUID?,
    val adding: Boolean,
    val onList: Boolean = false
) {
    val key: String get() = title.key
}

/**
 * [hits] are the last answer's, and stay while a new one is on its way. [answered] is the query they
 * are for: until it is the one asked, nothing is said about there being none. [into] is null when titles
 * are added to the library, as they are unless the search was opened from a list.
 */
internal data class SearchState(
    val query: Query = Query(),
    val hits: List<Hit> = emptyList(),
    val answered: Query? = null,
    val incomplete: Boolean = false,
    val notice: String? = null,
    val problem: CallResult.Failure? = null,
    val into: Into? = null
) {
    val searching: Boolean get() = query.asks && answered != query
    val nothingFound: Boolean get() = query.asks && !searching && problem == null && hits.isEmpty()
}

/** What came of adding a title, to the library with a [status] or to [list]. A null [failure] is that it was added. */
internal data class Added(
    val hit: Hit,
    val status: LibraryStatus? = null,
    val list: Into? = null,
    val failure: CallResult.Failure? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = SearchViewModel.Factory::class)
internal class SearchViewModel @AssistedInject constructor(
    @Assisted private val into: UUID?,
    private val catalog: CatalogSearch,
    private val library: Library,
    private val pages: ListPages,
    private val saved: SavedStateHandle,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        /** [into]: the list titles are searched for, or null for the library. */
        fun create(into: UUID?): SearchViewModel
    }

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

    private val list: Flow<ListDetail?> = into?.let(pages::list) ?: flowOf(null)

    val state: StateFlow<SearchState> =
        combine(query, answers.onStart { emit(Answer()) }, index, adding, list, ::searchState)
            .flowOn(computation)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STAYS_MILLIS),
                SearchState(
                    query.value,
                    into = into?.let {
                        Into(null)
                    }
                )
            )

    init {
        // It is there already, unless the app was closed on this screen.
        if (into != null) viewModelScope.launch { if (list.first() == null) pages.read(into) }
    }

    private fun searchState(
        query: Query,
        answer: Answer,
        library: LibraryIndex,
        adding: Set<String>,
        list: ListDetail?
    ): SearchState {
        val found = (answer.result as? CallResult.Done)?.value
        return SearchState(
            query = query,
            hits = found?.items.orEmpty()
                .distinctBy { it.key }
                .mapNotNull { hit ->
                    hit.kind?.let { Hit(hit, it, library.find(hit), hit.key in adding, list?.holds(hit.ref) == true) }
                },
            answered = answer.query,
            incomplete = found?.incomplete ?: false,
            notice = found?.notice,
            problem = answer.result as? CallResult.Failure,
            into = into?.let { Into(list?.name) }
        )
    }

    fun type(text: String) = query.update { it.copy(text = text.trim()) }

    fun choose(kind: MediaKind?) {
        saved[KIND] = kind?.name
        query.update { it.copy(kind = kind) }
    }

    fun retry() = query.update { it.copy(attempt = it.attempt + 1) }

    fun add(hit: Hit, status: LibraryStatus) = add(hit, Added(hit, status)) { library.add(hit.title, status) }

    /** To the list, and not to the library. */
    fun addToList(hit: Hit) {
        if (into != null) add(hit, Added(hit, list = state.value.into)) { pages.add(into, hit.title.ref) }
    }

    /** A second tap while one is on its way adds nothing. */
    private fun add(hit: Hit, added: Added, send: suspend () -> CallResult<*>) {
        if (hit.key in adding.value) return
        adding.update { it + hit.key }
        viewModelScope.launch {
            try {
                outcomes.send(added.copy(failure = send() as? CallResult.Failure))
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
