package app.aaru.data.relations

import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationOrder
import app.aaru.api.generated.models.TitleTree
import app.aaru.data.CallResult
import java.util.UUID

/** How titles stand to each other (GRAPH-001). Catalog data: nothing read here changes the library. */
public interface Relations {
    /** What the title [id] is related to, placed by the server. `partial` says some are still being found. */
    public suspend fun title(id: UUID, order: RelationOrder = RelationOrder.release): CallResult<RelationGraph>

    /** Where the title [id] leads (GRAPH-005), with a film's or show's first two actors. `partial` as above. */
    public suspend fun tree(id: UUID): CallResult<TitleTree>

    /** The list [id] in its own order, drawn the same way (GRAPH-004). */
    public suspend fun list(id: UUID): CallResult<RelationGraph>

    /** Aaru's own id for a title a graph names, as opening its page would find it. */
    public suspend fun find(ref: MediaRef): CallResult<UUID>

    /**
     * The main chain of the title [id] as an import to review (GRAPH-003), and that import's id. It spends one of the
     * day's captures, and adds nothing by itself.
     */
    public suspend fun planChain(id: UUID, order: RelationOrder): CallResult<UUID>
}
