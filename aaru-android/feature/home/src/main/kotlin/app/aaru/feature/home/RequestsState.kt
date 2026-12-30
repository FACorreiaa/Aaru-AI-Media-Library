package app.aaru.feature.home

import app.aaru.api.generated.models.AgentPlan
import java.util.UUID

/** What agents asked for. [answering]: those whose answer is on its way. */
internal data class RequestsState(val requests: List<AgentPlan> = emptyList(), val answering: Set<UUID> = emptySet())
