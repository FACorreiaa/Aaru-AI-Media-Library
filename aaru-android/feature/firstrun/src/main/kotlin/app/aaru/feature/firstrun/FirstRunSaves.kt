package app.aaru.feature.firstrun

import app.aaru.api.generated.models.AddLibraryItem
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.data.CallResult
import app.aaru.data.catalog.ref
import app.aaru.data.firstrun.FirstPicks
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.key
import app.aaru.rules.kind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Saves what a screen holds. Each answers whether the flow can go on, and leaves in [held] why it cannot. */
internal class FirstRunSaves(private val held: MutableStateFlow<FirstRunState>, private val to: FirstPicks) {
    suspend fun picks(kind: Kind): Boolean {
        val batch = held.value.unsaved(kind)
        val rest = batch.all { it.key in held.value.unknown }
        val missed = if (rest) 0 else send(batch)
        when {
            rest -> held.update { it.copy(picks = it.picks - batch.toSet()) }
            missed != null && missed > 0 -> held.update { it.copy(problem = Problem.NotFound(missed)) }
        }
        return missed == 0
    }

    /** One the catalog could not find is not added, and there is nothing to try again. */
    suspend fun related(): Boolean {
        val now = held.value
        val batch = now.related.orEmpty().map { it.hit }
            .filter { it.key in now.chosen && !now.has(it) && now.pick(it) == null }
            .mapNotNull { hit -> hit.kind?.let { Pick(hit, Kind.of(it), LibraryStatus.wishlist) } }
        return batch.isEmpty() || send(batch) != null
    }

    /** One call for each kind. A kind that was saved is not sent again. */
    suspend fun stars(): Boolean {
        for ((kind, picks) in held.value.toStar) {
            val titles = held.value.stars[kind].orEmpty().mapNotNull { key ->
                picks.find { it.key == key }?.let { MediaRef(it.hit.type, titleId = it.saved) }
            }
            val answer = if (titles.isEmpty()) CallResult.Done(Unit) else to.star(kind.media, titles)
            if (answer is CallResult.Failure) {
                held.update { it.copy(problem = Problem.FavoritesNotSaved(answer)) }
                return false
            }
            held.update { it.copy(stars = it.stars - kind) }
        }
        return true
    }

    /** How many of [batch] the catalog did not find, or null when nothing was saved. */
    private suspend fun send(batch: List<Pick>): Int? =
        when (val answer = to.add(batch.map { AddLibraryItem(it.hit.ref, it.status) })) {
            is CallResult.Failure -> {
                held.update { it.copy(problem = Problem.PicksNotSaved(answer)) }
                null
            }

            is CallResult.Done -> {
                val titles = answer.value.items.associate { it.index to it.titleId }
                val saved = batch.mapIndexedNotNull { index, pick -> titles[index]?.let { pick.copy(saved = it) } }
                    .associateBy(Pick::key)
                held.update { now ->
                    val known = now.picks.map { saved[it.key] ?: it }
                    now.copy(
                        picks = known + saved.values.filter { pick -> known.none { it.key == pick.key } },
                        unknown = now.unknown + batch.map(Pick::key).filter { it !in saved }
                    )
                }
                answer.value.missed
            }
        }
}
