package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.RelationNode
import app.aaru.api.generated.models.RelationOrder
import app.aaru.data.CallResult
import app.aaru.data.relations.Relations
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** What came of something done on the graph. */
internal sealed interface GraphNews {
    /** The chain waits in the import [id] to be reviewed. */
    data class Planned(val id: UUID) : GraphNews

    data class NotPlanned(val why: CallResult.Failure) : GraphNews

    data class NotCentred(val title: String, val why: CallResult.Failure) : GraphNews
}

/** One graph on a page of its own, which can be walked out from any title in it. */
@HiltViewModel(assistedFactory = GraphViewModel.Factory::class)
internal class GraphViewModel @AssistedInject constructor(
    @Assisted private val of: GraphOf,
    private val relations: Relations
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(of: GraphOf): GraphViewModel
    }

    private val reader = GraphReader(relations, viewModelScope, Asked(of))
    private val isPlanning = MutableStateFlow(false)
    private val outcomes = Channel<GraphNews>(Channel.BUFFERED)
    private var finding: Job? = null

    val state: StateFlow<GraphState> = reader.state

    /** The chain is on its way to being an import. */
    val planning: StateFlow<Boolean> = isPlanning.asStateFlow()
    val news: Flow<GraphNews> = outcomes.receiveAsFlow()

    fun refresh() = reader.read()

    fun order(order: RelationOrder) {
        finding?.cancel()
        if (order != state.value.asked.order) reader.read(state.value.asked.copy(order = order))
    }

    /** The graph of another title in it, in release order: the story's may not be known there. */
    fun centre(node: RelationNode) {
        finding?.cancel()
        finding = viewModelScope.launch {
            when (val found = relations.find(node.ref)) {
                is CallResult.Done -> reader.read(Asked(GraphOf.Title(found.value)))
                is CallResult.Failure -> outcomes.send(GraphNews.NotCentred(node.ref.title.orEmpty(), found))
            }
        }
    }

    /** Each is one of the day's captures, so a second tap while one is on its way makes none. */
    fun planChain() {
        val asked = state.value.asked
        val title = asked.of as? GraphOf.Title ?: return
        if (isPlanning.value || state.value.loading) return
        isPlanning.value = true
        viewModelScope.launch {
            val news = when (val plan = relations.planChain(title.id, asked.order)) {
                is CallResult.Done -> GraphNews.Planned(plan.value)
                is CallResult.Failure -> GraphNews.NotPlanned(plan)
            }
            isPlanning.value = false
            outcomes.send(news)
        }
    }
}
