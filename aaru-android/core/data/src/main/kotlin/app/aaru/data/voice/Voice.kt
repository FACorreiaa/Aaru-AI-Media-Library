package app.aaru.data.voice

import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Why a spoken question was not asked. The app words them. */
public sealed interface VoiceProblem {
    /** The user has not allowed the microphone. */
    public data object NotAllowed : VoiceProblem

    public data object NoMicrophone : VoiceProblem

    public data object NotHeard : VoiceProblem

    public data object TooLong : VoiceProblem

    public data object TooMany : VoiceProblem

    /** The server has no voice right now. */
    public data object Off : VoiceProblem

    public data class Failed(val why: CallResult.Failure) : VoiceProblem
}

/** Where a spoken question is. [problem] stays until the next question, or until the card closes. */
public data class VoiceState(val phase: Phase = Phase.Idle, val problem: VoiceProblem? = null) {
    /** [Opening]: the microphone is about to start. [Reading]: the recording is being turned into words. */
    public enum class Phase { Idle, Opening, Listening, Reading }
}

/**
 * Talking to Aaru (ASK-009; iOS: `AssistantModel`, `VoiceRecorder` and `ReplySpeaker`): one question is heard,
 * turned into words, asked, and its answer read aloud. Typed questions are never read aloud.
 */
public interface Voice {
    public val state: StateFlow<VoiceState>

    /** How loud the microphone hears, from 0 to 1. */
    public val level: StateFlow<Float>

    /** Whether answers stay silent on this device. Turning it on stops one that is being read. */
    public val isMuted: Flow<Boolean>

    public val hasMicrophone: Boolean

    /** Listens until the user has stopped talking. Nothing when Aaru is listening or answering already. */
    public fun listen(hint: ChatHint? = null)

    /** The user says they are done: what was heard is sent. */
    public fun finish()

    /** The card closes, or a question is typed: a recording is deleted, and reading aloud stops. */
    public fun cancel()

    /** The app is no longer in front: the microphone is let go, and nothing is read aloud. */
    public fun leave()

    public suspend fun setMuted(muted: Boolean)
}
