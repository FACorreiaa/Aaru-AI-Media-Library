package app.aaru.data.voice

import android.Manifest.permission.RECORD_AUDIO
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import app.aaru.rules.VoiceLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** AAC in an m4a, 16 kHz and mono, as the iPhone records it. */
internal class DeviceVoiceRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val focus: SoundFocus
) : VoiceRecorder {
    private class Tape(val recorder: MediaRecorder, val file: File) {
        var began: TimeMark = TimeSource.Monotonic.markNow()
        val seconds: Double get() = began.elapsedNow().toDouble(DurationUnit.SECONDS)
    }

    private var tape: Tape? = null

    @Volatile
    private var isInterrupted = false

    override val exists: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    override val isAllowed: Boolean
        get() = ContextCompat.checkSelfPermission(context, RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun start(): Boolean {
        discard()
        isInterrupted = false
        if (!focus.take(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE) { isInterrupted = true }) return false
        val now = Tape(recorder(), File(context.cacheDir, "$PREFIX${UUID.randomUUID()}.m4a"))
        tape = now
        // Another app may hold the microphone, and each step says so by throwing.
        return runCatching {
            now.recorder.run {
                setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(SAMPLES_A_SECOND)
                setAudioEncodingBitRate(BITS_A_SECOND)
                setOutputFile(now.file)
                prepare()
                start()
            }
            now.began = TimeSource.Monotonic.markNow()
        }.onFailure { discard() }.isSuccess
    }

    override fun read(): VoiceReading? = tape?.takeUnless { isInterrupted }?.let { now ->
        runCatching { VoiceReading(VoiceLevel.power(now.recorder.maxAmplitude), now.seconds) }.getOrNull()
    }

    override fun stop(): VoiceRecording? {
        val now = tape ?: return null
        val seconds = now.seconds.coerceAtMost(LONGEST)
        // Stopping throws when nothing was recorded.
        val audio = runCatching {
            now.recorder.stop()
            now.file.readBytes()
        }.getOrNull()
        discard()
        return audio?.takeIf { it.isNotEmpty() && seconds >= SHORTEST }?.let { VoiceRecording(it, seconds) }
    }

    override fun discard() {
        tape?.recorder?.release()
        tape = null
        context.cacheDir.listFiles { file -> file.name.startsWith(PREFIX) }?.forEach(File::delete)
        focus.giveBack()
    }

    private fun recorder(): MediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
    }

    private companion object {
        const val PREFIX = "aaru-question-"
        const val SAMPLES_A_SECOND = 16_000
        const val BITS_A_SECOND = 32_000

        /** In seconds. The server refuses more. */
        const val LONGEST = 60.0
        const val SHORTEST = 0.3
    }
}
