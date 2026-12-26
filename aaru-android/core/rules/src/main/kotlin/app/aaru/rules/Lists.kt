package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.ListRoadmap
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.TitleSummary
import java.util.UUID

/** Whether the list has the title: by its own id when [ref] names one, else by any provider id in common. */
public fun ListDetail.holds(ref: MediaRef): Boolean {
    val keys = ref.ids?.keys.orEmpty()
    return items.any { (title) ->
        title.id == ref.titleId ||
            (title.type == ref.type && title.ids.keys.any(keys::contains))
    }
}

/** The title as a search would give it, for its page in the catalog. */
public val TitleSummary.hit: CatalogHit
    get() = CatalogHit(
        type = type,
        title = title,
        isAnime = isAnime,
        ids = ids,
        originalTitle = originalTitle,
        year = year,
        posterUrl = posterUrl,
        byline = byline
    )

/** [title] put right before [before], or last when that is null or not here. Without [title], nothing changes. */
public fun List<ListItem>.moved(title: UUID, before: UUID?): List<ListItem> {
    val item = find { it.title.id == title }
    if (item == null || title == before) return this
    val others = this - item
    val place = others.indexOfFirst { it.title.id == before }
    return if (place < 0) others + item else others.take(place) + item + others.drop(place)
}

/**
 * One title's place in a step.
 *
 * @property startsPair it is the first of the titles read side by side.
 */
public data class RoadmapEntry(
    val item: ListItem,
    val note: String? = null,
    val optional: Boolean = false,
    val pair: Int? = null,
    val startsPair: Boolean = false
)

/** One step of a list Aaru planned (GRAPH-003). With no [heading] it is what the user added by hand. */
public data class RoadmapSection(
    val heading: String?,
    val entries: List<RoadmapEntry>,
    val note: String? = null,
    val missing: List<String> = emptyList()
)

/**
 * The steps over the list as it stands. Inside a step the list's own order decides; a title no step
 * names was added by hand and comes last; a step with nothing left to show is left out.
 */
public fun ListRoadmap.sections(items: List<ListItem>): List<RoadmapSection> {
    val left = items.associateByTo(LinkedHashMap()) { it.title.id }
    val place = items.withIndex().associate { (index, item) -> item.title.id to index }
    val planned = steps.map { step ->
        val entries = step.items
            .mapNotNull { of ->
                left.remove(of.titleId)?.let { RoadmapEntry(it, of.note, of.optional ?: false, of.pair) }
            }
            .sortedBy { place[it.item.title.id] }
        RoadmapSection(step.heading, entries.paired(), step.note, step.missing.orEmpty())
    }
    val byHand = RoadmapSection(heading = null, entries = left.values.map(::RoadmapEntry))
    return (planned + byHand).filter { it.entries.isNotEmpty() || it.missing.isNotEmpty() }
}

/** A title whose pair is elsewhere, or gone from the list, is read alone. */
private fun List<RoadmapEntry>.paired() = mapIndexed { index, entry ->
    val pair = entry.pair
    val starts = pair != null && getOrNull(index - 1)?.pair != pair && getOrNull(index + 1)?.pair == pair
    entry.copy(startsPair = starts)
}

/** The first title in step order the user has not finished or dropped, optional ones passed over. */
public fun List<RoadmapSection>.startHere(status: (ListItem) -> LibraryStatus?): UUID? = asSequence()
    .flatMap { it.entries }
    .filterNot { it.optional }
    .firstOrNull { status(it.item).let { now -> now != LibraryStatus.finished && now != LibraryStatus.dropped } }
    ?.item
    ?.title
    ?.id
