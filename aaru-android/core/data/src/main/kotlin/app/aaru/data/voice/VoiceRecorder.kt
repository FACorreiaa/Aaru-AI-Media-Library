package app.aaru.data.voice

/** One look at the microphone: how loud it is in dBFS, and how long it has been on. */
internal data class VoiceReading(val power: Float, val seconds: Double)

internal class VoiceRecording(val audio: ByteArray, val seconds: Double)

/** Records one question at a time. Not safe to share between threads, and its file never outlives it. */
internal interface VoiceRecorder {
    /** Whether the device has a microphone at all. */
    val exists: Boolean

    val isAllowed: Boolean

    /** False when the microphone could not be had. */
    fun start(): Boolean

    /** Null once something else took the microphone, such as a call. */
    fun read(): VoiceReading?

    /** What was recorded, or null when that is next to nothing. The file is deleted either way. */
    fun stop(): VoiceRecording?

    /** Stops without an answer, and deletes the file, also one a crash left behind. */
    fun discard()
}
