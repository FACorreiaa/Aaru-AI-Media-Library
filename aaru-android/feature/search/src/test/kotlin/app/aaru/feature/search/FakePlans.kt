package app.aaru.feature.search

import app.aaru.api.generated.models.CatalogHit
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportPlans
import java.util.UUID

internal class FakePlans : ImportPlans {
    val matched = mutableListOf<String>()
    var answer: CallResult<Unit> = CallResult.Done(Unit)

    override suspend fun match(id: UUID, row: Int, hit: CatalogHit): CallResult<Unit> {
        matched += "$id $row ${hit.title}"
        return answer
    }

    override fun detail(id: UUID) = error("not from search")
    override suspend fun read(id: UUID) = error("not from search")
    override suspend fun approve(id: UUID) = error("not from search")
    override suspend fun discard(id: UUID) = error("not from search")
    override suspend fun undoListens(id: UUID) = error("not from search")
    override suspend fun guess(id: UUID) = error("not from search")
    override suspend fun leaveOut(id: UUID, row: Int, leftOut: Boolean) = error("not from search")
}
