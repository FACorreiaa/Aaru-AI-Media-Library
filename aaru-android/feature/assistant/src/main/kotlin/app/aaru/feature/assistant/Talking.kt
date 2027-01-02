package app.aaru.feature.assistant

import app.aaru.api.generated.models.ChatHint
import app.aaru.data.voice.Voice
import app.aaru.design.AskedFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The card's microphone and its mute. [card] is what the card shows now. */
internal class Talking(private val voice: Voice, private val scope: CoroutineScope, private val card: () -> CardState) {
    val level: StateFlow<Float> get() = voice.level

    /**
     * Before the phone is asked for its microphone: nothing is recorded without a yes to AI sharing (PRV-002). What is
     * said goes with the files, so it waits until they are read.
     */
    val canStart: Boolean
        get() = card().run { voice.isOn && !needsSharing && isFree && !files.isReading }

    fun listen(from: AskedFrom) {
        if (canStart) voice.listen(ChatHint(from.screen, from.title))
    }

    fun done() = voice.finish()

    /** Another chat may take this one's place, and what is said now is not for that one. */
    fun stop() = voice.cancel()

    /** The app goes out of sight. */
    fun leave() = voice.leave()

    fun mute(muted: Boolean) {
        scope.launch { voice.setMuted(muted) }
    }
}
