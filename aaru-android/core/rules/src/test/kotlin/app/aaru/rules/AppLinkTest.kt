package app.aaru.rules

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLinkTest {
    private val item = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e")

    @Test
    fun `a title's link reads back`() {
        assertEquals(AppLink.Title(item), AppLink.of("aaru://title/$item"))
        assertEquals(
            "the iPhone writes capitals",
            AppLink.Title(item),
            AppLink.of("aaru://title/${"$item".uppercase()}")
        )
        assertEquals("aaru://title/$item", AppLink.Title(item).uri)
    }

    @Test
    fun `a match's link reads back`() {
        assertEquals(AppLink.Sport("2052711"), AppLink.of("aaru://sport/2052711"))
        assertEquals("aaru://sport/2052711", AppLink.Sport("2052711").uri)
    }

    @Test
    fun `anything else is nothing`() {
        listOf(
            "",
            "aaru://title/",
            "aaru://title/1-1-1-1-1",
            "aaru://title/$item/more",
            "aaru://title/$item?x=1",
            "aaru://sport/",
            "aaru://sport/2052711/more",
            "aaru://sport/${"1".repeat(65)}",
            "aaru://calendar",
            "https://aaruapp.com/title/$item"
        ).forEach { assertNull(it, AppLink.of(it)) }
    }
}
