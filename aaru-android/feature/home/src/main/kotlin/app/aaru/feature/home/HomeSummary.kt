package app.aaru.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListSummary
import app.aaru.api.generated.models.Stats
import app.aaru.api.generated.models.StatsBucket
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.card
import app.aaru.design.durationWords
import app.aaru.design.label
import app.aaru.rules.finished
import app.aaru.rules.get
import app.aaru.rules.statusTabs
import java.text.NumberFormat

/** The last seven days at a glance (GAM-006d): a bar for each by its time, and what they come to. Shown at zero too. */
@Composable
internal fun WeekStrip(week: Stats, modifier: Modifier = Modifier) {
    val totals = week.totals
    Column(
        modifier
            .fillMaxWidth()
            .card()
            .padding(AaruSpace.large)
            .semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WeekBars(week.buckets)
            SectionTitle(stringResource(R.string.week_title))
        }
        val episodes = totals.episodesWatched
        val days = totals.activeDays
        val figures = listOf(
            number(episodes) to pluralStringResource(R.plurals.week_episodes, episodes),
            durationWords(totals.minutesWatched) to stringResource(R.string.week_time),
            number(totals.finished) to stringResource(R.string.week_finished),
            number(days) to pluralStringResource(R.plurals.week_days, days)
        )
        // Two by two at the largest text sizes, so the words stay whole.
        figures.chunked(if (LocalDensity.current.fontScale > LARGE_TEXT) 2 else figures.size).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
                line.forEach { (value, of) ->
                    Column(Modifier.weight(1f)) {
                        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Muted(of, small = true)
                    }
                }
            }
        }
    }
}

/** The figures beside them say the same, so they are only drawn. A day with nothing keeps a thin line. */
@Composable
private fun WeekBars(days: List<StatsBucket>) {
    val most = days.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: return
    Row(
        Modifier
            .width(64.dp)
            .height(28.dp)
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEach { day ->
            val share = day.minutes.toFloat() / most
            Box(
                Modifier
                    .weight(1f)
                    .then(
                        if (day.minutes ==
                            0
                        ) {
                            Modifier.height(2.dp)
                        } else {
                            Modifier.fillMaxHeight(share.coerceAtLeast(LEAST))
                        }
                    )
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(if (day.minutes == 0) AaruTheme.colors.lineStrong else AaruTheme.colors.accent)
            )
        }
    }
}

/** The library by status, in the words of a mixed shelf. A tap opens Library on it. */
@Composable
internal fun CountChips(counts: LibraryCounts, onStatus: (LibraryStatus) -> Unit) {
    val opens = stringResource(R.string.counts_open)
    LazyRow(
        contentPadding = PaddingValues(horizontal = AaruSpace.large),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        items(statusTabs) { status ->
            AssistChip(
                onClick = { onStatus(status) },
                label = { Text(stringResource(status.label(null)), maxLines = 1) },
                modifier = Modifier.semantics { onClick(opens, null) },
                trailingIcon = { Text(number(counts[status]), color = AaruTheme.colors.muted, maxLines = 1) },
                shape = CircleShape,
                colors = AssistChipDefaults.assistChipColors(labelColor = AaruTheme.colors.ink),
                border = BorderStroke(1.dp, AaruTheme.colors.lineStrong)
            )
        }
    }
}

/** A list by name, and how many titles it has. */
@Composable
internal fun ListChip(list: ListSummary, onOpen: () -> Unit) {
    val opens = stringResource(R.string.lists_row_open)
    AssistChip(
        onClick = onOpen,
        label = { Text(list.name, Modifier.widthIn(max = 240.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.semantics { onClick(opens, null) },
        leadingIcon = {
            Icon(
                painterResource(Design.drawable.ic_lists),
                contentDescription = null,
                Modifier.size(18.dp),
                tint = AaruTheme.colors.accent
            )
        },
        trailingIcon = { Text(number(list.itemCount), color = AaruTheme.colors.muted, maxLines = 1) },
        shape = CircleShape,
        colors = AssistChipDefaults.assistChipColors(labelColor = AaruTheme.colors.ink),
        border = BorderStroke(1.dp, AaruTheme.colors.lineStrong)
    )
}

@Composable
private fun number(value: Int): String =
    NumberFormat.getIntegerInstance(LocalLocale.current.platformLocale).format(value)

private const val LARGE_TEXT = 1.5f
private const val LEAST = 0.15f
