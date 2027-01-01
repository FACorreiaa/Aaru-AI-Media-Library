package app.aaru.rules

import app.aaru.rules.Marked.Look
import org.junit.Assert.assertEquals
import org.junit.Test

class InlineMarksTest {
    @Test
    fun `bold, italic and code are told apart, and lines stay`() = assertEquals(
        listOf(
            Marked("Start with "),
            Marked("Dune", Look.Bold),
            Marked(".\nThen "),
            Marked("Dune Messiah", Look.Italic),
            Marked(" or "),
            Marked("dune:3", Look.Code),
            Marked("!")
        ),
        InlineMarks.read("Start with **Dune**.\nThen *Dune Messiah* or `dune:3`!")
    )

    @Test
    fun `a mark without its other half is shown as it is`() {
        listOf("Start with **Dun", "3 * 4 * 5", "* one\n* two", "****", "a*b*c", "`", "").forEach {
            assertEquals(listOfNotNull(Marked(it).takeIf { it.text.isNotEmpty() }), InlineMarks.read(it))
        }
    }

    @Test
    fun `words in any script can be marked`() =
        assertEquals(listOf(Marked("進撃の巨人", Look.Bold), Marked("を見る")), InlineMarks.read("**進撃の巨人**を見る"))
}
