package app.aaru.navigation

import app.aaru.rules.AppLink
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
        assertEquals(AppLink.Title(UUID(0, 2)), inbox.waiting.value)
        inbox.done()
        assertNull(inbox.waiting.value)
    }

    @Test
    fun `opening the app by its icon changes nothing`() {
        inbox.take("aaru://title/${UUID(0, 1)}")
        inbox.take(null)
        inbox.take("aaru://settings/trakt")
        assertEquals(AppLink.Title(UUID(0, 1)), inbox.waiting.value)
    }
}
