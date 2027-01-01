package app.aaru.feature.discover

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.Listen
import app.aaru.api.generated.models.ListenPage
import app.aaru.api.generated.models.ListenTopItemsInner
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.listens.Listens
import app.aaru.rules.LibraryIndex
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred

private const val IN_RAINBOWS = "6e335887-60ba-38f0-95af-fae7774336bf"

/** Wednesday afternoon in Lisbon, where the clock reads as it does in UTC. */
internal val listenedNow: ZonedDateTime = ZonedDateTime.of(2026, 12, 30, 15, 0, 0, 0, ZoneId.of("Europe/Lisbon"))

internal val inRainbows = rainbows.run { copy(title = title.copy(ids = ExternalIds(musicbrainz = IN_RAINBOWS))) }
internal val listenedLibrary = LibraryIndex(listOf(inRainbows))

private fun album(musicbrainz: String) = MediaRef(MediaType.album, ids = ExternalIds(musicbrainz = musicbrainz))

internal fun listen(
    id: String,
    track: String,
    at: String,
    artist: String = "Radiohead",
    album: String? = "In Rainbows",
    ref: String? = IN_RAINBOWS
) = Listen(id, OffsetDateTime.parse(at), artist, track, album, albumRef = ref?.let(::album))

internal val nude = listen("L1", "Nude", "2026-12-30T14:05:00Z")
internal val royals = listen("L2", "Royals", "2026-12-30T09:30:00Z", "Lorde", "Pure Heroine", "other")
internal val live = listen("L3", "Reckoner (live)", "2026-12-29T22:10:00Z", album = null, ref = null)
    .copy(musicService = "youtube.com")
internal val arcade = listen("L4", "Wake Up", "2026-10-19T08:00:00Z", "Arcade Fire", "Funeral", null)
internal val older = listen("L5", "Hoppípolla", "2025-10-19T08:00:00Z", "Sigur Rós", "Takk...", null)
internal val log = listOf(nude, royals, live, arcade, older)

internal fun top(artist: String, count: Int, track: String? = null, album: String? = null, ref: String? = null) =
    ListenTopItemsInner(artist, count, minutes = count * 4, track, album, albumRef = ref?.let(::album))

internal val topArtists = listOf(top("Radiohead", 1204), top("Lorde", 87), top("Sigur Rós", 1))
internal val topAlbums =
    listOf(top("Radiohead", 310, album = "In Rainbows", ref = IN_RAINBOWS), top("Lorde", 87, album = "Pure Heroine"))

/** The page as it is once everything came. */
internal fun listened(listens: List<Listen> = log, rows: List<ListenTopItemsInner> = topArtists) = ListensState(
    RecentState(listens, next = listens.lastOrNull()?.listenedAt, loading = false),
    TopState(rows = rows, loading = false)
)

/** Notes what it was asked. An answer waits for the [gate] there was when it was asked for. */
internal class FakeListens : Listens {
    val asked = mutableListOf<String>()
    var gate = CompletableDeferred(Unit)
    var failure: CallResult.Failure? = null
    var pages: (OffsetDateTime?) -> ListenPage = { before ->
        if (before == null) ListenPage(listOf(nude, royals), royals.listenedAt) else ListenPage(listOf(royals, live))
    }

    private suspend fun <T> read(what: String, value: () -> T): CallResult<T> {
        asked += what
        val fails = failure
        gate.await()
        return fails ?: CallResult.Done(value())
    }

    override suspend fun recent(before: OffsetDateTime?) = read("recent ${before ?: "newest"}") { pages(before) }

    override suspend fun top(rank: ListenRank, span: ListenSpan) =
        read("top $rank $span") { listOf(top("$rank over $span", 1)) }
}
