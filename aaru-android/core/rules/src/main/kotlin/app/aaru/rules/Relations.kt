package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationNode

/** How a related title stands to the one on screen (GRAPH-002), in the order the groups are shown. */
public enum class RelatedGroup {
    Before,
    After,
    BasedOn,
    Adaptations,
    MainStory,
    SideStories,
    SpinOffs,
    Alternatives,
    Summaries,
    Other
}

/** The titles of one [group], in the server's order. */
public data class RelatedTitles(val group: RelatedGroup, val nodes: List<RelationNode>)

public val RelationNode.kind: MediaKind? get() = MediaKind.of(ref.type, isAnime ?: false)

/** The year it came out, by the day when the source knows it. */
public val RelationNode.year: String? get() = releaseDate?.take(YEAR_DIGITS) ?: ref.year?.toString()

/** The title as a search would give it, for its page in the catalog. */
public val RelationNode.hit: CatalogHit
    get() = CatalogHit(
        type = ref.type,
        title = ref.title.orEmpty(),
        isAnime = isAnime ?: false,
        ids = ref.ids ?: ExternalIds(),
        year = ref.year,
        posterUrl = posterUrl,
        releaseDate = releaseDate,
        libraryItemId = libraryItemId?.toString()
    )

/** The title the graph was asked for. */
public val RelationGraph.centre: RelationNode? get() = nodes.find { it.centre }

/** Whether the main chain has more than one title. */
public val RelationGraph.hasChain: Boolean get() = nodes.count { it.mainChain } > 1

/** A step along the main chain, which a line in the graph need not name. */
public val Relation.isStep: Boolean get() = this == Relation.sequel || this == Relation.prequel

/** The graph without the titles of a kind added after this app was built, which has no page here. */
public fun RelationGraph.known(): RelationGraph {
    val known = nodes.filter { it.kind != null }
    val keys = known.mapTo(mutableSetOf()) { it.key }
    return if (known.size == nodes.size) this else copy(known, edges.filter { it.from in keys && it.to in keys })
}

/** The titles one relation away from the centre. Each is in the first group that an edge puts it in. */
public fun RelationGraph.related(): List<RelatedTitles> {
    val centre = centre?.key ?: return emptyList()
    val place = nodes.withIndex().associate { (index, node) -> node.key to index }
    return edges
        .filter { it.from == centre || it.to == centre }
        .mapNotNull { edge ->
            val outward = edge.from == centre
            place[if (outward) edge.to else edge.from]?.let { it to edge.relation.group(outward) }
        }
        .distinctBy { (at) -> at }
        .groupBy({ (_, group) -> group }, { (at) -> at })
        .toSortedMap()
        .map { (group, places) -> RelatedTitles(group, places.sorted().map(nodes::get)) }
}

/** An edge says what `to` is to `from`. [outward]: the title on screen is `from`. */
private fun Relation.group(outward: Boolean): RelatedGroup = groups.let { (to, from) -> if (outward) to else from }

/** What the other title is when the edge leaves the one on screen, and when it arrives there. */
private val Relation.groups: Pair<RelatedGroup, RelatedGroup>
    get() = when (this) {
        Relation.sequel -> RelatedGroup.After to RelatedGroup.Before
        Relation.prequel -> RelatedGroup.Before to RelatedGroup.After
        Relation.adaptation -> RelatedGroup.Adaptations to RelatedGroup.BasedOn
        Relation.source -> RelatedGroup.BasedOn to RelatedGroup.Adaptations
        Relation.sideStory -> RelatedGroup.SideStories to RelatedGroup.MainStory
        Relation.parent -> RelatedGroup.MainStory to RelatedGroup.SideStories
        Relation.spinOff -> RelatedGroup.SpinOffs to RelatedGroup.SpinOffs
        Relation.alternative -> RelatedGroup.Alternatives to RelatedGroup.Alternatives
        Relation.summary -> RelatedGroup.Summaries to RelatedGroup.Summaries
        Relation.other, Relation.unknown -> RelatedGroup.Other to RelatedGroup.Other
    }

private const val YEAR_DIGITS = 4
