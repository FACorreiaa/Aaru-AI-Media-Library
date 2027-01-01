package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldLane
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.api.generated.models.WorldState
import app.aaru.api.generated.models.WorldSummary
import app.aaru.api.generated.models.WorldTitle

/** One story universe across every kind (GRAPH-007): the server picks and places every title, and nothing here adds one. */
public val WorldLaneKind.kind: MediaKind?
    get() = when (this) {
        WorldLaneKind.book -> MediaKind.Book
        WorldLaneKind.manga -> MediaKind.Manga
        WorldLaneKind.film -> MediaKind.Film
        WorldLaneKind.show -> MediaKind.Show
        WorldLaneKind.anime -> MediaKind.Anime
        WorldLaneKind.album -> MediaKind.Music
        WorldLaneKind.unknown -> null
    }

/** Whether there is a map to draw: a World that is built, of two titles or more. */
public val World.isReady: Boolean get() = state == WorldState.ready && total >= 2 && lanes.isNotEmpty()

/** How many titles the user does not have: what "Add the rest" would plan. */
public val World.missing: Int get() = lanes.sumOf { lane -> lane.titles.count { it.libraryItemId == null } }

public val WorldLane.finished: Int get() = titles.count { it.isFinished }

public val WorldTitle.isFinished: Boolean get() = status == LibraryStatus.finished

/** The year it came out, when the catalog knows. */
public val WorldTitle.year: String? get() = releaseDate?.take(YEAR_DIGITS) ?: ref.year?.toString()

/** The title as a search would give it, for its page in the catalog. Its [lane] says whether it is anime. */
public fun WorldTitle.hit(lane: WorldLaneKind): CatalogHit = CatalogHit(
    type = ref.type,
    title = ref.title.orEmpty(),
    isAnime = lane == WorldLaneKind.anime,
    ids = ref.ids ?: ExternalIds(),
    year = ref.year,
    posterUrl = posterUrl,
    releaseDate = releaseDate,
    libraryItemId = libraryItemId?.toString()
)

/** How far through a World the user is, from 0 to 1. */
public fun worldShare(finished: Int, total: Int): Float =
    if (total > 0) (finished.toFloat() / total).coerceIn(0f, 1f) else 0f

/**
 * The World without what was added after this app was built, which has no name and no page here. Its count stays the
 * server's: those titles are still part of the story.
 */
public fun World.known(): World {
    val lanes = lanes
        .filter { it.kind != WorldLaneKind.unknown }
        .map { lane -> lane.copy(titles = lane.titles.filter { it.ref.type != MediaType.unknown }) }
        .filter { it.titles.isNotEmpty() }
    val keys = lanes.flatMapTo(mutableSetOf()) { lane -> lane.titles.map { it.key } }
    return copy(
        kinds = lanes.map { it.kind },
        lanes = lanes,
        links = links.filter { it.from in keys && it.to in keys }
    )
}

public fun WorldSummary.known(): WorldSummary = copy(kinds = kinds.filter { it != WorldLaneKind.unknown })

private const val YEAR_DIGITS = 4
