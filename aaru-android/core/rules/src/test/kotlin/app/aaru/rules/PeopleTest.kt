package app.aaru.rules

import app.aaru.api.generated.models.SocialUser
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class PeopleTest {
    private fun user(name: String?, handle: String = "ana") = SocialUser(UUID(0, 1), handle, displayName = name)

    @Test
    fun `somebody is listed by name and handle, or by handle alone`() {
        assertEquals("Ana · @ana", user("Ana").label)
        assertEquals("@ana", user(null).label)
        assertEquals("@ana", user("  ").label)
    }

    @Test
    fun `a monogram is of the first two names, or of the handle`() {
        assertEquals("AS", user("ana sousa lima").monogram)
        assertEquals("A", user(" Ana ").monogram)
        assertEquals("R", user(null, "rui_2").monogram)
        assertEquals("😀", user("😀").monogram)
        assertEquals("?", user(null, "").monogram)
    }
}
