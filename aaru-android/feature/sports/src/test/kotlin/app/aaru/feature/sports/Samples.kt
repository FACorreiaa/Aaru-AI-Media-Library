package app.aaru.feature.sports

import app.aaru.api.generated.models.SportBout
import app.aaru.api.generated.models.SportBroadcast
import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityPage
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportFavorite
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportScheduleGroup
import app.aaru.api.generated.models.SportSide
import app.aaru.api.generated.models.SportStandingRow
import app.aaru.api.generated.models.SportStandings
import app.aaru.api.generated.models.SportStandingsList
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** A Saturday afternoon in Lisbon. */
internal val kickedOff: ZonedDateTime = ZonedDateTime.of(2026, 12, 19, 16, 10, 0, 0, ZoneId.of("Europe/Lisbon"))
internal val saturday: LocalDate = kickedOff.toLocalDate()

internal val arsenal = SportEntity(SportEntityKind.team, "133604", "Arsenal", "Soccer", true, country = "England")
internal val ufc = SportEntity(SportEntityKind.league, "4443", "UFC", "Fighting", following = true)
internal val lakers = SportEntity(
    SportEntityKind.team,
    "134867",
    "Los Angeles Lakers",
    "Basketball",
    following = false,
    country = "United States"
)
internal val saka =
    SportEntity(SportEntityKind.player, "34172575", "Bukayo Saka", "Soccer", false, teamName = "Arsenal")

private val league = Triple("4328", "English Premier League", "Soccer")

internal val derby = SportEvent(
    id = "902",
    sport = "Soccer",
    name = "Arsenal vs Chelsea",
    day = "2026-12-19",
    status = SportEventStatus.live,
    isFavorite = true,
    leagueId = league.first,
    league = league.second,
    home = SportSide("Arsenal", "133604", score = 2),
    away = SportSide("Chelsea", "133610", score = 1),
    startsAt = OffsetDateTime.parse("2026-12-19T15:00:00Z"),
    progress = "67",
    venue = "Emirates Stadium",
    round = "Round 17"
)
internal val evening = derby.copy(
    id = "903",
    name = "Brighton and Hove Albion vs Wolverhampton Wanderers",
    status = SportEventStatus.scheduled,
    isFavorite = false,
    home = SportSide("Brighton and Hove Albion", "133619"),
    away = SportSide("Wolverhampton Wanderers", "133599"),
    startsAt = OffsetDateTime.parse("2026-12-19T20:00:00Z"),
    progress = null,
    isPinned = true
)
internal val noon = derby.copy(
    id = "901",
    name = "Everton vs Leeds United",
    status = SportEventStatus.finished,
    isFavorite = false,
    home = SportSide("Everton", "133615", score = 0),
    away = SportSide("Leeds United", "133635", score = 3),
    progress = null
)
internal val putOff = evening.copy(
    id = "904",
    status = SportEventStatus.postponed,
    home = SportSide("Fulham"),
    away = null,
    isPinned = false
)
internal val away = derby.copy(
    id = "905",
    name = "Liverpool vs Arsenal",
    status = SportEventStatus.scheduled,
    home = SportSide("Liverpool", "133602"),
    away = SportSide("Arsenal", "133604"),
    startsAt = OffsetDateTime.parse("2026-12-27T17:30:00Z"),
    day = "2026-12-27",
    progress = null
)
internal val lastWeek = noon.copy(
    id = "880",
    home = SportSide("Arsenal", "133604", score = 1),
    away = SportSide("Tottenham Hotspur", "133616", score = 1),
    startsAt = OffsetDateTime.parse("2026-12-12T15:00:00Z"),
    day = "2026-12-12"
)
internal val fightNight = SportEvent(
    id = "2400",
    sport = "Fighting",
    name = "UFC Fight Night 263: Lopes vs Oliveira",
    day = "2026-12-19",
    status = SportEventStatus.finished,
    isFavorite = true,
    leagueId = "4443",
    league = "UFC",
    startsAt = OffsetDateTime.parse("2026-12-19T03:00:00Z"),
    venue = "Meta Apex"
)

internal val premier =
    SportScheduleGroup(league.second, league.third, listOf(noon, derby, evening, putOff), league.first)
internal val fights = SportScheduleGroup("UFC", "Fighting", listOf(fightNight), "4443")

internal fun schedule(vararg groups: SportScheduleGroup, pending: Boolean = false, unavailable: Boolean = false) =
    SportSchedule("2026-12-19", groups.toList(), pending, unavailable)

internal val following = SportFavorites(
    listOf(
        SportFavorite(arsenal, listOf(derby), pending = false, next = away, last = lastWeek),
        SportFavorite(ufc, emptyList(), pending = false, last = fightNight),
        SportFavorite(lakers.copy(following = true), emptyList(), pending = true)
    ),
    unavailable = false
)
internal val nobody = SportFavorites(emptyList(), unavailable = false)

private fun standing(rank: Int, name: String, numbers: List<Int>, form: String, note: String? = null) =
    SportStandingRow(
        rank = rank,
        team = SportSide(name),
        isFavorite = name == "Arsenal",
        played = numbers[0],
        won = numbers[1],
        drawn = numbers[2],
        lost = numbers[3],
        goalDifference = numbers[4],
        points = numbers[5],
        form = form,
        note = note
    )

private const val EUROPE = "Promotion - Champions League"
internal val table = SportStandings(
    "4328",
    listOf(
        standing(1, "Arsenal", listOf(16, 11, 3, 2, 21, 36), "WWDLWW", EUROPE),
        standing(2, "Manchester City", listOf(16, 11, 1, 4, 22, 34), "WWWWL", EUROPE),
        standing(3, "Brighton and Hove Albion", listOf(16, 7, 5, 4, 0, 26), "DLWDW"),
        standing(20, "Wolverhampton Wanderers", listOf(16, 0, 2, 14, -25, 2), "LLLLL", "Relegation - Championship")
    ),
    pending = false,
    unavailable = false,
    league = league.second,
    sport = league.third,
    season = "2026-2027"
)
internal val conferences = SportStandings(
    "4387",
    listOf(
        standing(1, "Detroit Pistons", listOf(26, 21, 0, 5, 0, 0), "WWLWW").copy(group = "Eastern Conference"),
        standing(1, "Oklahoma City Thunder", listOf(26, 24, 0, 2, 0, 0), "WWWWL").copy(group = "Western Conference")
    ).map { it.copy(drawn = null, goalDifference = null, points = null) },
    pending = false,
    unavailable = false,
    league = "NBA",
    sport = "Basketball",
    season = "2026-2027"
)
internal val tables = SportStandingsList(
    listOf(table, conferences, SportStandings("4443", emptyList(), false, false, league = "UFC", sport = "Fighting")),
    pending = false,
    unavailable = false
)

internal val derbyDetail = SportEventDetail(
    derby,
    inYourCountry = listOf(SportBroadcast("Sport TV 1", "Portugal"), SportBroadcast("DAZN 1 Portugal", "Portugal")),
    elsewhere = listOf(
        SportBroadcast("Sky Sports Main Event", "United Kingdom"),
        SportBroadcast("Peacock", "United States"),
        SportBroadcast("A channel", null)
    ),
    watchCountryCode = "PT"
)
internal val cardDetail = SportEventDetail(
    fightNight,
    emptyList(),
    emptyList(),
    bouts = listOf(
        SportBout(
            "Diego Lopes",
            "Charles Oliveira",
            SportBout.Outcome.win,
            "Main card",
            "Featherweight",
            "KO",
            1,
            "0:58"
        ),
        SportBout("Chase Hooper", "Alexander Hernandez", SportBout.Outcome.draw, "Main card", "Lightweight"),
        SportBout("Yannis Ghemmouri", "Kody Steele", SportBout.Outcome.noContest, "Preliminary card")
    )
)
internal val arsenalPage = SportEntityPage(
    arsenal,
    live = listOf(derby),
    next = listOf(away),
    previous = listOf(lastWeek),
    pending = false,
    unavailable = false
)

internal fun <T : Any> came(value: T) = Answer(value, loading = false)

internal fun sportsState(
    shown: SportSchedule = schedule(premier, fights),
    follows: SportFavorites = following,
    view: SportsView = SportsView.Favorites,
    day: LocalDate = saturday
) = SportsState(
    now = kickedOff,
    place = SportsPlace(view, day, jumps = if (day == saturday) 0 else 1),
    days = mapOf(DayAsked(day, view == SportsView.All) to came(shown)),
    follows = came(follows),
    tables = came(tables),
    picks = listOf(ufc.copy(following = false), lakers)
)
