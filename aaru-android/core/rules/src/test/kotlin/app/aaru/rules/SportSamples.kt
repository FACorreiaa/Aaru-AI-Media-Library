package app.aaru.rules

import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportSide
import app.aaru.api.generated.models.SportStandingRow
import java.time.OffsetDateTime

internal fun match(
    status: SportEventStatus = SportEventStatus.scheduled,
    score: Pair<Int, Int>? = null,
    startsAt: String? = "2026-12-19T15:00:00Z",
    progress: String? = null
) = SportEvent(
    id = "902",
    sport = "Soccer",
    name = "Arsenal vs Chelsea",
    day = "2026-12-19",
    status = status,
    isFavorite = false,
    home = SportSide("Arsenal", score = score?.first),
    away = SportSide("Chelsea", score = score?.second),
    startsAt = startsAt?.let(OffsetDateTime::parse),
    progress = progress
)

internal fun standing(rank: Int, team: String, group: String? = null, note: String? = null) =
    SportStandingRow(rank, SportSide(team), isFavorite = false, group = group, note = note)
