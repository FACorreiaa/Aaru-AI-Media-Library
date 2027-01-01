package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLevelTest {
    @Test
    fun `a peak is read as the average the detector counts in`() {
        assertEquals(-11f, VoiceLevel.power(32_767), 0.01f)
        assertEquals(-31f, VoiceLevel.power(3277), 0.01f)
    }

    @Test
    fun `next to nothing counts as no sound, so it is never taken for the room`() {
        assertEquals(-160f, VoiceLevel.power(0))
        assertTrue(VoiceLevel.power(3) <= -90f)
        assertTrue(VoiceLevel.power(150) > -90f)
    }

    @Test
    fun `the meter is empty from -50 dB down, and never leaves its ends`() {
        assertEquals(listOf(0f, 0f, 0.5f, 1f, 1f), listOf(-160f, -50f, -25f, 0f, 3f).map(VoiceLevel::meter))
    }

    @Test
    fun `a question in a quiet room ends by itself, and a quiet room alone is nobody`() {
        fun run(vararg stretches: Pair<Int, Int>): SilenceDetector.Stop? {
            val detector = SilenceDetector()
            val samples = stretches.flatMap { (amplitude, tenths) -> List(tenths) { amplitude } }
            return samples.withIndex().firstNotNullOfOrNull { (at, heard) ->
                detector.feed(VoiceLevel.power(heard), at / 10.0)
            }
        }
        // MediaRecorder's first look is always 0.
        assertEquals(SilenceDetector.Stop.Silence, run(0 to 1, 150 to 5, 9000 to 20, 150 to 40))
        assertEquals(SilenceDetector.Stop.NoSpeech, run(0 to 1, 150 to 100))
        assertTrue("a fan is not a voice", run(0 to 1, 2500 to 100) == SilenceDetector.Stop.NoSpeech)
    }
}
