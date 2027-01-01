package app.aaru.data.voice

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import app.aaru.data.assistant.Asked
import app.aaru.data.assistant.Assistant
import app.aaru.data.assistant.AssistantState
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import app.aaru.data.settings.DisplaySettings
import app.aaru.data.settings.RowsSetting
import app.aaru.rules.CalendarLook
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** All that happened, in order: the microphone and the speaker write in one list. */
internal typealias Diary = CopyOnWriteArrayList<String>

/** Hears [readings] and then the last one for as long as it is asked. */
internal class FakeRecorder(private val did: Diary) : VoiceRecorder {
    override var exists = true
    override var isAllowed = true
    var starts = true
    var readings: List<VoiceReading?> = emptyList()
    var recording: VoiceRecording? = VoiceRecording(byteArrayOf(1, 2, 3), 2.5)
    private var at = 0

    override fun start(): Boolean {
        did += "start"
        at = 0
        return starts
    }

    override fun read(): VoiceReading? = readings[at.coerceAtMost(readings.lastIndex)].also { at++ }

    override fun stop(): VoiceRecording? {
        did += "stop"
        return recording
    }

    override fun discard() {
        did += "discard"
    }

    companion object {
        /** Somebody talks, and then does not. */
        val question = listOf(VoiceReading(-60f, 0.0), VoiceReading(-20f, 1.0), VoiceReading(-60f, 2.0)) +
            VoiceReading(-60f, 4.0)

        /** Somebody talks on and on. */
        val speech = listOf(VoiceReading(-60f, 0.0), VoiceReading(-20f, 1.0))
        val nobody = listOf(VoiceReading(-60f, 0.0), VoiceReading(-60f, 9.0))
    }
}

/** Reads until it is stopped when [isLong]. */
internal class FakeSpeaker(private val did: Diary) : ReplySpeaker {
    var isLong = false
    val spoken = Channel<String>(Channel.UNLIMITED)

    override suspend fun speak(words: String, language: String) {
        did += "speak"
        spoken.send("$language: $words")
        try {
            if (isLong) awaitCancellation()
        } finally {
            did += "silent"
        }
    }
}

internal class AskedAssistant : Assistant {
    val asked = Channel<Pair<String, ChatHint?>>(Channel.UNLIMITED)
    val looks = Channel<Unit>(Channel.UNLIMITED)
    override val state = MutableStateFlow(AssistantState(isOn = true, hasVoice = true))

    fun replies(reply: ChatReply) = state.update { it.copy(turns = it.turns.map { turn -> turn.copy(reply = reply) }) }

    override suspend fun look() = looks.send(Unit)

    override fun ask(question: String, hint: ChatHint?): Boolean {
        if (question.isBlank()) return false
        state.update { it.copy(turns = it.turns + Asked(UUID.randomUUID(), question)) }
        return asked.trySend(question to hint).isSuccess
    }

    override fun open() = error("not by voice")

    override fun close() = error("not by voice")

    override fun startOver() = error("not by voice")

    override suspend fun answer(plan: UUID, approved: Boolean): CallResult<AgentPlan> = error("not by voice")

    override suspend fun undo(action: UUID): CallResult<Unit> = error("not by voice")
}

internal class MuteSetting : DisplaySettings {
    override val isMuted = MutableStateFlow(false)

    override suspend fun setMuted(muted: Boolean) {
        isMuted.value = muted
    }

    override fun showsRows(on: RowsSetting): Flow<Boolean?> = error("not by voice")

    override suspend fun setShowsRows(on: RowsSetting, rows: Boolean) = error("not by voice")

    override val calendar: Flow<CalendarLook> get() = error("not by voice")

    override suspend fun setCalendar(change: (CalendarLook) -> CalendarLook) = error("not by voice")
}

internal class RefusedSharing : AiSharing {
    @Volatile
    var refusals = 0
    override val standing = MutableStateFlow(Standing(sharing = AISharing.State.allowed))

    override suspend fun look(): CallResult<Unit> = error("not by voice")

    override suspend fun answer(allowed: Boolean): CallResult<Unit> = error("not by voice")

    override fun refused() {
        refusals++
    }
}
