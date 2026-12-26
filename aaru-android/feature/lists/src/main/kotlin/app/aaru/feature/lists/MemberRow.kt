package app.aaru.feature.lists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.UpcomingEpisode
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AddTitle
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.airingWords
import app.aaru.design.episodeCode
import app.aaru.design.label
import app.aaru.design.noun
import app.aaru.design.positionWords
import app.aaru.rules.AiringTime
import app.aaru.rules.MediaKind
import app.aaru.rules.position
import java.time.ZonedDateTime

/** One title on a list (LST-003): what it is, what its show is up to, how far along the user is, and [more]. */
@Composable
internal fun MemberRow(
    member: Member,
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
    more: @Composable ColumnScope.() -> Unit = {}
) {
    val title = member.item.title
    Row(
        modifier.padding(vertical = AaruSpace.small),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Poster(title.posterUrl, member.kind, Modifier.width(48.dp))
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Text(
                title.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Muted(metaWords(member))
            ShowFacts(member.item, now)
            member.entry?.let { entry ->
                val words = listOfNotNull(
                    stringResource(entry.status.label(member.kind)),
                    entry.position?.let { positionWords(it) }
                )
                Muted(words.joinToString(BETWEEN))
            }
            more()
        }
    }
}

/** "2022 · Show · Apple TV+", "2016 · Book · James Clear", or an album's artist and year. */
@Composable
private fun metaWords(member: Member): String {
    val title = member.item.title
    val year = title.year?.toString()
    val parts = if (member.kind == MediaKind.Music) {
        listOf(title.byline, year)
    } else {
        listOf(year, stringResource(member.kind.noun), title.network ?: title.byline)
    }
    return parts.filterNotNull().joinToString(BETWEEN)
}

@Composable
private fun ShowFacts(item: ListItem, now: ZonedDateTime) {
    val status = item.showStatus?.label
    val next = item.nextAiring
    if (status == null && next == null) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        status?.let {
            Surface(shape = CircleShape, border = BorderStroke(1.dp, AaruTheme.colors.lineStrong)) {
                Text(
                    stringResource(it),
                    Modifier.padding(horizontal = AaruSpace.small, vertical = 1.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        next?.let {
            Text(airsWords(it, now), color = AaruTheme.colors.accent, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** "S2 · E2 · In 2 days". */
@Composable
private fun airsWords(next: UpcomingEpisode, now: ZonedDateTime): String =
    episodeCode(EpisodeRef(next.season, next.number)) + BETWEEN +
        airingWords(AiringTime.of(next.airsAt, next.airTimeKnown, now))

/** Null for a status added later. */
private val ListItem.ShowStatus.label: Int?
    get() = when (this) {
        ListItem.ShowStatus.upcoming -> Design.string.show_upcoming
        ListItem.ShowStatus.returning -> Design.string.show_returning
        ListItem.ShowStatus.ended -> Design.string.show_ended
        ListItem.ShowStatus.canceled -> Design.string.show_canceled
        ListItem.ShowStatus.unknown -> null
    }

/** Adds a title that is only on the list to the library. */
@Composable
internal fun AddMember(member: Member, adding: Boolean, onAdd: (LibraryStatus) -> Unit) {
    if (adding) {
        val busy = stringResource(Design.string.adding)
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                Modifier
                    .size(24.dp)
                    .semantics { contentDescription = busy },
                strokeWidth = 2.dp
            )
        }
    } else {
        AddTitle(member.item.title.title, member.kind, onAdd) {
            Icon(painterResource(Design.drawable.ic_add), contentDescription = null, tint = AaruTheme.colors.accent)
        }
    }
}
