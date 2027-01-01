package app.aaru.data.voice

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice as EngineVoice
import app.aaru.rules.SpeechLanguage
import app.aaru.rules.SpokenText
import app.aaru.rules.SpokenVoice
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal interface ReplySpeaker {
    /** Returns when it is read, or could not be. Cancelling stops it. [language] is Whisper's word for it. */
    suspend fun speak(words: String, language: String)
}

/** The phone's own speech service, and of its voices only one that needs no network (docs/privacy.md). */
internal class DeviceReplySpeaker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val focus: SoundFocus
) : ReplySpeaker {
    override suspend fun speak(words: String, language: String) {
        val text = SpokenText.plain(words)
        if (text.isEmpty()) return
        val ready = CompletableDeferred<Int>()
        val engine = TextToSpeech(context) { ready.complete(it) }
        try {
            if (withTimeoutOrNull(PATIENCE) { ready.await() } != TextToSpeech.SUCCESS) return
            val voice = engine.voiceFor(language)
            if (voice != null && engine.setVoice(voice) == TextToSpeech.SUCCESS) engine.read(text)
        } finally {
            engine.stop()
            engine.shutdown()
            focus.giveBack()
        }
    }

    private fun TextToSpeech.voiceFor(language: String): EngineVoice? {
        // Some speech services have no list, and some fail to make one.
        val all = runCatching { voices }.getOrNull().orEmpty().filterNotNull()
        val here = Locale.getDefault()
        val picked = SpokenVoice.pick(
            all.map { it.spoken() },
            listOfNotNull(SpeechLanguage.code(language), here.language),
            here.country
        )
        return all.firstOrNull { it.name == picked?.name }
    }

    private fun EngineVoice.spoken() = SpokenVoice(
        name,
        locale.language,
        locale.country,
        isOnDevice = !isNetworkConnectionRequired &&
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty(),
        quality
    )

    private suspend fun TextToSpeech.read(text: String) {
        val parts = SpokenText.parts(text, TextToSpeech.getMaxSpeechInputLength())
        val ended = CompletableDeferred<Unit>()
        setAudioAttributes(SoundFocus.speech)
        setOnUtteranceProgressListener(Ending(parts.lastIndex.toString()) { ended.complete(Unit) })
        if (!focus.take(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) { ended.complete(Unit) }) return
        val taken = parts.withIndex().all { (at, part) ->
            speak(part, TextToSpeech.QUEUE_ADD, null, at.toString()) == TextToSpeech.SUCCESS
        }
        if (taken) ended.await()
    }

    private class Ending(private val last: String, private val onEnded: () -> Unit) : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            if (utteranceId == last) onEnded()
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) = onEnded()

        override fun onError(utteranceId: String?, errorCode: Int) = onEnded()

        @Deprecated("Called by speech services from before Android 5")
        override fun onError(utteranceId: String?) = onEnded()
    }

    private companion object {
        val PATIENCE = 10.seconds
    }
}
