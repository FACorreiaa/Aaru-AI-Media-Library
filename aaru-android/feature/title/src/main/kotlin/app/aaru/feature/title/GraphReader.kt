package app.aaru.feature.title

import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationOrder
import app.aaru.data.CallResult
import app.aaru.data.relations.Relations
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a graph is of. */
public sealed interface GraphOf {
    /** The title with this id, which is not its library item's. */
    public data class Title(val id: UUID) : GraphOf

    /** A list in its own order (GRAPH-004). */
    public data class List(val id: UUID) : GraphOf
}

/** One question to the server. A list has only its own order. */
internal data class Asked(val of: GraphOf, val order: RelationOrder = RelationOrder.release)

/**
 * A relation graph as it is on screen.
 *
 * @property asked what was asked for last, which [graph] is not the answer to while [loading].
 * @property problem why the last read failed. A [graph] from before stays.
 */
internal data class GraphState(
    val asked: Asked,
    val graph: RelationGraph? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null
)

/** Reads a graph, one question at a time: a new one ends the one before, so no answer comes late. */
internal class GraphReader(private val relations: Relations, private val scope: CoroutineScope, first: Asked) {
    private val held = MutableStateFlow(GraphState(first))
    private var reading: Job? = null

    /** What the graph on screen answered. */
    private var answered: Asked = first

    val state: StateFlow<GraphState> = held.asStateFlow()

    /** Asks again, or for another graph. One that does not come leaves the one there is, and its order. */
    fun read(asked: Asked = held.value.asked) {
        reading?.cancel()
        held.update { it.copy(asked = asked, loading = true) }
        reading = scope.launch {
            val partial = take(asked)
            // The server found the rest in the meantime. A second partial answer is how it is.
            if (partial) {
                delay(PARTIAL_MILLIS)
                take(asked)
            }
        }
    }

    /** Whether the answer said there is more to come. */
    private suspend fun take(asked: Asked): Boolean {
        val answer = when (val of = asked.of) {
            is GraphOf.Title -> relations.title(of.id, asked.order)
            is GraphOf.List -> relations.list(of.id)
        }
        when (answer) {
            is CallResult.Done -> {
                answered = asked
                held.value = GraphState(asked, answer.value, loading = false)
            }

            is CallResult.Failure -> held.update {
                it.copy(asked = if (it.graph == null) asked else answered, loading = false, problem = answer)
            }
        }
        return (answer as? CallResult.Done)?.value?.partial == true
    }

    private companion object {
        const val PARTIAL_MILLIS = 5_000L
    }
}
