package app.aaru.data.assistant

import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatThread
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ChatHint
import app.aaru.api.status
import app.aaru.data.CallResult
import app.aaru.data.di.ApplicationScope
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.library.Library
import app.aaru.data.requests.Requests
import app.aaru.data.session.SessionScoped
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Singleton
internal class AssistantKeeper @Inject constructor(
    private val thread: ChatThread,
    private val files: ChatFilesKeeper,
    private val library: Library,
    private val sharing: AiSharing,
    private val requests: Requests,
    @param:ApplicationScope private val scope: CoroutineScope
) : Assistant,
    SessionScoped {
    private val held = MutableStateFlow(AssistantState())
    override val state: StateFlow<AssistantState> = held.asStateFlow()

    private val lock = Any()
    private var answer: Job? = null

    /** Moves with a sign-out, after which what was on its way is another account's. */
    private var account = 0

    override suspend fun look() {
        val before = synchronized(lock) { account }
        val status = thread.status()
        synchronized(lock) {
            if (status != null && before == account) {
                held.update { it.copy(isOn = status.assistant, hasVoice = status.voice) }
            }
        }
    }

    override fun open() {
        if (!thread.reopen() && !held.value.isAnswering) {
            files.clear()
            held.update { it.emptied() }
        }
    }

    override fun ask(question: String, hint: ChatHint?): Boolean = synchronized(lock) {
        val words = question.trim()
        val sent = if (held.value.isAnswering) null else files.take()
        if (sent == null || (words.isEmpty() && sent.isEmpty())) return false
        val asked = Asked(UUID.randomUUID(), words, sent.map { it.file.name })
        held.update { it.copy(turns = it.turns + asked) }
        val before = answer
        val now = account
        answer = scope.launch {
            // One that was closed may still be stopping, and the chat takes one question at a time.
            before?.join()
            try {
                thread.ask(words, hint, sent.map { it.file.id }).collect { reply -> show(asked.id, reply) }
            } finally {
                // Its own job: this one may have been stopped, and a change made before that must still show.
                scope.launch { settle(asked.id, now) }
            }
        }
        true
    }

    /** An answer that has ended, as one that was closed has, takes nothing more. */
    private fun show(id: UUID, reply: ChatReply) = held.update { state ->
        state.copy(
            turns = state.turns.map {
                if (it.id == id && it.reply.state == ChatReply.State.Working) it.copy(reply = reply) else it
            }
        )
    }

    private suspend fun settle(id: UUID, asker: Int) {
        if (synchronized(lock) { asker != account }) return
        val problem = held.value.turns.firstOrNull { it.id == id }?.reply?.problem
        if (problem is ChatProblem.Said && problem.code == SHARING_NEEDED) sharing.refused()
        if (problem != null) look()
        library.sync()
    }

    override fun close() {
        synchronized(lock) { answer?.cancel() }
        held.update { state -> state.copy(turns = state.turns.map { it.copy(reply = it.reply.cancelled()) }) }
    }

    override fun startOver() {
        close()
        files.clear()
        thread.reset()
        held.update { it.emptied() }
    }

    /** Its own job, as is an undo: what came of it must show also when the card is gone meanwhile. */
    override suspend fun answer(plan: UUID, approved: Boolean): CallResult<AgentPlan> = scope.async {
        requests.answer(plan, approved).also { ended ->
            if (ended is CallResult.Done) {
                held.update { state ->
                    val turns = state.turns.map { if (it.plan?.id == plan) it.copy(decided = ended.value) else it }
                    state.copy(turns = turns)
                }
            }
        }
    }.await()

    override suspend fun undo(action: UUID): CallResult<Unit> = scope.async {
        library.undo(action).also { undone ->
            if (undone is CallResult.Done) {
                requests.undone(action)
                held.update { if (it.turns.isEmpty()) it else it.copy(undone = it.undone + action) }
            }
        }
    }.await()

    override fun reset() {
        synchronized(lock) {
            account++
            startOver()
            held.value = AssistantState()
        }
    }

    private companion object {
        const val SHARING_NEEDED = "ai_sharing_required"
    }
}
