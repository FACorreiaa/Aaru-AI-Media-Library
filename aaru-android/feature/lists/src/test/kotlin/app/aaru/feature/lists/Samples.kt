package app.aaru.feature.lists

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.ListRoadmap
import app.aaru.api.generated.models.ListRoadmapItem
import app.aaru.api.generated.models.ListRoadmapStep
import app.aaru.api.generated.models.ListSummary
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.ShowProgress
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.UpcomingEpisode
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

internal val now = ZonedDateTime.parse("2026-12-24T20:00:00-05:00[America/New_York]")
private val then = OffsetDateTime.parse("2026-12-20T09:00:00Z")

private fun title(id: Long, name: String, type: MediaType, year: Int, by: String? = null, on: String? = null) =
    TitleSummary(UUID(1, id), type, name, false, ExternalIds(tmdb = "$id"), year = year, byline = by, network = on)

private fun entry(title: TitleSummary, status: LibraryStatus, progress: ShowProgress? = null) =
    LibraryEntry(UUID(2, title.id.leastSignificantBits), title, status, false, then, then, false, progress = progress)

internal val severance = title(1, "Severance", MediaType.show, 2022, on = "Apple TV+")
internal val arrival = title(2, "Arrival", MediaType.movie, 2016)
internal val horses = title(3, "Slow Horses", MediaType.show, 2022, on = "Apple TV+")
internal val rainbows = title(4, "In Rainbows", MediaType.album, 2007, by = "Radiohead")
internal val wire = title(5, "The Wire", MediaType.show, 2002, on = "HBO")

internal val severanceEntry = entry(severance, LibraryStatus.inProgress, ShowProgress(3, 9, EpisodeRef(1, 4)))
internal val rainbowsEntry = entry(rainbows, LibraryStatus.finished)

internal val friday = ListDetail(
    id = UUID(8, 1),
    name = "Friday nights",
    titles = listOf(severance, arrival, horses, rainbows, wire),
    items = listOf(
        ListItem(
            severance,
            entry = severanceEntry,
            showStatus = ListItem.ShowStatus.returning,
            nextAiring = UpcomingEpisode(2, 2, OffsetDateTime.parse("2026-12-27T02:00:00Z"), airTimeKnown = true)
        ),
        ListItem(arrival),
        ListItem(horses, showStatus = ListItem.ShowStatus.returning),
        ListItem(rainbows, entry = rainbowsEntry),
        ListItem(wire, showStatus = ListItem.ShowStatus.ended)
    ),
    createdAt = then,
    updatedAt = then
)

private fun book(id: Long, name: String, year: Int) = title(id, name, MediaType.book, year, "Jonathan Hickman")

private val four = book(11, "Fantastic Four by Jonathan Hickman, Vol. 1", 2010)
private val shield = book(12, "S.H.I.E.L.D.: Architects of Forever", 2011)
private val avengers = book(13, "Avengers: Avengers World", 2013)
private val newAvengers = book(14, "New Avengers: Everything Dies", 2013)
private val ultimates = book(15, "The Ultimates, Vol. 1", 2012)

internal val hickman = ListDetail(
    id = UUID(8, 3),
    name = "Hickman’s Marvel, in order",
    titles = listOf(four, shield, avengers, newAvengers, ultimates),
    items = listOf(
        ListItem(four, entry = entry(four, LibraryStatus.finished)),
        ListItem(shield),
        ListItem(avengers),
        ListItem(newAvengers),
        ListItem(ultimates)
    ),
    createdAt = then,
    updatedAt = then,
    roadmap = ListRoadmap(
        listOf(
            ListRoadmapStep(
                "The Fantastic Four",
                listOf(ListRoadmapItem(four.id, note = "FF #570-588"), ListRoadmapItem(shield.id, optional = true)),
                note = "Where the long story begins."
            ),
            ListRoadmapStep(
                "Avengers",
                listOf(
                    ListRoadmapItem(avengers.id, note = "#1-23", pair = 1),
                    ListRoadmapItem(newAvengers.id, pair = 1)
                ),
                missing = listOf("Infinity (#1-6)", "Avengers: Time Runs Out")
            )
        )
    )
)

private fun summary(list: ListDetail) = ListSummary(list.id, list.name, list.items.size, then, then)

internal val summaries =
    listOf(summary(hickman), summary(friday), summary(bookClub), ListSummary(UUID(8, 4), "One", 1, then, then))
