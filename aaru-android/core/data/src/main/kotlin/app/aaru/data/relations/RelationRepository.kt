package app.aaru.data.relations

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationOrder
import app.aaru.api.generated.models.TitleTree
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.rules.known
import java.util.UUID
import javax.inject.Inject

internal class RelationRepository @Inject constructor(private val api: DefaultApi) : Relations {
    override suspend fun title(id: UUID, order: RelationOrder): CallResult<RelationGraph> =
        call({ api.getTitleRelations(id, order.asked) }) { it.body()?.known() }

    override suspend fun tree(id: UUID): CallResult<TitleTree> =
        call({ api.getTitleTree(id, cast = true) }) { it.body()?.known() }

    override suspend fun list(id: UUID): CallResult<RelationGraph> = call({
        api.getListGraph(id)
    }) { it.body()?.known() }

    override suspend fun find(ref: MediaRef): CallResult<UUID> = call({
        api.resolveTitle(ref)
    }) { it.body()?.title?.id }

    override suspend fun planChain(id: UUID, order: RelationOrder): CallResult<UUID> =
        call({ api.planRelationChain(id, order.asked) }) { it.body()?.id }

    /** Release order is what the server takes by itself. */
    private val RelationOrder.asked: RelationOrder? get() = takeIf { it == RelationOrder.story }
}
