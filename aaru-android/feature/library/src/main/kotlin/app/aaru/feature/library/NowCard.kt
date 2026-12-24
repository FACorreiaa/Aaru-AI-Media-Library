package app.aaru.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.data.library.NowWrite
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.card
import app.aaru.design.episodeCode
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.NowStep

/**
 * One title the user is in the middle of (APP-017): its art, how far along it is, and the next step.
 * [lines] are the group page's facts, which name the next episode themselves.
 */
@Composable
internal fun NowCard(
    item: NowItem,
    pending: Boolean,
    taps: TitleTaps,
    onStep: (NowWrite) -> Unit,
    modifier: Modifier = Modifier,
    lines: List<String> = emptyList()
) {
    Column(modifier.fillMaxWidth().card()) {
        // The card rounds its own corners; the art ends straight where the words begin.
        Box(Modifier.opens(item.entry, taps, RectangleShape)) {
            if (item.kind in reads) CoverArt(item) else WideArt(item)
        }
        Column(Modifier.padding(AaruSpace.large), verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            NowProgress(item, showsNext = lines.isEmpty())
            if (lines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) { lines.forEach { Muted(it) } }
            }
            NowSteps(item, pending, onStep)
        }
    }
}

private val reads = setOf(MediaKind.Book, MediaKind.Manga, MediaKind.Music)

@Composable
private fun CoverArt(item: NowItem) {
    val title = item.entry.title
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = AaruSpace.large, top = AaruSpace.large, end = AaruSpace.large),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        Poster(title.posterUrl, item.kind, Modifier.width(76.dp))
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            CardTitle(title.title, lines = 3)
            (title.byline ?: title.year?.toString())?.let { Muted(it) }
        }
    }
}

@Composable
private fun WideArt(item: NowItem) {
    val title = item.entry.title
    val colors = AaruTheme.colors
    Box(contentAlignment = Alignment.BottomStart) {
        Backdrop(title.backdropUrl ?: title.posterUrl)
        CardTitle(
            title.title,
            lines = 2,
            color = colors.onScrim,
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, colors.scrim)))
                .padding(
                    start = AaruSpace.large,
                    top = AaruSpace.section,
                    end = AaruSpace.large,
                    bottom = AaruSpace.medium
                )
        )
    }
}

@Composable
private fun CardTitle(text: String, lines: Int, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Text(
        text,
        modifier,
        color = color,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun NowProgress(item: NowItem, showsNext: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(progressWords(item), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            item.next?.takeIf { showsNext }?.let { Muted(stringResource(R.string.now_next, episodeCode(it))) }
        }
        ProgressBar(item, Modifier.fillMaxWidth())
    }
}

/** The words beside it say the same, so it is only drawn. */
@Composable
internal fun ProgressBar(item: NowItem, modifier: Modifier = Modifier) {
    val done = item.position?.done ?: return
    LinearProgressIndicator(
        progress = { done },
        modifier = modifier.clearAndSetSemantics { },
        color = AaruTheme.colors.accent,
        trackColor = AaruTheme.colors.lineStrong,
        drawStopIndicator = { }
    )
}

/** The main step filled, the other outlined; one under the other when they do not fit side by side. */
@Composable
private fun NowSteps(item: NowItem, pending: Boolean, onStep: (NowWrite) -> Unit) {
    var asksPage by rememberSaveable(item.entry.id.toString()) { mutableStateOf(false) }
    val take = { step: NowStep ->
        val write = step.write
        if (write == null) asksPage = true else onStep(write)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        item.steps.forEachIndexed { index, step ->
            val words = stepWords(step, item.kind)
            if (index == 0 && step != NowStep.Finish) {
                Button({ take(step) }, enabled = !pending) { Text(words) }
            } else {
                OutlinedButton({ take(step) }, enabled = !pending) { Text(words) }
            }
        }
    }
    if (asksPage) {
        PageDialog(
            title = item.entry.title.title,
            page = item.page,
            onSave = {
                asksPage = false
                onStep(NowWrite.Page(it))
            },
            onCancel = { asksPage = false }
        )
    }
}

/** Null when the user is asked something first. */
internal val NowStep.write: NowWrite?
    get() = when (this) {
        is NowStep.Tick -> NowWrite.Tick(episode)
        is NowStep.Chapter -> NowWrite.Chapter(number)
        NowStep.Finish -> NowWrite.Finish
        NowStep.Page -> null
    }
