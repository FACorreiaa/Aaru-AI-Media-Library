package app.aaru.data.voice

import app.aaru.api.generated.models.ChatHint
import app.aaru.data.assistant.Assistant
import app.aaru.data.di.ApplicationScope
import app.aaru.data.session.SessionScoped
import app.aaru.data.voice.VoiceState.Phase
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One job has the microphone and then the speaker, so Aaru never hears itself and a cancel lets go of both. */
@Singleton
internal class VoiceKeeper @Inject constructor(
    private val ear: VoiceEar,
    private val reader: ReplyReader,
    private val assistant: Assistant,
    @param:ApplicationScope private val scope: CoroutineScope
) : Voice,
    SessionScoped {
    private val held = MutableStateFlow(VoiceState())
    override val state: StateFlow<VoiceState> = held.asStateFlow()
    override val level: StateFlow<Float> = ear.level
    override val isMuted: Flow<Boolean> = reader.isMuted
    override val hasMicrophone: Boolean get() = ear.exists

    private val lock = Any()

    /** Moves with each question and each cancel: what an older one still has to say is not shown. */
    private var turn = 0
    private var flow: Job = scope.launch { ear.forget() }

    override fun listen(hint: ChatHint?): Unit = synchronized(lock) {
        if (held.value.phase != Phase.Idle || assistant.state.value.isAnswering) return
        val before = flow
        before.cancel()
        val mine = ++turn
        reader.inFront.value = true
        held.value = VoiceState(Phase.Opening)
        flow = scope.launch {
            before.join()
            val heard = ear.hear({ show(mine, VoiceState(it)) }, { held.value.phase != Phase.Listening })
            when (heard) {
                is Heard.Words -> ask(mine, heard, hint)?.let { reader.read(it, heard.language) }
                is Heard.Nothing -> refuse(mine, heard.why)
            }
        }
    }

    override fun finish() {
        held.compareAndSet(VoiceState(Phase.Listening), VoiceState(Phase.Reading))
    }

    override fun cancel(): Unit = synchronized(lock) {
        turn++
        flow.cancel()
        held.value = VoiceState()
    }

    override fun leave(): Unit = synchronized(lock) {
        reader.inFront.value = false
        if (held.value.phase == Phase.Opening || held.value.phase == Phase.Listening) cancel()
    }

    override suspend fun setMuted(muted: Boolean): Unit = reader.setMuted(muted)

    override fun reset(): Unit = cancel()

    private fun show(mine: Int, state: VoiceState): Unit = synchronized(lock) { if (mine == turn) held.value = state }

    /** The turn it became; null when there is none. */
    private fun ask(mine: Int, heard: Heard.Words, hint: ChatHint?): UUID? = synchronized(lock) {
        if (mine != turn) return null
        val asked = assistant.ask(heard.text, hint)
        held.value = VoiceState(problem = VoiceProblem.NotHeard.takeUnless { asked })
        assistant.state.value.turns.lastOrNull()?.id.takeIf { asked }
    }

    private suspend fun refuse(mine: Int, why: VoiceProblem) {
        show(mine, VoiceState(problem = why))
        // Voice may have been turned off on the server.
        if (why is VoiceProblem.Off || why is VoiceProblem.Failed) assistant.look()
    }
}
