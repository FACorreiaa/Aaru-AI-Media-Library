package app.aaru.feature.sports

import java.time.ZonedDateTime

/** What an event's row is read against. [showsDay]: the list is not of one day. */
internal data class RowLook(val now: ZonedDateTime, val showsDay: Boolean = false)
