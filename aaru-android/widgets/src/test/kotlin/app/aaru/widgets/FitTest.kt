package app.aaru.widgets

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rows are left out before any is cut in half. */
class FitTest {
    private fun upNext(height: Int, scale: Float) = UpNextFit.of(height.dp, scale).let { it.rows to it.detailed }

    @Test
    fun `one row at least, five with their details at most`() {
        assertEquals(1 to false, upNext(80, 1f))
        assertEquals(2 to false, upNext(150, 1f))
        assertEquals(3 to false, upNext(200, 1f))
        assertEquals(5 to true, upNext(340, 1f))
        assertEquals(5 to true, upNext(700, 1f))
    }

    @Test
    fun `larger text means fewer rows`() {
        assertEquals(1 to false, upNext(150, 2f))
        assertTrue(UpNextFit.of(340.dp, 2f).rows < UpNextFit.of(340.dp, 1f).rows)
        assertEquals(3, WeekFit.perDay(340.dp, 1f))
        assertEquals(1, WeekFit.perDay(340.dp, 2f))
        assertEquals("one at least", 1, WeekFit.perDay(100.dp, 2f))
    }

    @Test
    fun `a narrow day leaves the season out, never the end of the number`() {
        assertEquals("S2E8, not S1E28", 4, WeekFit.letters(276.dp, 1f))
        assertEquals("S1E28", 5, WeekFit.letters(330.dp, 1f))
        assertEquals("E6", 2, WeekFit.letters(330.dp, 2f))
        assertTrue(WeekFit.letters(800.dp, 1f) > 8)
    }

    @Test
    fun `the countdown gives up its heading, then the title's second line`() {
        assertEquals(CountdownFit(2, heading = true), CountdownFit.of(150.dp, 1f))
        assertEquals(CountdownFit(2, heading = false), CountdownFit.of(120.dp, 1f))
        assertEquals(CountdownFit(1, heading = false), CountdownFit.of(150.dp, 2f))
    }
}
