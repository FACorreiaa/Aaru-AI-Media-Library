package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteLinkTest {
    @Test
    fun `an invite and a share are told apart by their path`() {
        assertEquals(SiteLink.Invite("Ab3dE9"), SiteLink.of("https://aaruapp.com/i/Ab3dE9"))
        assertEquals(SiteLink.Share("Ab3dE9"), SiteLink.of("https://beta.aaruapp.com/s/Ab3dE9"))
    }

    @Test
    fun `no address saves a title by itself`() =
        assertEquals(SiteLink.Share("Ab3dE9", add = false), SiteLink.of("https://aaruapp.com/s/Ab3dE9?add=true"))

    @Test
    fun `anything else is nothing`() {
        listOf("", "aaru://title/1", "https://aaruapp.com/r/Ab3dE9", "https://example.org/i/Ab3dE9").forEach {
            assertNull(it, SiteLink.of(it))
        }
    }
}
