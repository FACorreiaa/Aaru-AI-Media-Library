package app.aaru.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.Concert
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.CompactOutlineButton
import app.aaru.design.Muted
import app.aaru.design.clockWords
import app.aaru.design.dayWords
import app.aaru.rules.day
import app.aaru.rules.tickets
import app.aaru.rules.time
import java.time.LocalDate

/** One concert, its date first, as on a ticket's stub. Dates and times are the venue's. */
@Composable
internal fun ConcertRow(
    concert: Concert,
    today: LocalDate,
    onTickets: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spoken = spokenWords(concert, today)
    val facts = @Composable { inside: Modifier ->
        Row(
            inside.clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
        ) {
            concert.day?.let { DateStub(it) }
            Facts(concert, Modifier.weight(1f))
        }
    }
    val button = @Composable { concert.tickets?.let { page -> Tickets(concert.name) { onTickets(page) } } }
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
            facts(Modifier.fillMaxWidth())
            button()
        }
    } else {
        Row(
            modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            facts(Modifier.weight(1f))
            button()
        }
    }
}

/** One concert on a page of its own. */
@Composable
public fun ConcertFace(concert: Concert, onTickets: (String) -> Unit) {
    val today = remember(concert) { LocalDate.now() }
    ConcertRow(concert, today, onTickets)
}

@Composable
private fun DateStub(day: LocalDate) = Column(
    Modifier
        .clip(MaterialTheme.shapes.medium)
        .background(AaruTheme.colors.surface)
        .widthIn(min = 60.dp)
        .padding(horizontal = AaruSpace.small, vertical = AaruSpace.small),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Text(
        dayWords(day, "MMM").uppercase(LocalLocale.current.platformLocale),
        color = AaruTheme.colors.accent,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
    )
    Text(
        dayWords(day, "d"),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
    )
    Muted(dayWords(day, "EEE"), small = true, lines = 1)
}

@Composable
private fun Facts(concert: Concert, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
        Text(
            concert.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        listOfNotNull(concert.venue, concert.city).line()?.let { Muted(it) }
        listOfNotNull(
            concert.distanceKm?.let { distanceWords(it) },
            concert.time?.let { clockWords(it) }
        ).line()?.let { Muted(it, small = true) }
    }

private fun List<String>.line(): String? = filter { it.isNotBlank() }.ifEmpty { null }?.joinToString(BETWEEN)

@Composable
private fun Tickets(name: String, onOpen: () -> Unit) {
    val says = stringResource(R.string.concerts_tickets_for, name)
    CompactOutlineButton(onOpen, Modifier.semantics { contentDescription = says }) {
        Text(stringResource(R.string.concerts_tickets), color = AaruTheme.colors.ink)
        Icon(
            painterResource(R.drawable.ic_out),
            contentDescription = null,
            Modifier.padding(start = AaruSpace.xsmall).size(16.dp),
            tint = AaruTheme.colors.muted
        )
    }
}

/** Where rows will be while they load, still and at their size. [label] says what is on its way. */
@Composable
internal fun ConcertsLoading(rows: Int, label: String, modifier: Modifier = Modifier) = Column(
    modifier.clearAndSetSemantics { contentDescription = label },
    verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
) {
    repeat(rows) {
        Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            Bar(Modifier.size(60.dp, 84.dp))
            Column(
                Modifier.weight(1f).padding(top = AaruSpace.xsmall),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
            ) {
                Bar(Modifier.fillMaxWidth(TITLE).height(18.dp))
                Bar(Modifier.fillMaxWidth(PLACE).height(14.dp))
            }
        }
    }
}

@Composable
private fun Bar(modifier: Modifier) =
    Box(modifier.clip(MaterialTheme.shapes.small).background(AaruTheme.colors.surface))

private const val TITLE = 0.7f
private const val PLACE = 0.45f
private const val LARGE_TEXT = 1.3f
