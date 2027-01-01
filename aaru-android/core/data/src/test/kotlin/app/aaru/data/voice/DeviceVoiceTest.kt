package app.aaru.data.voice

import android.Manifest.permission.RECORD_AUDIO
import android.app.Application
import android.content.Context
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice as EngineVoice
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowTextToSpeech

/** The phone's microphone and its speech service, as far as Robolectric has them. */
@RunWith(RobolectricTestRunner::class)
class DeviceVoiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val recorder = DeviceVoiceRecorder(context, SoundFocus(context))
    private val speaker = DeviceReplySpeaker(context, SoundFocus(context))

    private fun recordings() = context.cacheDir.list { _, name -> name.startsWith("aaru-question-") }.orEmpty().toList()

    @After
    fun forgetVoices() = ShadowTextToSpeech.reset()

    @Test
    fun `the microphone is asked for, and a device without one may still have the app`() {
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_CONFIGURATIONS
        val app = context.packageManager.getPackageInfo(context.packageName, flags)
        assertTrue(RECORD_AUDIO in app.requestedPermissions.orEmpty())
        val microphone = app.reqFeatures.orEmpty().single { it.name == PackageManager.FEATURE_MICROPHONE }
        assertEquals(0, microphone.flags and FeatureInfo.FLAG_REQUIRED)
    }

    @Test
    fun `it may listen once the user said yes`() {
        assertFalse(recorder.isAllowed)
        shadowOf(context as Application).grantPermissions(RECORD_AUDIO)
        assertTrue(recorder.isAllowed)
    }

    @Test
    fun `a recording is gone once it is stopped, discarded, or left by a crash`() {
        File(context.cacheDir, "aaru-question-old.m4a").writeText("half a question")
        assertTrue(recorder.start())
        assertFalse("aaru-question-old.m4a" in recordings())
        recorder.stop()
        assertEquals(emptyList<String>(), recordings())
        File(context.cacheDir, "aaru-question-older.m4a").writeText("half a question")
        recorder.discard()
        assertEquals(emptyList<String>(), recordings())
        assertNull("nothing is on", recorder.read())
        assertNull(recorder.stop())
    }

    private fun voice(name: String, locale: Locale, network: Boolean) =
        EngineVoice(name, locale, EngineVoice.QUALITY_HIGH, EngineVoice.LATENCY_NORMAL, network, emptySet())

    private fun spoken(words: String, language: String): List<String> = runBlocking {
        val reading = async(start = CoroutineStart.UNDISPATCHED) { speaker.speak(words, language) }
        val engine = ShadowTextToSpeech.getLastTextToSpeechInstance()
        shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)
        withTimeout(WAIT) {
            while (reading.isActive) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(STEP)
            }
        }
        assertTrue("the service is let go of", shadowOf(engine).isShutdown)
        shadowOf(engine).spokenTextList
    }

    @Test
    fun `a voice on the phone reads the words without their marks`() {
        ShadowTextToSpeech.addVoice(voice("away", Locale.US, network = true))
        ShadowTextToSpeech.addVoice(voice("here", Locale.US, network = false))
        assertEquals(listOf("It is Dune."), spoken("It is **Dune**.", "english"))
    }

    @Test
    fun `nothing is read when every voice needs the network`() {
        ShadowTextToSpeech.addVoice(voice("away", Locale.US, network = true))
        assertEquals(emptyList<String>(), spoken("It is Dune.", "english"))
    }

    private companion object {
        const val WAIT = 10_000L
        const val STEP = 10L
    }
}
