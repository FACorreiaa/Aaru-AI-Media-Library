package app.aaru.feature.home

import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.AgentPlanChangesInner
import app.aaru.api.generated.models.AgentPlanCounts
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.requests.Requests
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Every answer comes to [ends], or fails with [failure], once [gate] is open. */
internal class FakeRequests(vararg waiting: AgentPlan) : Requests {
    override val all = MutableStateFlow(waiting.toList())
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var ends = Status.applied
    var failure: CallResult.Failure? = null

    override suspend fun refresh() {
        asked += "refresh"
    }

    override suspend fun answer(id: UUID, approved: Boolean): CallResult<AgentPlan> {
        asked += if (approved) "approve" else "refuse"
        gate.await()
        failure?.let { return it }
        val ended = all.value.first { it.id == id }.ended(ends)
        all.update { all -> all.map { if (it.id == id) ended else it } }
        return CallResult.Done(ended)
    }

    override fun undone(action: UUID) {
        asked += "undone $action"
    }
}

private val at = OffsetDateTime.parse("2026-12-24T19:00:00Z")
internal val applied: UUID = UUID(9, 9)

internal fun AgentPlan.ended(status: Status) =
    copy(status = status, actionId = applied.toString().takeIf { status == Status.applied })

private fun change(text: String, title: String) = AgentPlanChangesInner(text, UUID(9, 0), title, MediaType.manga)

/** Two manga to add, and an episode to tick. */
internal val catchUp = AgentPlan(
    UUID(9, 1),
    Status.pending,
    "Claude",
    "Add 2 titles, mark 1 episode",
    listOf(
        change("Added One Piece to Plan to read", "One Piece"),
        change("Added Berserk to Plan to read", "Berserk"),
        change("Marked S2 · E3 of Severance watched", "Severance")
    ),
    AgentPlanCounts(adds = 2, updates = 0, removes = 0, episodes = 1),
    at,
    at.plusDays(1)
)

internal val removal = AgentPlan(
    UUID(9, 2),
    Status.pending,
    "Codex",
    "Remove Berserk",
    listOf(change("Removed Berserk", "Berserk")),
    AgentPlanCounts(adds = 0, updates = 3, removes = 1, episodes = 0),
    at,
    at.plusDays(1)
)
