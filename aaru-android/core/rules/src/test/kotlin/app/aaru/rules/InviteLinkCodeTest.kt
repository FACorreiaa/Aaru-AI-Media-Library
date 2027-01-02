package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteLinkCodeTest {
    @Test
    fun `an invite on Aaru's hosts is read, whatever follows its code`() {
        listOf("aaruapp.com", "www.aaruapp.com", "beta.aaruapp.com").forEach {
            assertEquals(it, "Ab3dE9", InviteLinkCode.read("https://$it/i/Ab3dE9"))
        }
        assertEquals("Ab3dE9", InviteLinkCode.read("https://aaruapp.com/i/Ab3dE9?utm=x#top"))
    }

    @Test
    fun `anything else is not an invite`() {
        listOf(
            "http://aaruapp.com/i/Ab3dE9",
            "https://aaruapp.com.example.org/i/Ab3dE9",
            "https://example.org/i/Ab3dE9",
            "https://aaruapp.com/s/Ab3dE9",
            "https://aaruapp.com/i",
            "https://aaruapp.com/i/Ab3dE9/extra",
            "https://aaruapp.com/i/has-dash",
            "https://aaruapp.com/i/abcdefghijklmnopqrstuvwxyz0123456",
            "aaru://i/Ab3dE9",
            "not a link"
        ).forEach { assertNull(it, InviteLinkCode.read(it)) }
    }
}
