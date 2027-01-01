package app.aaru.feature.title

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationEdge
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldLane
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.api.generated.models.WorldState
import app.aaru.api.generated.models.WorldSummary
import app.aaru.api.generated.models.WorldTitle
import app.aaru.data.CallResult
import app.aaru.data.worlds.Worlds
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred

private fun part(key: String, name: String, year: Int, type: MediaType, status: LibraryStatus? = null) = WorldTitle(
    key,
    MediaRef(type, ids = ExternalIds(tmdb = key), title = name, year = year),
    side = false,
    next = false,
    libraryItemId = status?.let { UUID(1, key.last().digitToInt().toLong()) },
    status = status
)

/** The same World as in the iPhone app's `WorldMapTests`: both first parts finished, the second film being watched. */
internal val duneWorld = World(
    state = WorldState.ready,
    total = 5,
    finished = 2,
    kinds = listOf(WorldLaneKind.book, WorldLaneKind.film, WorldLaneKind.show),
    lanes = listOf(
        WorldLane(
            WorldLaneKind.book,
            listOf(
                part("b1", "Dune", 1965, MediaType.book, LibraryStatus.finished),
                part("b2", "Dune Messiah", 1969, MediaType.book).copy(next = true)
            )
        ),
        WorldLane(
            WorldLaneKind.film,
            listOf(
                part("f1", "Dune: Part One", 2021, MediaType.movie, LibraryStatus.finished),
                part("f2", "Dune: Part Two", 2024, MediaType.movie, LibraryStatus.inProgress)
            )
        ),
        WorldLane(WorldLaneKind.show, listOf(part("s1", "Dune: Prophecy", 2024, MediaType.show).copy(side = true)))
    ),
    links = listOf(
        RelationEdge("b1", "b2", Relation.sequel),
        RelationEdge("b1", "f1", Relation.adaptation),
        RelationEdge("f1", "f2", Relation.sequel),
        RelationEdge("s1", "f1", Relation.spinOff)
    ),
    truncated = false,
    partial = false,
    id = UUID(1, 0),
    name = "Dune",
    startHere = "f2",
    anchor = "f1"
)

private fun run(kind: WorldLaneKind, type: MediaType, titles: Int, done: Int) = WorldLane(
    kind,
    List(titles) { at ->
        part("$kind$at", "Part ${at + 1}", 1980 + at, type, LibraryStatus.finished.takeIf { at < done })
            .copy(next = at == done, side = at == titles - 1)
    }
)

/** Every kind at once, a lane longer than the picture's row of dots, and more of it than one map holds. */
internal val largeWorld = World(
    state = WorldState.ready,
    total = 60,
    finished = 23,
    kinds = WorldLaneKind.entries - WorldLaneKind.unknown,
    lanes = listOf(
        run(WorldLaneKind.book, MediaType.book, titles = 9, done = 4),
        run(WorldLaneKind.manga, MediaType.manga, titles = 3, done = 0),
        run(WorldLaneKind.film, MediaType.movie, titles = 10, done = 10),
        run(WorldLaneKind.show, MediaType.show, titles = 5, done = 2),
        run(WorldLaneKind.anime, MediaType.show, titles = 9, done = 6),
        run(WorldLaneKind.album, MediaType.album, titles = 2, done = 1)
    ),
    links = emptyList(),
    truncated = true,
    partial = true,
    name = "Star Wars: The Adventures of Luke Skywalker",
    startHere = "book4"
)

internal val mappingWorld = World(WorldState.building, 0, 0, emptyList(), emptyList(), emptyList(), false, false)

internal val myWorlds = listOf(
    WorldSummary(
        UUID(1, 0),
        "Dune",
        5,
        2,
        duneWorld.kinds,
        titleId = UUID(0, 5),
        startHere = MediaRef(MediaType.movie, title = "Dune: Part Two")
    ),
    WorldSummary(UUID(1, 1), "Alien", 2, 2, listOf(WorldLaneKind.film), titleId = UUID(0, 6))
)

/** The server. A question about a title waits for its turn in [gate], if there is one. */
internal class FakeWorlds(vararg answers: CallResult<World>) : Worlds {
    /** Given one after another, the last one from then on. */
    val answers = answers.toMutableList()
    val asked = mutableListOf<String>()
    var mine: CallResult<List<WorldSummary>> = CallResult.Done(myWorlds)
    var planned: CallResult<UUID> = CallResult.Done(UUID(0, 7))
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun of(id: UUID): CallResult<World> {
        asked += "world ${id.leastSignificantBits}"
        return if (answers.size > 1) answers.removeAt(0) else answers.single()
    }

    override suspend fun mine(): CallResult<List<WorldSummary>> = mine

    override suspend fun planRest(id: UUID): CallResult<UUID> {
        asked += "rest ${id.leastSignificantBits}"
        gate?.await()
        return planned
    }
}
