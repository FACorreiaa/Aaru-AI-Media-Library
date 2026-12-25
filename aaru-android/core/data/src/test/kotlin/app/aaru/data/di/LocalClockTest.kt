package app.aaru.data.di

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalClockTest {
    private val before = TimeZone.getDefault()

    @After
    fun back() = TimeZone.setDefault(before)

    @Test
    fun `it follows the device to another zone`() {
        val clock = LibraryModule.clock()
        for (zone in listOf("America/New_York", "Asia/Tokyo")) {
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            assertEquals(ZoneId.of(zone), ZonedDateTime.now(clock).zone)
        }
    }
}
