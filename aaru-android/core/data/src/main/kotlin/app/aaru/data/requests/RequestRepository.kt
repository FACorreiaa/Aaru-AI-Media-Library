package app.aaru.data.requests

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.session.SessionScoped
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The requests in memory only. One for the app, so an answer shows wherever it was given. */
@Singleton
internal class RequestRepository @Inject constructor(
    private val api: DefaultApi,
    private val writes: ShelfWrites,
    private val shelf: SyncedShelf,
    @param:ApplicationScope private val scope: CoroutineScope
) : Requests,
    SessionScoped {
    /** @property session counts the sign-ins. An answer to what another one asked is dropped. */
    private data class Held(val session: Int = 0, val requests: List<AgentPlan> = emptyList())

    private val held = MutableStateFlow(Held())

    override val all: Flow<List<AgentPlan>> = held.map { it.requests }.distinctUntilChanged()

    override suspend fun refresh() {
        val before = held.value
        val answer = call({ api.listPlans() }) { it.body()?.items }
        if (answer !is CallResult.Done) return
        keep(before.session) { now ->
            // Answered since this was asked: the server may have listed them as they were before.
            val answered = now.filter { it.status != Status.pending && it !in before.requests }
            val waiting = answer.value.filter { plan ->
                plan.status == Status.pending && answered.none { it.id == plan.id }
            }
            (waiting + answered).sortedByDescending { it.createdAt }
        }
    }

    override suspend fun answer(id: UUID, approved: Boolean): CallResult<AgentPlan> = writes.outlivingTheScreen {
        val session = held.value.session
        val sent = if (approved) {
            call({ api.approvePlan(id) }) { it.body()?.plan }
        } else {
            call({ api.denyPlan(id) }) { it.body() }
        }
        val ended = if (sent is CallResult.Failure) ended(id) ?: sent else sent
        if (ended is CallResult.Done) {
            keep(session) { now -> now.map { if (it.id == id) ended.value else it } }
            // What it changed is in the library. Nobody waits for that.
            if (ended.value.status == Status.applied) scope.launch { shelf.sync() }
        }
        ended
    }

    /** After a no, or no answer: what became of it, or null when it still waits. */
    private suspend fun ended(id: UUID): CallResult.Done<AgentPlan>? {
        val now = call({ api.getPlan(id) }) { it.body() } as? CallResult.Done
        return now?.takeIf { it.value.status != Status.pending && it.value.status != Status.unknown }
    }

    override fun undone(action: UUID) = keep(held.value.session) { now ->
        now.filterNot { it.actionId.equals(action.toString(), ignoreCase = true) }
    }

    override fun reset(): Unit = held.update { Held(session = it.session + 1) }

    /** Changes what is held, unless someone else signed in meanwhile. */
    private fun keep(session: Int, change: (List<AgentPlan>) -> List<AgentPlan>) =
        held.update { if (it.session == session) it.copy(requests = change(it.requests)) else it }
}
