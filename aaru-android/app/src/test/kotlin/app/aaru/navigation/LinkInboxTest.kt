package app.aaru.navigation

import app.aaru.rules.AppLink
import app.aaru.rules.SiteLink
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkInboxTest {
    private val inbox = LinkInbox()

    @Test
    fun `a title waits until it was opened, and the newest one counts`() {
        inbox.take("aaru://title/${UUID(0, 1)}")
        inbox.take("aaru://title/${UUID(0, 2)}")
        assertEquals(AppLink.Title(UUID(0, 2)), inbox.place.value)
        inbox.placeDone()
        assertNull(inbox.place.value)
    }

    @Test
    fun `an invite is no place in the app, and opening one leaves it alone`() {
        inbox.take("https://aaruapp.com/i/Ab3dE9")
        inbox.take("aaru://sport/2052711")
        assertEquals(AppLink.Sport("2052711"), inbox.place.value)
        inbox.placeDone()
        assertEquals(SiteLink.Invite("Ab3dE9"), inbox.site.value)
        inbox.take("https://aaruapp.com/s/Xy7zQ1")
        inbox.siteDone(SiteLink.Invite("Ab3dE9"))
        assertEquals("a newer one stays", SiteLink.Share("Xy7zQ1"), inbox.site.value)
        inbox.siteDone(SiteLink.Share("Xy7zQ1"))
        assertNull(inbox.site.value)
    }

    @Test
    fun `opening the app by its icon changes nothing`() {
        inbox.take("aaru://title/${UUID(0, 1)}")
        inbox.take(null)
        inbox.take("aaru://settings/trakt")
        assertEquals(AppLink.Title(UUID(0, 1)), inbox.place.value)
    }
}
