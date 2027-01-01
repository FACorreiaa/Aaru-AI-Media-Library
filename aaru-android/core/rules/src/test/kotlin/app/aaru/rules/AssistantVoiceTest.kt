package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The cases of `AssistantVoiceTests` in aaru-core, with the same inputs. */
class AssistantVoiceTest {
    private data class Outcome(val stop: SilenceDetector.Stop?, val time: Double, val heard: Boolean)

    /** Feeds each (dB, seconds) stretch at 0.1 s steps; the stop, and the time it came at. */
    private fun run(vararg stretches: Pair<Int, Double>): Outcome {
        val detector = SilenceDetector()
        var step = 0
        for ((power, seconds) in stretches) {
            repeat((seconds * 10).toInt()) {
                val time = step / 10.0
                detector.feed(power.toFloat(), time)?.let { return Outcome(it, time, detector.heardSpeech) }
                step++
            }
        }
        return Outcome(null, step / 10.0, detector.heardSpeech)
    }

    @Test
    fun `stops after speech and about a second and a half of quiet`() {
        val result = run(-55 to 1.0, -25 to 2.0, -55 to 10.0)
        assertEquals(SilenceDetector.Stop.Silence, result.stop)
        assertEquals(4.5, result.time, 0.1)
    }

    @Test
    fun `keeps going through a pause between words`() =
        assertNull(run(-55 to 1.0, -25 to 1.0, -55 to 1.0, -25 to 1.0).stop)

    @Test
    fun `hears someone talking from the first instant`() {
        val result = run(-20 to 2.0, -55 to 10.0)
        assertEquals(SilenceDetector.Stop.Silence, result.stop)
        assertEquals(3.5, result.time, 0.1)
    }

    @Test
    fun `nobody speaking stops without an upload`() {
        val result = run(-55 to 20.0)
        assertEquals(SilenceDetector.Stop.NoSpeech, result.stop)
        assertEquals(8.0, result.time, 0.1)
        assertFalse(result.heard)
    }

    @Test
    fun `digital silence does not become the floor`() {
        val result = run(-160 to 0.5, -55 to 20.0)
        assertEquals(SilenceDetector.Stop.NoSpeech, result.stop)
        assertFalse(result.heard)
    }

    @Test
    fun `a noisy room still stops`() =
        assertEquals(SilenceDetector.Stop.Silence, run(-30 to 1.0, -15 to 2.0, -30 to 10.0).stop)

    @Test
    fun `caps at sixty seconds`() {
        val result = run(-25 to 70.0)
        assertEquals(SilenceDetector.Stop.Cap, result.stop)
        assertEquals(60.0, result.time, 0.1)
    }

    @Test
    fun `strips markdown for speech`() {
        mapOf(
            "**Severance** is on tonight" to "Severance is on tonight",
            "*Dune* and _Arrival_" to "Dune and Arrival",
            "Try `Up Next`" to "Try Up Next",
            "# Tonight\n- Severance\n- Dune" to "Tonight\nSeverance\nDune",
            "See [Severance](https://aaruapp.com/s/x) now" to "See Severance now",
            "More at https://example.com today" to "More at today",
            "snake_case stays" to "snake_case stays",
            "é_case_é stays" to "é_case_é stays",
            "2 * 3 stays" to "2 * 3 stays"
        ).forEach { (markdown, spoken) -> assertEquals(spoken, SpokenText.plain(markdown)) }
    }

    @Test
    fun `reads the language Whisper reports`() {
        mapOf(
            "pt" to "pt",
            "PT" to "pt",
            "pt-BR" to "pt",
            "portuguese" to "pt",
            "English" to "en",
            // Languages the JDK also lists under a retired code, or not at all.
            "hebrew" to "he",
            "indonesian" to "id",
            "yiddish" to "yi",
            "hawaiian" to "haw",
            "cantonese" to "yue",
            "" to null,
            "klingonese" to null
        ).forEach { (whisper, code) -> assertEquals(whisper, code, SpeechLanguage.code(whisper)) }
    }

    @Test
    fun `a long answer is cut where a line, a sentence or a word ends`() {
        assertEquals(listOf("Short."), SpokenText.parts("Short. ", 20))
        assertEquals(
            listOf("One two. Three.", "Four five six."),
            SpokenText.parts("One two. Three. Four five six.", 20)
        )
        assertEquals(
            listOf("First line.", "The second. Is long"),
            SpokenText.parts("First line.\nThe second. Is long", 20)
        )
        assertEquals(listOf("abcdefghij", "klm"), SpokenText.parts("abcdefghijklm", 10))
        assertEquals(emptyList<String>(), SpokenText.parts(" ", 10))
    }
}
