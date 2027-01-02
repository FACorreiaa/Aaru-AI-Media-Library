package app.aaru.feature.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.data.firstrun.MOST_FAVORITES
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.numeral
import app.aaru.design.whole
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Path

/** The finished titles, to star up to ten of each kind (FAV-001). */
@Composable
internal fun FavoritesScreen(
    state: FirstRunState,
    wide: Boolean,
    on: FirstRunCallbacks,
    modifier: Modifier = Modifier
) = FirstRunPage(
    head = PageHead(stringResource(R.string.first_favorites), favoritesNote(state.path)),
    ways = state.ways(on),
    columns = GridCells.Adaptive(if (wide) 128.dp else 96.dp),
    modifier = modifier,
    foot = {
        ProblemLine(state.problem)
        val count = state.stars.values.sumOf { it.size }
        val says = if (count > 0) {
            stringResource(R.string.first_continue_with, numeral(count))
        } else {
            stringResource(R.string.first_favorites_skip)
        }
        MainButton(buttonWords(state.problem, says), on.moves.onNext, working = state.busy)
    }
) {
    state.toStar.forEach { (kind, picks) ->
        val starred = state.stars[kind].orEmpty().size
        whole("title $kind") { KindTitle(kind, starred) }
        items(picks, key = { "$kind ${it.key}" }) { pick ->
            val star = state.starOf(pick)
            FavoriteCard(pick, star, enabled = star != null || starred < MOST_FAVORITES) {
                on.onChange { it.starred(pick) }
            }
        }
    }
}

@Composable
private fun favoritesNote(path: Path): String = stringResource(
    if (path == Path.History) R.string.first_favorites_brought else R.string.first_favorites_note
)

@Composable
private fun KindTitle(kind: Kind, starred: Int) = FlowRow(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically
) {
    SectionTitle(stringResource(kind.label))
    if (starred > 0) Muted(stringResource(R.string.first_favorites_count, starred, MOST_FAVORITES))
}

@Composable
private fun FavoriteCard(pick: Pick, star: Int?, enabled: Boolean, onClick: () -> Unit) {
    val colors = AaruTheme.colors
    val says = star?.let { stringResource(R.string.first_favorite_at, it) }
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .toggleable(star != null, enabled, Role.Checkbox) { onClick() }
            .semantics(mergeDescendants = true) { says?.let { stateDescription = it } },
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        Box {
            Poster(
                pick.hit.posterUrl,
                pick.kind.media,
                Modifier
                    .fillMaxWidth()
                    .chosen(star != null, colors.accent)
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(AaruSpace.small)
                    .size(28.dp)
                    .background(if (star == null) colors.scrim else colors.accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (star == null) {
                    Icon(
                        painterResource(Design.drawable.ic_star),
                        contentDescription = null,
                        Modifier.size(18.dp),
                        tint = colors.onScrim
                    )
                } else {
                    // Its place among the favorites, which is the order of taps.
                    Text(
                        numeral(star),
                        color = colors.onAccent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        PosterName(pick.hit.title)
    }
}
