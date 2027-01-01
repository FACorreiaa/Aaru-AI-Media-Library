package app.aaru.rules

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitleTree
import app.aaru.api.generated.models.TreeBranch
import app.aaru.api.generated.models.TreeBranchKind
import app.aaru.api.generated.models.TreeNode
import app.aaru.api.generated.models.TreePick

/** Where a title leads (GRAPH-005): the server picks every title, and nothing here adds one. */
public val TreeNode.kind: MediaKind? get() = MediaKind.of(ref.type, isAnime ?: false)

public val TreeNode.year: String? get() = releaseDate?.take(YEAR_DIGITS) ?: ref.year?.toString()

public val TreeNode.isRoot: Boolean get() = pick == TreePick.root

/** A title the user finished. */
public val TreeNode.isLit: Boolean get() = status == LibraryStatus.finished

/** The title as a search would give it, for its page in the catalog. */
public val TreeNode.hit: CatalogHit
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

/** A person's row, which a chip can hide. The series and the adaptations always stay. */
public val TreeBranch.isPerson: Boolean
    get() = kind != TreeBranchKind.series && kind != TreeBranchKind.adaptation

/** The tree without what this app has no name or no page for, and without the branches that leaves empty. */
public fun TitleTree.known(): TitleTree = copy(
    branches = branches
        .filter { root.kind != null && it.kind != TreeBranchKind.unknown }
        .map { branch -> branch.copy(nodes = branch.nodes.filter { it.kind != null }) }
        .filter { it.nodes.isNotEmpty() }
)

/**
 * Whose rows can be shown alone (GRAPH-006), null standing for everybody's: nothing to choose unless there are two
 * people. A phone has no "everybody", so the section is no longer there than with one person.
 */
public fun TitleTree.people(phone: Boolean): List<TreeBranchKind?> {
    val people = branches.filter { it.isPerson }.map { it.kind }
    return if (people.size < 2) emptyList() else everybody(phone) + people
}

private fun everybody(phone: Boolean): List<TreeBranchKind?> = if (phone) emptyList() else listOf(null)

/** The choice in force: [chosen] while it is still offered, else the first. */
public fun TitleTree.person(chosen: TreeBranchKind?, phone: Boolean): TreeBranchKind? =
    people(phone).let { offered -> if (chosen in offered) chosen else offered.firstOrNull() }

/** The tree with the row of one [person] only, or with everybody's. */
public fun TitleTree.showing(person: TreeBranchKind?): TitleTree =
    if (person == null) this else copy(branches = branches.filter { !it.isPerson || it.kind == person })

private const val YEAR_DIGITS = 4
