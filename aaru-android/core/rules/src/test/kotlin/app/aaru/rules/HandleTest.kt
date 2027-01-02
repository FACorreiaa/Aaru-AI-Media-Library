package app.aaru.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleTest {
    @Test
    fun `a handle is kept trimmed, lowercase and without its @`() =
        assertEquals("ana_1", Handle.normalized("  @Ana_1 "))

    @Test
    fun `three to twenty letters, numbers or underscores`() {
        listOf("ana", "@Ana_1", "a".repeat(20)).forEach { assertTrue(it, Handle.isWellFormed(it)) }
        listOf("", "@", "an", "a".repeat(21), "ana-1", "ana b").forEach { assertFalse(it, Handle.isWellFormed(it)) }
    }
}
