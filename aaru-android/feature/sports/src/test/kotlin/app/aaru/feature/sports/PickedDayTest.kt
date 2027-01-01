package app.aaru.feature.sports

import java.time.LocalDate
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** The picker counts days in UTC, which are not the user's. */
class PickedDayTest {
    private val before = TimeZone.getDefault()

    @After
    fun restore() = TimeZone.setDefault(before)

    @Test
    fun `the day picked is the day shown, wherever the user is`() {
        val day = LocalDate.of(2027, 1, 1)
        for (zone in listOf("Asia/Tokyo", "America/Los_Angeles", "Pacific/Kiritimati")) {
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            assertEquals(zone, day, pickedDay(day.pickerMillis))
        }
    }
}
