package app.aaru.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.data.lists.Lists
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.RowsSetting
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.NowTitles
import app.aaru.rules.WordFilter
import app.aaru.rules.kind
import app.aaru.rules.nowTitles
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.shelf.ShelfTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the library is narrowed to. Null is every one. */
internal data class LibraryFilter(
    val kind: MediaKind? = null,
    val status: LibraryStatus? = null,
    val words: String = ""
)

internal sealed interface LibraryContent {
    data object Loading : LibraryContent

    /** Nothing has ever loaded here, and the first sync failed. */
    data class Failed(val why: CallResult.Failure) : LibraryContent

    /** A sync said so: a failure never reads as an empty library. */
    data object Empty : LibraryContent

    data object NothingMatches : LibraryContent

    data class Titles(val titles: List<ShelfTitle>, val now: List<NowTitles> = emptyList()) : LibraryContent
}

/** [counts]: how many of the chosen kind are in each status. [behind]: why what shows may be out of date. [lists]: how many there are. */
internal data class LibraryState(
    val filter: LibraryFilter = LibraryFilter(),
    val content: LibraryContent = LibraryContent.Loading,
    val counts: Map<LibraryStatus, Int> = emptyMap(),
    val showsRows: Boolean = false,
    val syncing: Boolean = false,
    val behind: CallResult.Failure? = null,
    val pending: Set<UUID> = emptySet(),
    val lists: Int? = null
)

@HiltViewModel
internal class LibraryViewModel @Inject constructor(
    private val library: Library,
    private val lists: Lists,
    private val display: DisplaySettings,
    private val actions: LibraryActions,
    private val saved: SavedStateHandle,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private val filter = MutableStateFlow(
        LibraryFilter(
            kind = MediaKind.entries.find { it.name == saved[KIND] },
            status = LibraryStatus.entries.find { it.name == saved[STATUS] }
        )
    )

    val state: StateFlow<LibraryState> =
        combine(library.shelf, filter, display.showsRows(RowsSetting.Library), actions.pending, lists.index) {
                shelf,
                filter,
                rows,
                pending,
                lists
            ->
            libraryState(shelf, filter, rows ?: false, pending).copy(lists = lists.lists?.size)
        }
            .flowOn(computation)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), LibraryState(filter.value))

    val said: Flow<Said> = actions.said

    fun refresh() {
        viewModelScope.launch { library.sync() }
        viewModelScope.launch { lists.refresh() }
    }

    fun choose(kind: MediaKind?) {
        saved[KIND] = kind?.name
        filter.update { it.copy(kind = kind) }
    }

    fun choose(status: LibraryStatus?) {
        saved[STATUS] = status?.name
        filter.update { it.copy(status = status) }
    }

    /** Everything with [status], whatever was chosen before. */
    fun open(status: LibraryStatus) {
        choose(kind = null)
        choose(status)
        type("")
    }

    /** What is typed stays in the field, which outlives this. */
    fun type(words: String) = filter.update { it.copy(words = words) }

    fun showRows(rows: Boolean) {
        viewModelScope.launch { display.setShowsRows(RowsSetting.Library, rows) }
    }

    fun step(item: NowItem, step: NowWrite) {
        viewModelScope.launch { actions.step(item, step) }
    }

    fun markWatched(entry: LibraryEntry) {
        viewModelScope.launch { actions.markWatched(entry) }
    }

    fun remove(entry: LibraryEntry) {
        viewModelScope.launch { actions.remove(entry) }
    }

    fun undo(action: UUID) {
        viewModelScope.launch { actions.undo(action) }
    }

    private companion object {
        const val KIND = "kind"
        const val STATUS = "status"
    }
}

/** How long a screen's state is kept up after it goes: turning the phone does not start it over. */
internal const val STAYS_MILLIS = 5_000L

internal fun libraryState(shelf: Shelf, filter: LibraryFilter, rows: Boolean, pending: Set<UUID>): LibraryState {
    val ofKind = shelf.entries
        .mapNotNull { entry -> entry.title.kind?.let { ShelfTitle(entry, it) } }
        .filter { filter.kind == null || it.kind == filter.kind }
    val problem = shelf.problem
    val content = when {
        shelf.entries.isNotEmpty() -> titles(shelf, ofKind, filter)
        shelf.synced -> LibraryContent.Empty
        problem != null && !shelf.syncing -> LibraryContent.Failed(problem)
        else -> LibraryContent.Loading
    }
    return LibraryState(
        filter = filter,
        content = content,
        counts = ofKind.groupingBy { it.entry.status }.eachCount(),
        showsRows = rows,
        syncing = shelf.syncing,
        behind = problem.takeIf { shelf.entries.isNotEmpty() },
        pending = pending
    )
}

/** Now is the part in progress, so another status hides it, and so does typing: the results lead. */
private fun titles(shelf: Shelf, ofKind: List<ShelfTitle>, filter: LibraryFilter): LibraryContent {
    val words = WordFilter(filter.words)
    val found = ofKind.filter { (entry) ->
        (filter.status == null || entry.status == filter.status) &&
            words.matches(entry.title.title, entry.title.originalTitle, entry.title.byline)
    }
    if (found.isEmpty()) return LibraryContent.NothingMatches
    val showsNow = filter.words.isBlank() && (filter.status == null || filter.status == LibraryStatus.inProgress)
    return LibraryContent.Titles(found, if (showsNow) nowTitles(shelf.entries, filter.kind) else emptyList())
}
