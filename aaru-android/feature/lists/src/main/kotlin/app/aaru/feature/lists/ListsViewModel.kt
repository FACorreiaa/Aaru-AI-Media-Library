package app.aaru.feature.lists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.ListSummary
import app.aaru.data.CallResult
import app.aaru.data.lists.Lists
import app.aaru.data.lists.ListsIndex
import app.aaru.rules.WordFilter
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.NameSaving
import app.aaru.shelf.Said
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A name being asked for: [list]'s new one, or with none a new list's. */
internal data class Naming(val list: ListSummary? = null, val saving: NameSaving = NameSaving())

internal data class ListsState(
    val index: ListsIndex = ListsIndex(),
    val words: String = "",
    val naming: Naming? = null
) {
    val matching: List<ListSummary> = WordFilter(words).let { filter ->
        index.lists.orEmpty().filter { filter.matches(it.name) }
    }
}

@HiltViewModel
internal class ListsViewModel @Inject constructor(private val lists: Lists, private val actions: LibraryActions) :
    ViewModel() {
    private val words = MutableStateFlow("")
    private val naming = MutableStateFlow<Naming?>(null)

    val state: StateFlow<ListsState> = combine(lists.index, words, naming, ::ListsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), ListsState())

    val said: Flow<Said> = actions.said

    fun refresh() {
        viewModelScope.launch { lists.refresh() }
    }

    fun type(text: String) {
        words.value = text
    }

    /** Asks for a name, or with null stops asking. */
    fun name(asked: Naming?) {
        naming.value = asked
    }

    /** The dialog stays, with what was typed, until the name is saved. */
    fun save(name: String) {
        val asked = naming.value?.copy(saving = NameSaving(saving = true)) ?: return
        naming.value = asked
        viewModelScope.launch {
            val answer = if (asked.list == null) lists.create(name) else lists.rename(asked.list.id, name)
            // Unless it was closed meanwhile, or opened for another.
            naming.update {
                when {
                    it !== asked -> it
                    answer is CallResult.Failure -> asked.copy(saving = NameSaving(problem = answer))
                    else -> null
                }
            }
        }
    }

    fun delete(list: ListSummary) {
        viewModelScope.launch {
            actions.write(list.id, { lists.delete(list.id) }) { Said.ListDeleted(list.name) }
        }
    }
}

/** How long a screen's state is kept up after it goes: turning the phone does not start it over. */
internal const val STAYS_MILLIS = 5_000L
