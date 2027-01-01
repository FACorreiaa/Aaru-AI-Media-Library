package app.aaru.data.worlds

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldSummary
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.rules.known
import java.util.UUID
import javax.inject.Inject

internal class WorldRepository @Inject constructor(private val api: DefaultApi) : Worlds {
    override suspend fun of(id: UUID): CallResult<World> = call({ api.getTitleWorld(id) }) { it.body()?.known() }

    override suspend fun mine(): CallResult<List<WorldSummary>> =
        call({ api.listMyWorlds() }) { answer -> answer.body()?.worlds?.map { it.known() } }

    override suspend fun planRest(id: UUID): CallResult<UUID> = call({ api.planWorldRest(id) }) { it.body()?.id }
}
