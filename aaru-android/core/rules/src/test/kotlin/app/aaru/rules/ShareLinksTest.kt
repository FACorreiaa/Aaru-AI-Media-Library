package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cases of `ShareLinksTests` in aaru-core, with the same inputs. */
class ShareLinksTest {
    @Test
    fun `reads the code on Aaru's own hosts`() {
        listOf(
            "https://aaruapp.com/s/k7Q2xPa9Lm3Z",
            "https://www.aaruapp.com/s/k7Q2xPa9Lm3Z",
            "https://beta.aaruapp.com/s/k7Q2xPa9Lm3Z/",
            "https://aaruapp.com/s/k7Q2xPa9Lm3Z?add=1"
        ).forEach { assertEquals(it, "k7Q2xPa9Lm3Z", ShareLinkCode.read(it)) }
    }

    @Test
    fun `refuses anything else`() {
        listOf(
            "http://aaruapp.com/s/abc",
            "https://evil.example/s/abc",
            "https://aaruapp.com@evil.example/s/abc",
            "https://aaruapp.com/s/",
            "https://aaruapp.com/s/a/b",
            "https://aaruapp.com/i/abc",
            "https://aaruapp.com/s/ab-c",
            "https://aaruapp.com/s/" + "a".repeat(33),
            "https://aaruapp.com/s/../x",
            "mailto:s@aaruapp.com",
            "not a link",
            ""
        ).forEach { assertNull(it, ShareLinkCode.read(it)) }
    }

    @Test
    fun `adds a shared title only on the way back from sign-in, and only once`() {
        fun should(
            add: Boolean = true,
            signedIn: Boolean = true,
            isTitle: Boolean = true,
            unavailable: Boolean = false,
            already: Boolean = false
        ) = ShareAutoAdd.should(add, signedIn, isTitle, unavailable, already)
        assertTrue(should())
        assertFalse(should(add = false))
        assertFalse(should(signedIn = false))
        assertFalse(should(isTitle = false))
        assertFalse(should(unavailable = true))
        assertFalse(should(already = true))
    }

    @Test
    fun `only an unknown code says the link does not work`() {
        assertEquals(ShareLoadFailure.Missing, ShareLoadFailure.after(404, showingContent = false))
        for (status in listOf(null, 429, 500, 503)) {
            assertEquals(ShareLoadFailure.Retry, ShareLoadFailure.after(status, showingContent = false))
        }
        for (status in listOf(null, 404, 429, 500)) {
            assertEquals(ShareLoadFailure.Keep, ShareLoadFailure.after(status, showingContent = true))
        }
    }
}
