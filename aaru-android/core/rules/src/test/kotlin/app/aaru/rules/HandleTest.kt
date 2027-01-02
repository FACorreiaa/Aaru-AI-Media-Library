package app.aaru.rules

import app.aaru.api.generated.models.SocialUser
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleTest {
    @Test
    fun `a handle is kept trimmed, lowercase and without its @`() =
        assertEquals("ana_1", Handle.normalized("  @Ana_1 "))

    @Test
    fun `somebody is called by their name, or by their handle`() {
        val ana = SocialUser(UUID(0, 1), "ana")
        assertEquals("@ana", ana.called)
        assertEquals("@ana", ana.copy(displayName = " ").called)
        assertEquals("Ana Sá", ana.copy(displayName = "Ana Sá ").called)
    }

    @Test
    fun `three to twenty letters, numbers or underscores`() {
        listOf("ana", "@Ana_1", "a".repeat(20)).forEach { assertTrue(it, Handle.isWellFormed(it)) }
        listOf("", "@", "an", "a".repeat(21), "ana-1", "ana b").forEach { assertFalse(it, Handle.isWellFormed(it)) }
    }
}
