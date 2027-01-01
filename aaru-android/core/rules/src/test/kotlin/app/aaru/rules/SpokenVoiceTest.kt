package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenVoiceTest {
    private fun voice(name: String, language: String, region: String, isOnDevice: Boolean = true, quality: Int = 300) =
        SpokenVoice(name, language, region, isOnDevice, quality)

    private fun pick(voices: List<SpokenVoice>, vararg languages: String, region: String = "US") =
        SpokenVoice.pick(voices, languages.toList(), region)?.name

    @Test
    fun `a voice that needs the network is never picked, however good`() {
        val away = voice("away", "en", "US", isOnDevice = false, quality = 500)
        assertNull(pick(listOf(away), "en"))
        assertEquals("here", pick(listOf(away, voice("here", "en", "GB", quality = 100)), "en"))
    }

    @Test
    fun `the language spoken comes first, and then the phone's own`() {
        val voices = listOf(voice("english", "en", "US"), voice("portuguese", "pt", "PT"))
        assertEquals("portuguese", pick(voices, "pt", "en"))
        assertEquals("english", pick(voices, "ja", "en"))
        assertNull(pick(voices, "ja"))
    }

    @Test
    fun `the phone's region counts before how good the voice is`() {
        val voices = listOf(voice("brazil", "pt", "BR", quality = 500), voice("portugal", "pt", "PT", quality = 200))
        assertEquals("portugal", pick(voices, "pt", region = "PT"))
        assertEquals("brazil", pick(voices, "pt", region = "US"))
    }

    @Test
    fun `codes of three letters are the same language and region`() {
        val voices = listOf(voice("british", "eng", "GBR", quality = 500), voice("american", "eng", "USA"))
        assertEquals("american", pick(voices, "en", region = "US"))
        assertEquals("old code", pick(listOf(voice("old code", "iw", "IL")), "he"))
    }
}
