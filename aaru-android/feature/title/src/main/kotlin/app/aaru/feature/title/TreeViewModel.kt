package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.TitleTree
import app.aaru.data.CallResult
import app.aaru.data.relations.Relations
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a title leads. [tree] is null while there is nothing to show; [opened]: in the sheet a finish opens. */
internal data class TreeState(val tree: TitleTree? = null, val opened: Boolean = false)

/** "From here" (GRAPH-005). A read that fails says nothing: it is a signpost, and its absence takes nothing away. */
@HiltViewModel(assistedFactory = TreeViewModel.Factory::class)
internal class TreeViewModel @AssistedInject constructor(
    @Assisted private val title: UUID,
    private val relations: Relations
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(title: UUID): TreeViewModel
    }

    private val held = MutableStateFlow(TreeState())
    private var reading: Job? = null

    /** A finish whose tree has not opened yet. */
    private var finish: (() -> Boolean)? = null

    val state: StateFlow<TreeState> = held.asStateFlow()

    /** Also after a title it leads to was changed on its own page: the marks here are the server's. */
    fun refresh() {
        reading?.cancel()
        reading = viewModelScope.launch {
            val partial = take()
            val opens = finish?.invoke() == true
            finish = null
            held.update { it.copy(opened = it.tree != null && (it.opened || opens)) }
            if (partial) {
                delay(PARTIAL_MILLIS)
                take()
            }
        }
    }

    /**
     * A tap finished the title: its tree, which lights it now, opens once if it leads anywhere. [still]: it was not
     * undone in the meantime. Another read begun before the answer came opens it instead.
     */
    fun finished(still: () -> Boolean) {
        finish = still
        refresh()
    }

    fun close(): Unit = held.update { it.copy(opened = false) }

    /** Whether the answer said there is more to come. */
    private suspend fun take(): Boolean {
        val answer = (relations.tree(title) as? CallResult.Done)?.value ?: return false
        val tree = answer.takeIf { it.branches.isNotEmpty() }
        held.update { TreeState(tree, it.opened && tree != null) }
        return answer.partial
    }

    private companion object {
        const val PARTIAL_MILLIS = 5_000L
    }
}
