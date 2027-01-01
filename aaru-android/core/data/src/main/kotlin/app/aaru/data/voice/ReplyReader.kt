package app.aaru.data.voice

import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.data.assistant.Assistant
import app.aaru.data.settings.DisplaySettings
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Reads the answer to a spoken question aloud, once it is all there. Its sources are not among its words. */
internal class ReplyReader @Inject constructor(
    private val speaker: ReplySpeaker,
    private val assistant: Assistant,
    private val settings: DisplaySettings
) {
    val isMuted: Flow<Boolean> = settings.isMuted

    /** Whether the app is where the user can hear it. */
    val inFront: MutableStateFlow<Boolean> = MutableStateFlow(true)
    private val readsAloud = combine(inFront, isMuted) { inFront, muted -> inFront && !muted }

    suspend fun setMuted(muted: Boolean) = settings.setMuted(muted)

    /** Muting, or leaving the app, stops it midway. */
    suspend fun read(asked: UUID, language: String) {
        val reply = assistant.state
            .map { state -> state.turns.firstOrNull { it.id == asked }?.reply }
            .first { it?.state != ChatReply.State.Working }
        val words = reply?.takeIf { it.state != ChatReply.State.Cancelled }?.words.orEmpty()
        if (words.isBlank() || !readsAloud.first()) return
        coroutineScope {
            val reading = launch { speaker.speak(words, language) }
            val stop = launch {
                readsAloud.first { !it }
                reading.cancel()
            }
            reading.join()
            stop.cancel()
        }
    }

    private val ChatReply.words: String
        get() = text.ifBlank { (problem as? ChatProblem.Said)?.message.orEmpty() }
}
