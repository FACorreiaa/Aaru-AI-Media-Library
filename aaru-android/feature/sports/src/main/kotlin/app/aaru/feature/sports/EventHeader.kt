package app.aaru.feature.sports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportSide
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.card
import app.aaru.design.clockWords
import app.aaru.design.numeral
import app.aaru.rules.SportRef
import app.aaru.rules.hasScore
import app.aaru.rules.isCard
import java.time.ZonedDateTime

/** The sides with the score or the kick-off between them, or a card's name. Each side leads to its team, unless [to] is null. */
@Composable
internal fun EventHeader(event: SportEvent, now: ZonedDateTime, to: SportsPlaces?) {
    // The middle says all of it, so that the sides beside it are only the ways to their teams.
    val spoken = spokenWords(event, now, starred = false)
    val middle = @Composable { modifier: Modifier ->
        Column(
            modifier.clearAndSetSemantics {
                contentDescription = spoken
                heading()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            Text(
                if (event.isCard) event.name else betweenWords(event, now),
                style = if (event.isCard) {
                    MaterialTheme.typography.headlineSmall
                } else {
                    MaterialTheme.typography.headlineMedium
                },
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Standing(event, now)
        }
    }
    Column(
        Modifier.fillMaxWidth().card().followedEdge(event.isFavorite).padding(AaruSpace.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        if (event.isCard) {
            SportSymbol(event.sport, 56.dp)
            middle(Modifier)
        } else if (LocalDensity.current.fontScale > LARGE_TEXT) {
            Side(event.home, event, to, Modifier.fillMaxWidth())
            middle(Modifier)
            Side(event.away, event, to, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
                Side(event.home, event, to, Modifier.weight(1f))
                middle(Modifier.padding(top = AaruSpace.medium))
                Side(event.away, event, to, Modifier.weight(1f))
            }
        }
    }
}

/** The same on a page that is not one of Sports, and leads nowhere. */
@Composable
public fun SportEventFace(event: SportEvent) {
    val now = remember(event) { ZonedDateTime.now() }
    EventHeader(event, now, to = null)
}

/** "2 – 1", and until there is a score the kick-off. */
@Composable
private fun betweenWords(event: SportEvent, now: ZonedDateTime): String {
    val home = event.home?.score
    val away = event.away?.score
    return if (event.hasScore && home != null && away != null) {
        stringResource(R.string.sports_score, numeral(home), numeral(away))
    } else {
        event.startsAt?.let { clockWords(it, now.zone) } ?: stringResource(R.string.sports_tba)
    }
}

@Composable
private fun Standing(event: SportEvent, now: ZonedDateTime) {
    when (event.status) {
        SportEventStatus.live -> Row(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveDot()
            val live = stringResource(R.string.sports_live)
            val clock = liveWords(event)
            Text(
                if (clock == live) live else stringResource(R.string.sports_live_at, clock),
                color = AaruTheme.colors.accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        SportEventStatus.scheduled -> Muted(eventDay(event, now))

        else -> Muted(statusWords(event, now))
    }
}

@Composable
private fun Side(side: SportSide?, event: SportEvent, to: SportsPlaces?, modifier: Modifier) {
    val id = side?.id
    val opens = if (side == null || id == null || to == null) {
        Modifier
    } else {
        Modifier.clickable(
            onClickLabel = stringResource(R.string.sports_opens_page),
            role = Role.Button
        ) { to.onEntity(SportRef(SportEntityKind.team, id), side.name) }
    }
    Column(
        modifier.clip(MaterialTheme.shapes.medium).then(opens).padding(AaruSpace.small),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        SportSymbol(event.sport, 48.dp)
        Text(
            sideName(side),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}
