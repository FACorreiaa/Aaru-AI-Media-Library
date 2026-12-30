package app.aaru.feature.firstrun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CatalogHit
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.FilterField
import app.aaru.design.LoadFailed
import app.aaru.design.MainButton
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.numeral
import app.aaru.design.whole
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.key

/** One kind's picker: well-known titles in rows, or what is searched for. */
@Composable
internal fun PickerScreen(
    kind: Kind,
    state: FirstRunState,
    words: TextFieldState,
    found: Found,
    wide: Boolean,
    on: FirstRunCallbacks,
    modifier: Modifier = Modifier
) {
    val searches = found != Found.Nothing
    val poster = @Composable { hit: CatalogHit, look: Modifier ->
        PickPoster(
            hit,
            kind,
            state.look(hit),
            PosterTaps(
                onTap = { on.onChange { it.tapped(hit, kind) } },
                onStatus = { status -> on.onChange { it.marked(hit, kind, status) } }
            ),
            look
        )
    }
    val margin = Modifier.padding(horizontal = if (searches) 0.dp else AaruSpace.large)
    FirstRunPage(
        head = PageHead(stringResource(kind.heading)),
        ways = state.ways(on),
        columns = if (searches) GridCells.Adaptive(if (wide) 140.dp else 104.dp) else GridCells.Fixed(1),
        bleeds = !searches,
        modifier = modifier,
        foot = {
            ProblemLine(state.problem)
            val count = state.picksOf(kind).size
            val says = if (count > 0) {
                stringResource(R.string.first_continue_with, numeral(count))
            } else {
                stringResource(kind.skip)
            }
            MainButton(buttonWords(state.problem, says), on.moves.onNext, working = state.busy)
        }
    ) {
        whole("search") { FilterField(words, stringResource(kind.searchHint), margin) }
        if (searches) {
            results(found, poster)
        } else {
            rows(state.rows[kind], { on.onRows(kind) }) { poster(it, Modifier.width(posterWidth(wide))) }
        }
    }
}

private fun LazyGridScope.rows(rows: Rows?, onRetry: () -> Unit, poster: @Composable (CatalogHit) -> Unit) {
    when (rows) {
        null, Rows.Loading -> whole("loading") { Waiting() }

        is Rows.Failed -> whole("failed") {
            val why = when (val why = rows.why) {
                CallResult.Offline -> stringResource(Design.string.offline)
                is CallResult.Refused -> why.message ?: stringResource(Design.string.went_wrong)
            }
            LoadFailed(
                stringResource(R.string.first_no_rows),
                stringResource(R.string.first_no_rows_note, why),
                onRetry
            )
        }

        is Rows.Loaded -> rows.rows.forEach { row ->
            whole("row ${row.id}") { PosterRow(row.title, row.items, note = row.note, poster = poster) }
        }
    }
}

private fun LazyGridScope.results(found: Found, poster: @Composable (CatalogHit, Modifier) -> Unit) {
    when (found) {
        Found.Nothing -> Unit

        Found.Searching -> whole("loading") { Waiting() }

        is Found.Failed -> whole("failed") {
            Text(
                reasonWords(stringResource(R.string.first_search_failed), found.why),
                color = AaruTheme.colors.danger
            )
        }

        is Found.Titles -> if (found.hits.isEmpty()) {
            whole("none") {
                OwlMessage(
                    stringResource(R.string.first_no_results, found.text),
                    stringResource(R.string.first_no_results_note)
                )
            }
        } else {
            items(found.hits, key = { it.key }) { poster(it, Modifier) }
        }
    }
}

@Composable
private fun Waiting() = Box(
    Modifier
        .fillMaxWidth()
        .padding(vertical = AaruSpace.block),
    contentAlignment = Alignment.Center
) { CircularProgressIndicator() }
