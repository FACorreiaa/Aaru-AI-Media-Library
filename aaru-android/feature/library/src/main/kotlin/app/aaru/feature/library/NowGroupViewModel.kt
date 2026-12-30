package app.aaru.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.RowsSetting
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem
import app.aaru.rules.NowSort
import app.aaru.rules.nowTitles
import app.aaru.rules.sortedFor
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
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
import kotlinx.coroutines.launch

/**
 * @property facts what airs next and how much is left, by library item id. Empty until they arrive.
 * @property showsRows what the user chose, or null for what suits the window.
 */
internal data class NowGroupState(
    val entries: List<LibraryEntry> = emptyList(),
    val facts: Map<UUID, WatchingItem> = emptyMap(),
    val showsRows: Boolean? = null,
    val pending: Set<UUID> = emptySet()
)

/** One group's page (APP-018). Its order and kind belong to the visit, so the screen holds them. */
@HiltViewModel
internal class NowGroupViewModel @Inject constructor(
    private val library: Library,
    private val display: DisplaySettings,
    private val actions: LibraryActions,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private val facts = MutableStateFlow(emptyMap<UUID, WatchingItem>())

    val state: StateFlow<NowGroupState> =
        combine(library.shelf, facts, display.showsRows(RowsSetting.Now), actions.pending) {
                shelf,
                facts,
                rows,
                pending
            ->
            NowGroupState(shelf.entries, facts, rows, pending)
        }.flowOn(computation)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STAYS_MILLIS),
                NowGroupState(library.shelf.value.entries)
            )

    val said: Flow<Said> = actions.said

    fun refresh(group: NowGroup) {
        viewModelScope.launch { library.sync() }
        loadFacts(group)
    }

    /** The other groups need nothing past the library. Without them the page is only plainer. */
    private fun loadFacts(group: NowGroup) {
        if (group != NowGroup.Watching) return
        viewModelScope.launch {
            val answer = library.watching()
            if (answer is CallResult.Done) facts.value = answer.value.associateBy { it.entry.id }
        }
    }

    fun showRows(rows: Boolean) {
        viewModelScope.launch { display.setShowsRows(RowsSetting.Now, rows) }
    }

    fun step(item: NowItem, step: NowWrite, group: NowGroup) {
        viewModelScope.launch {
            actions.step(item, step)
            loadFacts(group)
        }
    }

    fun undo(action: UUID, group: NowGroup) {
        viewModelScope.launch {
            actions.undo(action)
            loadFacts(group)
        }
    }
}

internal data class NowGroupTitles(val active: List<NowItem>, val backlog: List<NowItem>)

/** The backlog is long and untouched, so it goes A to Z unless another order is chosen. */
internal fun NowGroupState.titles(group: NowGroup, kind: MediaKind?, sort: NowSort): NowGroupTitles {
    val titles = nowTitles(entries, kind).find { it.group == group } ?: return NowGroupTitles(emptyList(), emptyList())
    val airings = facts.mapNotNull { (id, fact) -> fact.nextAiring?.let { id to it.airsAt } }.toMap()
    return NowGroupTitles(
        titles.active.sortedFor(sort, airings),
        titles.backlog.sortedFor(if (sort == NowSort.Recent) NowSort.Title else sort, airings)
    )
}
