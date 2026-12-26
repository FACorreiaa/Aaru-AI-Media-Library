package app.aaru.shelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.TitleSummary
import app.aaru.data.CallResult
import app.aaru.data.catalog.ref
import app.aaru.data.lists.ListPages
import app.aaru.data.lists.Lists
import app.aaru.data.lists.ListsIndex
import app.aaru.data.lists.ref
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A title to put on a list. It need not be in the library. */
public data class Listable(val ref: MediaRef, val name: String) {
    public constructor(title: TitleSummary) : this(title.ref, title.title)

    public constructor(hit: CatalogHit) : this(hit.ref, hit.title)
}

/**
 * @property title what is being added, or null when nobody asked.
 * @property holding the lists known to have it.
 * @property working the lists it is on its way to.
 * @property naming a new list is being named.
 */
public data class AddToListState(
    val title: Listable? = null,
    val index: ListsIndex = ListsIndex(),
    val holding: Set<UUID> = emptySet(),
    val working: Set<UUID> = emptySet(),
    val naming: NameSaving? = null,
    val problem: CallResult.Failure? = null
)

/** What [AddToListSheet] shows. A screen that offers it has one, and [open]s it for a title. */
@HiltViewModel
public class AddToListViewModel @Inject internal constructor(private val lists: Lists, private val pages: ListPages) :
    ViewModel() {
    private val held = MutableStateFlow(AddToListState())

    public val state: StateFlow<AddToListState> =
        combine(held, lists.index) { state, index -> state.copy(index = index) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), AddToListState())

    /** Changes nothing once the sheet is closed, or open for another title. */
    private fun during(title: Listable, change: (AddToListState) -> AddToListState) =
        held.update { if (it.title === title) change(it) else it }

    public fun open(title: Listable) {
        held.value = AddToListState(title)
        viewModelScope.launch {
            lists.refresh()
            // Not knowing is not worth a word: adding it twice changes nothing.
            val holding = lists.holding(title.ref) as? CallResult.Done
            if (holding != null) during(title) { it.copy(holding = it.holding + holding.value) }
        }
    }

    public fun close() {
        held.value = AddToListState()
    }

    public fun retry() {
        viewModelScope.launch { lists.refresh() }
    }

    public fun add(list: UUID) {
        val now = held.value
        val title = now.title ?: return
        if (list in now.working || list in now.holding) return
        during(title) { it.copy(working = it.working + list, problem = null) }
        viewModelScope.launch {
            val answer = pages.add(list, title.ref)
            during(title) {
                it.copy(
                    working = it.working - list,
                    holding = if (answer is CallResult.Done) it.holding + list else it.holding,
                    problem = answer as? CallResult.Failure
                )
            }
        }
    }

    /** Asks for a new list's name, or stops asking. */
    public fun name(asks: Boolean): Unit = held.update { it.copy(naming = if (asks) NameSaving() else null) }

    /** Makes the list, and puts the title on it. */
    public fun create(name: String) {
        val title = held.value.title ?: return
        during(title) { it.copy(naming = NameSaving(saving = true)) }
        viewModelScope.launch {
            when (val answer = lists.create(name)) {
                is CallResult.Failure -> during(title) { it.copy(naming = NameSaving(problem = answer)) }

                is CallResult.Done -> {
                    during(title) { it.copy(naming = null) }
                    if (held.value.title === title) add(answer.value.id)
                }
            }
        }
    }

    private companion object {
        const val STAYS_MILLIS = 5_000L
    }
}
