package app.aaru.feature.settings

import app.aaru.api.generated.models.Action
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

internal val now: Instant = Instant.parse("2026-12-24T12:00:00Z")

internal fun action(number: Long, kind: String, summary: String, ago: Duration, items: Int = 1) = Action(
    id = UUID(0, number),
    actor = Action.Actor.user,
    kind = kind,
    summary = summary,
    itemIds = List(items) { UUID(number, it.toLong()) },
    createdAt = now.minus(ago).atOffset(ZoneOffset.UTC)
)

internal val removed = action(1, "remove", "Removed Arrival", Duration.ofSeconds(20))
internal val imported = action(5, "import", "Imported 412 titles from Trakt", Duration.ofDays(3), items = 412)

/** One of each kind of maker and of write. */
internal val actions = listOf(
    removed,
    action(2, "undo", "Undid: Added Inception to Plan to watch", Duration.ofMinutes(5)),
    action(3, "add", "Added Inception to Plan to watch", Duration.ofMinutes(6))
        .copy(undoneAt = now.minusSeconds(300).atOffset(ZoneOffset.UTC)),
    action(4, "episode", "Marked S01E03 of Severance watched", Duration.ofHours(2))
        .copy(actor = Action.Actor.externalAgent, agentName = "Claude"),
    imported,
    action(6, "plan", "Moved 6 shows to On hold", Duration.ofDays(4), items = 6).copy(actor = Action.Actor.agent),
    action(7, "list", "Added Dune to Desert books", Duration.ofDays(20)),
    action(8, "something_new", "Changed something", Duration.ofDays(400))
        .copy(actor = Action.Actor.externalAgent)
)
