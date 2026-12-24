package app.aaru.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.card
import app.aaru.design.episodeCode
import app.aaru.rules.Pick
import app.aaru.rules.TonightPicks
import app.aaru.rules.season

/** The one thing to watch or read now, with why it is here and its next step, and one more under it (AG-005). */
@Composable
internal fun TonightCard(
    tonight: TonightPicks,
    state: HomeState,
    isWide: Boolean,
    on: HomeCallbacks,
    modifier: Modifier = Modifier
) {
    val pick = tonight.first
    val art = @Composable { size: Modifier ->
        Backdrop(
            pick.title.backdropUrl ?: pick.title.posterUrl,
            size.clickable(onClickLabel = stringResource(R.string.tonight_open)) { on.to.onOpen(pick.item) }
        )
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        SectionTitle(stringResource(R.string.tonight_title))
        if (isWide) {
            Row(Modifier.fillMaxWidth().card(), verticalAlignment = Alignment.CenterVertically) {
                art(Modifier.weight(1f))
                Details(pick, state, on, Modifier.weight(1f).padding(AaruSpace.xxlarge))
            }
        } else {
            Column(Modifier.fillMaxWidth().card()) {
                art(Modifier)
                Details(pick, state, on, Modifier.padding(AaruSpace.large))
            }
        }
        tonight.also?.let { Also(it, on) }
    }
}

@Composable
private fun Details(pick: Pick, state: HomeState, on: HomeCallbacks, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
        Text(
            pick.title.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        val episode = episodeWords(pick)
        if (episode.isNotEmpty()) {
            Text(episode, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Muted(reasonWords(pick, state.now))
        Steps(pick, pending = pick.item in state.pending, on, Modifier.padding(top = AaruSpace.small))
    }
}

@Composable
private fun Steps(pick: Pick, pending: Boolean, on: HomeCallbacks, modifier: Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        pick.next?.let { card ->
            val code = episodeCode(card.next)
            val says = stringResource(R.string.tonight_mark_of, pick.title.title, code)
            Button(
                { on.marks.onTick(card) },
                Modifier.semantics { contentDescription = says },
                enabled = !pending
            ) { Text(stringResource(R.string.tonight_mark, code)) }
        }
        OutlinedButton({ on.to.onOpen(pick.item) }) { Text(stringResource(R.string.tonight_open)) }
        More(pick, pending, on)
    }
}

@Composable
private fun More(pick: Pick, pending: Boolean, on: HomeCallbacks) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Icon(painterResource(Design.drawable.ic_more), stringResource(R.string.tonight_more, pick.title.title))
        }
        PickMenu(pick, open, pending, on) { open = false }
    }
}

/** The season's tick, where it is more than the episode's, and the two ways to set the pick aside. */
@Composable
private fun PickMenu(pick: Pick, open: Boolean, pending: Boolean, on: HomeCallbacks, onClose: () -> Unit) {
    DropdownMenu(open, onClose) {
        val choice = @Composable { title: Int, body: Int, verdict: Verdict ->
            DropdownMenuItem(
                text = {
                    Column(Modifier.padding(vertical = AaruSpace.xsmall)) {
                        Text(stringResource(title))
                        Muted(stringResource(body), small = true)
                    }
                },
                onClick = {
                    onClose()
                    on.marks.onSetAside(pick, verdict)
                },
                enabled = !pending
            )
        }
        pick.season?.let { card ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tonight_mark_season, card.next.season)) },
                onClick = {
                    onClose()
                    on.marks.onSeason(card)
                },
                enabled = !pending
            )
        }
        choice(R.string.tonight_not_tonight, R.string.tonight_not_tonight_body, Verdict.notTonight)
        choice(R.string.tonight_not_for_me, R.string.tonight_not_for_me_body, Verdict.rejected)
    }
}

/** "Also tonight Severance · S1 · E2". A tap opens it, and holding offers what the first one's menu does. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Also(pick: Pick, on: HomeCallbacks) {
    var menu by remember { mutableStateOf(false) }
    val colors = AaruTheme.colors
    val episode = pick.episode?.let { episodeCode(it) }
    Box {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.muted)) { append(stringResource(R.string.tonight_also) + " ") }
                withStyle(SpanStyle(color = colors.accent, fontWeight = FontWeight.Medium)) { append(pick.title.title) }
                if (episode != null) withStyle(SpanStyle(color = colors.muted)) { append(BETWEEN + episode) }
            },
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .combinedClickable(
                    onClickLabel = stringResource(R.string.tonight_open),
                    onLongClickLabel = stringResource(R.string.tonight_more, pick.title.title),
                    onLongClick = { menu = true },
                    onClick = { on.to.onOpen(pick.item) }
                )
                .heightIn(min = 48.dp)
                .padding(vertical = AaruSpace.medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        PickMenu(pick, menu, pending = false, on) { menu = false }
    }
}
