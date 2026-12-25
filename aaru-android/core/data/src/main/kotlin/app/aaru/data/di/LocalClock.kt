package app.aaru.data.di

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** The time where the user is now. Java's own clock keeps the zone it was made in, through any journey. */
internal object LocalClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()

    override fun withZone(zone: ZoneId): Clock = system(zone)

    override fun instant(): Instant = Instant.now()

    override fun millis(): Long = System.currentTimeMillis()
}
