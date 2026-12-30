package app.aaru.feature.firstrun

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.MainButton
import app.aaru.design.numeral
import app.aaru.design.whole
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.key
import app.aaru.rules.kind

/** Sequels, prequels and the like of what was picked (GRAPH-001): the catalog's relations, never a recommendation. */
@Composable
internal fun RelatedScreen(state: FirstRunState, wide: Boolean, on: FirstRunCallbacks, modifier: Modifier = Modifier) =
    FirstRunPage(
        head = PageHead(stringResource(R.string.first_related), stringResource(R.string.first_related_note)),
        ways = state.ways(on),
        bleeds = true,
        modifier = modifier,
        foot = {
            ProblemLine(state.problem)
            val says = if (state.chosen.isEmpty()) {
                stringResource(R.string.first_related_skip)
            } else {
                stringResource(R.string.first_continue_with, numeral(state.chosen.size))
            }
            MainButton(buttonWords(state.problem, says), on.moves.onNext, working = state.busy)
        }
    ) {
        state.relatedGroups.forEachIndexed { index, group ->
            whole("group $index") {
                PosterRow(stringResource(R.string.first_related_from, group.from), group.hits) { hit ->
                    val kind = hit.kind?.let(Kind::of) ?: return@PosterRow
                    val toggle = { on.onChange { it.toggledRelated(hit) } }
                    PickPoster(
                        hit,
                        kind,
                        state.look(hit),
                        PosterTaps(
                            onTap = toggle,
                            // Planned or not is all there is to choose.
                            onStatus = { status -> if ((status == null) == (hit.key in state.chosen)) toggle() },
                            offers = listOf(LibraryStatus.wishlist)
                        ),
                        Modifier.width(posterWidth(wide))
                    )
                }
            }
        }
    }
