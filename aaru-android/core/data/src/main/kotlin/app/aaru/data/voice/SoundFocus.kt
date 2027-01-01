package app.aaru.data.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The device's sound while Aaru listens or reads aloud: another app's pauses, or goes quiet, and comes back after. */
internal class SoundFocus @Inject constructor(@ApplicationContext context: Context) {
    private val sound = context.getSystemService(AudioManager::class.java)
    private var held: AudioFocusRequest? = null

    /** [gain] is one of `AudioManager.AUDIOFOCUS_GAIN_…`. [onLost]: a call, or another app, took the sound. */
    fun take(gain: Int, onLost: () -> Unit): Boolean {
        giveBack()
        val request = AudioFocusRequest
            .Builder(gain)
            .setAudioAttributes(speech)
            .setOnAudioFocusChangeListener(
                { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLost() },
                Handler(Looper.getMainLooper())
            ).build()
        held = request
        return sound.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun giveBack() {
        held?.let(sound::abandonAudioFocusRequest)
        held = null
    }

    companion object {
        /** Under the media volume, which the volume keys change. */
        val speech: AudioAttributes = AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
