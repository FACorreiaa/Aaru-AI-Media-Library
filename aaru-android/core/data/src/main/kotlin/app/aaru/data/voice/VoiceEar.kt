package app.aaru.data.voice

import app.aaru.data.voice.VoiceState.Phase
import app.aaru.rules.SilenceDetector
import app.aaru.rules.VoiceLevel
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hears one question out. However that ends, the microphone is free and its recording deleted. */
internal class VoiceEar @Inject constructor(private val recorder: VoiceRecorder, private val transcripts: Transcripts) {
    private val loudness = MutableStateFlow(0f)
    val level: StateFlow<Float> = loudness.asStateFlow()
    val exists: Boolean get() = recorder.exists

    /** Deletes what a crash left behind. */
    fun forget() = recorder.discard()

    /** [onPhase] says how far it is, and [isDone] whether the user has said they are. */
    suspend fun hear(onPhase: (Phase) -> Unit, isDone: () -> Boolean): Heard {
        if (!recorder.isAllowed) return Heard.Nothing(VoiceProblem.NotAllowed)
        var isOpen = false
        val recording = try {
            isOpen = recorder.start()
            if (isOpen) record(onPhase, isDone) else null
        } finally {
            recorder.discard()
            loudness.value = 0f
        }
        val none = Heard.Nothing(if (isOpen) VoiceProblem.NotHeard else VoiceProblem.NoMicrophone)
        return recording?.let { transcripts.of(it) } ?: none
    }

    private suspend fun record(onPhase: (Phase) -> Unit, isDone: () -> Boolean): VoiceRecording? {
        onPhase(Phase.Listening)
        val heardSome = untilQuiet(isDone)
        onPhase(Phase.Reading)
        return if (heardSome) recorder.stop() else null
    }

    /** False when nobody spoke, or something took the microphone: half a question is not sent. */
    private suspend fun untilQuiet(isDone: () -> Boolean): Boolean {
        val detector = SilenceDetector()
        var ended: SilenceDetector.Stop? = null
        while (ended == null && !isDone()) {
            val reading = recorder.read()
            if (reading == null) {
                ended = SilenceDetector.Stop.NoSpeech
            } else {
                loudness.value = VoiceLevel.meter(reading.power)
                if (reading.seconds >= SETTLING) ended = detector.feed(reading.power, reading.seconds)
                delay(STEP)
            }
        }
        return ended != SilenceDetector.Stop.NoSpeech
    }

    private companion object {
        val STEP = 100.milliseconds

        /** In seconds. A microphone may be nearly silent as it opens, and next to that any room sounds like a voice. */
        const val SETTLING = 0.3
    }
}
