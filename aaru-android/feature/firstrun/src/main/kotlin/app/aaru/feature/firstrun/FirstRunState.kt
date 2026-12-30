package app.aaru.feature.firstrun

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.OnboardingRelatedItem
import app.aaru.data.CallResult
import app.aaru.data.firstrun.MOST_FAVORITES
import app.aaru.rules.LibraryIndex
import app.aaru.rules.Onboarding
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Path
import app.aaru.rules.Onboarding.Step
import app.aaru.rules.key
import java.util.UUID

/** One screen of the flow: a step of the rules, or the AI sharing question (PRV-002), before the alerts or last. */
internal sealed interface Screen {
    data class Of(val step: Step) : Screen

    data object AiSharing : Screen
}

/** One poster picked. Once [saved] it is in the library, and keeps the status it was saved with. */
internal data class Pick(val hit: CatalogHit, val kind: Kind, val status: LibraryStatus, val saved: UUID? = null) {
    val key: String get() = hit.key
}

/** A kind's rows on its picker. */
internal sealed interface Rows {
    data object Loading : Rows

    data class Loaded(val rows: List<DiscoverRow>) : Rows

    data class Failed(val why: CallResult.Failure) : Rows
}

/** What a screen has to say over its button. */
internal sealed interface Problem {
    /** It holds as many picks as one save takes. */
    data object Full : Problem

    /** So many of the picks are not in the catalog. */
    data class NotFound(val count: Int) : Problem

    data class PicksNotSaved(val why: CallResult.Failure) : Problem

    data class FavoritesNotSaved(val why: CallResult.Failure) : Problem

    data class AnswerNotSaved(val why: CallResult.Failure) : Problem
}

/** What a poster is in the flow. One that is saved or in the library already does not change by a tap. */
internal sealed interface Look {
    data object Open : Look

    data class Picked(val status: LibraryStatus) : Look

    data class Saved(val status: LibraryStatus) : Look

    data object InLibrary : Look
}

/** Titles related to one that was picked, [from] it. */
internal data class RelatedGroup(val from: String, val hits: List<CatalogHit>)

/**
 * Everything chosen so far, across the screens.
 *
 * @property forward which way the last move went.
 * @property asksSharing fixed when the flow starts, so the question keeps its place once it is answered.
 * @property path picking, or bringing a history in its place, from which [brought] is what landed.
 * @property imports the account's, newest first.
 * @property opening the import the history path starts at, or null for all of them.
 * @property picks in the order of their first tap.
 * @property unknown picks the catalog could not find, by key: a second Continue goes on without them.
 * @property related null until it is known what there is.
 * @property chosen the related titles to plan, by key.
 * @property stars the favorites of each kind, by key, first starred first.
 * @property busy a save or a wait is under way.
 * @property answering the answer to AI sharing that is on its way.
 */
internal data class FirstRunState(
    val screen: Screen = Screen.Of(Step.Kinds),
    val forward: Boolean = true,
    val asksSharing: Boolean = false,
    val path: Path = Path.Picks,
    val imports: List<ImportJob> = emptyList(),
    val opening: UUID? = null,
    val brought: Brought = Brought(),
    val kinds: Set<Kind> = emptySet(),
    val picks: List<Pick> = emptyList(),
    val unknown: Set<String> = emptySet(),
    val rows: Map<Kind, Rows> = emptyMap(),
    val library: LibraryIndex = LibraryIndex(emptyList()),
    val related: List<OnboardingRelatedItem>? = null,
    val chosen: List<String> = emptyList(),
    val stars: Map<Kind, List<String>> = emptyMap(),
    val busy: Boolean = false,
    val answering: Boolean? = null,
    val problem: Problem? = null
) {
    /** Saved ones, and the rest of a kind that is still chosen. */
    private val counted: List<Pick> get() = picks.filter { it.saved != null || it.kind in kinds }

    /** Alerts need push, which this app does not have yet (AND-040). */
    val screens: List<Screen>
        get() {
            val steps = Onboarding.steps(
                kinds = kinds,
                picks = when (path) {
                    Path.Picks -> counted.map { Onboarding.Pick(it.kind, it.status) }
                    Path.History -> brought.picks
                },
                hasRelated = !related.isNullOrEmpty(),
                pushSupported = false,
                path = path
            ).map(Screen::Of)
            return if (asksSharing) steps + Screen.AiSharing else steps
        }

    val previous: Screen? get() = screens.let { it.getOrNull(it.indexOf(screen) - 1) }

    fun after(from: Screen): Screen? = screens.let { it.getOrNull(it.indexOf(from) + 1) }

    val canGoBack: Boolean get() = previous != null

    fun pick(hit: CatalogHit): Pick? = picks.find { it.key == hit.key }

    fun picksOf(kind: Kind): List<Pick> = picks.filter { it.kind == kind }

    fun unsaved(kind: Kind): List<Pick> = picksOf(kind).filter { it.saved == null }

    fun has(hit: CatalogHit): Boolean = hit.libraryItemId != null || library.find(hit) != null

    fun look(hit: CatalogHit): Look {
        val pick = pick(hit)
        return when {
            pick?.saved != null -> Look.Saved(pick.status)
            pick != null -> Look.Picked(pick.status)
            has(hit) -> Look.InLibrary
            hit.key in chosen -> Look.Picked(LibraryStatus.wishlist)
            else -> Look.Open
        }
    }

    /** What favorites are starred from, by kind. */
    val toStar: List<Pair<Kind, List<Pick>>>
        get() = Kind.entries.mapNotNull { kind ->
            val finished = when (path) {
                Path.Picks -> counted.filter { it.saved != null && it.status == LibraryStatus.finished }
                Path.History -> brought.favorites
            }.filter { it.kind == kind }
            if (finished.isEmpty()) null else kind to finished
        }

    /** Which favorite of its kind it is, from 1, or null. */
    fun starOf(pick: Pick): Int? = stars[pick.kind]?.indexOf(pick.key)?.takeIf { it >= 0 }?.plus(1)

    /** The related titles under the pick they are from, in the server's order. */
    val relatedGroups: List<RelatedGroup>
        get() = related.orEmpty().groupBy { it.fromTitleId }
            .map { (_, items) -> RelatedGroup(items.first().fromTitle, items.map { it.hit }) }

    companion object {
        /** The most one save takes. */
        const val MOST_PICKS = 60
    }
}

internal fun FirstRunState.toggled(kind: Kind): FirstRunState =
    copy(kinds = if (kind in kinds) kinds - kind else kinds + kind)

/** Another path starts its favorites anew. */
internal fun FirstRunState.onto(path: Path): FirstRunState =
    if (path == this.path) this else copy(path = path, stars = emptyMap())

/** A tap on a poster: on to the kind's next status. */
internal fun FirstRunState.tapped(hit: CatalogHit, kind: Kind): FirstRunState =
    marked(hit, kind, Onboarding.nextStatus(pick(hit)?.status, kind))

/** Gives a poster [status], and with null takes it off. What is saved, or being saved, stays as it is. */
internal fun FirstRunState.marked(hit: CatalogHit, kind: Kind, status: LibraryStatus?): FirstRunState {
    val pick = pick(hit)
    return when {
        busy || has(hit) || pick?.saved != null -> this

        status == null -> copy(picks = picks.filter { it.key != hit.key }, problem = null)

        pick != null ->
            copy(picks = picks.map { if (it.key == hit.key) it.copy(status = status) else it }, problem = null)

        unsaved(kind).size >= FirstRunState.MOST_PICKS -> copy(problem = Problem.Full)

        else -> copy(picks = picks + Pick(hit, kind, status), problem = null)
    }
}

/** Stars a favorite, after the ones starred before it, or takes the star off. A kind has room for ten. */
internal fun FirstRunState.starred(pick: Pick): FirstRunState {
    val there = stars[pick.kind].orEmpty()
    val now = when {
        busy -> there
        pick.key in there -> there - pick.key
        there.size < MOST_FAVORITES -> there + pick.key
        else -> there
    }
    return copy(stars = stars + (pick.kind to now))
}

internal fun FirstRunState.toggledRelated(hit: CatalogHit): FirstRunState = when {
    busy || pick(hit)?.saved != null -> this
    hit.key in chosen -> copy(chosen = chosen - hit.key)
    else -> copy(chosen = chosen + hit.key)
}
