package app.aaru.feature.title

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationEdge
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationNode
import app.aaru.api.generated.models.RelationOrder
import app.aaru.data.CallResult
import app.aaru.data.relations.Relations
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred

/** A node of a graph: [rank] is its column and [lane] its row. */
internal fun node(title: String, rank: Int, lane: Int = 0, type: MediaType = MediaType.movie, year: Int? = null) =
    RelationNode(
        title,
        MediaRef(type, ids = ExternalIds(tmdb = title), title = title, year = year),
        rank,
        lane,
        mainChain = lane == 0,
        centre = false
    )

internal val dunePartTwoItem = UUID(0, 2)

/** Two films and what hangs from them, the first one's page on screen and the first one seen. */
internal val duneGraph = RelationGraph(
    nodes = listOf(
        node("Dune: Part One", 0, year = 2021).copy(centre = true, format = "movie", status = LibraryStatus.finished),
        node("Dune", 0, lane = 1, type = MediaType.book, year = 1965),
        node("Dune: Part Two", 1, year = 2024)
            .copy(format = "movie", status = LibraryStatus.wishlist, libraryItemId = dunePartTwoItem),
        node("Dune: Prophecy", 1, lane = 1, type = MediaType.show, year = 2024).copy(format = "tv"),
        node("Dune: Part Three", 2, year = 2026).copy(format = "movie")
    ),
    edges = listOf(
        RelationEdge("Dune: Part One", "Dune: Part Two", Relation.sequel),
        RelationEdge("Dune: Part Two", "Dune: Part Three", Relation.sequel),
        RelationEdge("Dune", "Dune: Part One", Relation.adaptation),
        RelationEdge("Dune: Part One", "Dune: Prophecy", Relation.spinOff)
    ),
    order = RelationOrder.release,
    storyOrderAvailable = true,
    partial = false,
    startHere = "Dune: Part Two"
)

internal val duneTitle = UUID(0, 5)
internal val drawn = GraphState(Asked(GraphOf.Title(duneTitle)), duneGraph, loading = false)

/** The server. Each question waits for its turn in [gates], if it has one. */
internal class FakeRelations : Relations {
    val asked = mutableListOf<String>()
    val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
    var answer: CallResult<RelationGraph> = CallResult.Done(duneGraph)
    var found: CallResult<UUID> = CallResult.Done(UUID(0, 6))
    var planned: CallResult<UUID> = CallResult.Done(UUID(0, 7))

    /** What is there to be read by the time a question's gate opens. */
    private suspend fun <T> take(question: String, answer: () -> T): T {
        asked += question
        gates[question]?.await()
        return answer()
    }

    override suspend fun title(id: UUID, order: RelationOrder): CallResult<RelationGraph> =
        take("title ${id.leastSignificantBits} $order") {
            when (val now = answer) {
                is CallResult.Done -> CallResult.Done(now.value.copy(order = order))
                is CallResult.Failure -> now
            }
        }

    override suspend fun list(id: UUID) = take("list ${id.leastSignificantBits}") { answer }
    override suspend fun find(ref: MediaRef) = take("find ${ref.title}") { found }
    override suspend fun planChain(id: UUID, order: RelationOrder) =
        take("chain ${id.leastSignificantBits} $order") { planned }
}
