package app.aaru.feature.sports

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportStandingRow
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.card
import app.aaru.design.numeral
import app.aaru.rules.lastFive
import app.aaru.rules.noteAt

/**
 * A column of numbers. [isShort] ones are shown also where there is little room, and [isRecord] ones then too in a
 * league without points, where nothing else says how a team is doing.
 */
private enum class Figure(@StringRes val head: Int, val isShort: Boolean, val isRecord: Boolean = false) {
    Played(R.string.sports_played, isShort = true),
    Won(R.string.sports_won, isShort = false, isRecord = true),
    Drawn(R.string.sports_drawn, isShort = false, isRecord = true),
    Lost(R.string.sports_lost, isShort = false, isRecord = true),
    Difference(R.string.sports_difference, isShort = true),
    Points(R.string.sports_points, isShort = true),
    Form(R.string.sports_form, isShort = false)
}

/** The columns shown and how wide each is. Without [beside], they stand under the team's name. */
private class Columns(val rank: Dp, val figures: List<Pair<Figure, Dp>>, val beside: Boolean)

/**
 * Where each team stands. The numbers' columns are as wide as what is in them, and the room that is left for the
 * names decides how many there are. With large text on a phone the numbers go under the name.
 */
@Composable
internal fun StandingsTable(rows: List<SportStandingRow>) = BoxWithConstraints(Modifier.fillMaxWidth().card()) {
    val columns = columns(rows, maxWidth)
    Column {
        if (columns.beside) Heads(columns)
        rows.forEachIndexed { index, row ->
            if (index > 0 || columns.beside) HorizontalDivider(color = AaruTheme.colors.line)
            StandingRow(row, rows.noteAt(index), columns)
        }
    }
}

@Composable
private fun columns(rows: List<SportStandingRow>, room: Dp): Columns {
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = @Composable { texts: List<String> ->
        val widths = texts.distinct().map { measurer.measure(it, style, maxLines = 1).size.width }
        with(density) { widths.max().toDp() } + 1.dp
    }
    val rank = widest(rows.map { numeral(it.rank) } + stringResource(R.string.sports_place))
    val figures = Figure.entries
        .filter { figure -> rows.any { it.says(figure) } }
        .map { figure -> figure to widest(rows.map { words(it, figure) } + stringResource(figure.head)) }
    fun left(shown: List<Pair<Figure, Dp>>) =
        shown.fold(room - AaruSpace.medium * 2 - rank - GAP) { left, (_, width) -> left - width - GAP }
    val hasPoints = figures.any { it.first == Figure.Points }
    val short = figures.filter { (figure) -> figure.isShort || (figure.isRecord && !hasPoints) }
    // A name is as much wider as the text is larger.
    val larger = density.fontScale.coerceAtLeast(1f)
    return when {
        left(figures) >= ROOMY_NAME * larger -> Columns(rank, figures, beside = true)
        left(short) >= SHORT_NAME * larger -> Columns(rank, short, beside = true)
        else -> Columns(rank, short, beside = false)
    }
}

@Composable
private fun Heads(columns: Columns) = Row(
    // Each row says its numbers' names itself.
    Modifier.clearAndSetSemantics { }.padding(horizontal = AaruSpace.medium, vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(GAP)
) {
    Head(stringResource(R.string.sports_place), Modifier.width(columns.rank), TextAlign.End)
    Head(stringResource(R.string.sports_team), Modifier.weight(1f), TextAlign.Start)
    columns.figures.forEach { (figure, width) ->
        Head(stringResource(figure.head), Modifier.width(width), TextAlign.End)
    }
}

@Composable
private fun Head(text: String, modifier: Modifier, align: TextAlign) = Text(
    text,
    modifier,
    color = AaruTheme.colors.muted,
    textAlign = align,
    style = MaterialTheme.typography.labelMedium,
    maxLines = 1,
    softWrap = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StandingRow(row: SportStandingRow, note: String?, columns: Columns) {
    val spoken = spokenWords(row)
    val tint = if (row.isFavorite) AaruTheme.colors.accent.copy(alpha = AaruAlpha.tint) else AaruTheme.colors.surface
    Row(
        Modifier
            .fillMaxWidth()
            .background(tint)
            .followedEdge(row.isFavorite)
            .clearAndSetSemantics { contentDescription = listOfNotNull(spoken, note).joinToString() }
            .padding(horizontal = AaruSpace.medium, vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(GAP)
    ) {
        Number(numeral(row.rank), Modifier.width(columns.rank), isStrong = false)
        Column(Modifier.weight(1f)) {
            Text(
                row.team.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (row.isFavorite) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = if (columns.beside) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
            if (!columns.beside) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
                    columns.figures.forEach { (figure) ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Muted(stringResource(figure.head), small = true, lines = 1)
                            Number(words(row, figure), Modifier, isStrong = figure == Figure.Points)
                        }
                    }
                }
            }
            note?.let { Muted(it, small = true, lines = Int.MAX_VALUE) }
        }
        if (columns.beside) {
            columns.figures.forEach { (figure, width) ->
                Number(words(row, figure), Modifier.width(width), isStrong = figure == Figure.Points)
            }
        }
    }
}

@Composable
private fun Number(text: String, modifier: Modifier, isStrong: Boolean) = Text(
    text,
    modifier,
    color = if (isStrong) AaruTheme.colors.ink else AaruTheme.colors.muted,
    textAlign = TextAlign.End,
    style = MaterialTheme.typography.bodyMedium,
    fontWeight = if (isStrong) FontWeight.SemiBold else FontWeight.Normal,
    maxLines = 1,
    softWrap = false
)

private fun SportStandingRow.figure(of: Figure): Int? = when (of) {
    Figure.Played -> played
    Figure.Won -> won
    Figure.Drawn -> drawn
    Figure.Lost -> lost
    Figure.Difference -> goalDifference
    Figure.Points -> points
    Figure.Form -> null
}

/** Some leagues have no points, and some no draws: such a column is left out. */
private fun SportStandingRow.says(of: Figure) = if (of == Figure.Form) lastFive != null else figure(of) != null

@Composable
private fun words(row: SportStandingRow, of: Figure): String {
    val number = row.figure(of)
    return when {
        of == Figure.Form -> row.lastFive.orEmpty()
        number == null -> "–"
        of == Figure.Difference && number > 0 -> "+${numeral(number)}"
        else -> numeral(number)
    }
}

/** "1, Arsenal, 85 points, 38 played, goal difference +44, you follow this team". */
@Composable
private fun spokenWords(row: SportStandingRow): String = listOfNotNull(
    numeral(row.rank),
    row.team.name,
    row.points?.let { pluralStringResource(R.plurals.sports_points_spoken, it, numeral(it)) },
    row.won?.takeIf { row.points == null }?.let { stringResource(R.string.sports_won_spoken, numeral(it)) },
    row.lost?.takeIf { row.points == null }?.let { stringResource(R.string.sports_lost_spoken, numeral(it)) },
    row.played?.let { stringResource(R.string.sports_played_spoken, numeral(it)) },
    row.goalDifference?.let { stringResource(R.string.sports_difference_spoken, words(row, Figure.Difference)) },
    if (row.isFavorite) stringResource(R.string.sports_you_follow) else null
).joinToString()

private val GAP = 10.dp

/** What a team's name needs before every column is shown, and before the few are. */
private val ROOMY_NAME = 200.dp
private val SHORT_NAME = 120.dp
