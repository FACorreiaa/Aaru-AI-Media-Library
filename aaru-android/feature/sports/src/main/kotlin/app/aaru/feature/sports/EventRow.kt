package app.aaru.feature.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportSide
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.numeral
import app.aaru.rules.Sport
import app.aaru.rules.hasScore
import app.aaru.rules.isCard
import app.aaru.rules.winner

/** One event as a score line. It is read as one sentence, and opens as a button. */
@Composable
internal fun EventRow(
    event: SportEvent,
    look: RowLook,
    starred: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spoken = spokenWords(event, look.now, starred)
    val row = modifier
        .fillMaxWidth()
        .goldEdge(event.isFavorite)
        .clickable(onClick = onOpen)
        .clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick {
                onOpen()
                true
            }
        }
        .heightIn(min = 56.dp)
        .padding(horizontal = AaruSpace.medium, vertical = AaruSpace.small)
    val status = @Composable { inside: Modifier -> StatusColumn(event, look, inside) }
    val line = @Composable { inside: Modifier ->
        if (event.isCard) CardLine(event, inside) else SideLines(event, inside)
    }
    val star = @Composable {
        if (event.isFavorite || starred) {
            Icon(
                painterResource(R.drawable.ic_starred),
                contentDescription = null,
                Modifier.size(16.dp),
                tint = AaruTheme.colors.gold
            )
        }
    }
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        Row(row, horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
                status(Modifier)
                line(Modifier.fillMaxWidth())
            }
            star()
        }
    } else {
        Row(
            row,
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            status(Modifier.widthIn(min = 72.dp, max = 104.dp))
            line(Modifier.weight(1f))
            star()
        }
    }
}

/** A followed team's amber edge. It is light only, and never text. */
@Composable
internal fun Modifier.goldEdge(shown: Boolean): Modifier {
    if (!shown) return this
    val gold = AaruTheme.colors.gold
    val direction = LocalLayoutDirection.current
    return drawWithContent {
        drawContent()
        val edge = 3.dp.toPx()
        val inset = 8.dp.toPx()
        drawRoundRect(
            gold,
            Offset(if (direction == LayoutDirection.Ltr) 0f else size.width - edge, inset),
            Size(edge, size.height - inset * 2),
            CornerRadius(edge / 2)
        )
    }
}

@Composable
private fun StatusColumn(event: SportEvent, look: RowLook, modifier: Modifier) = Column(modifier) {
    val isLive = event.status == SportEventStatus.live
    if (isLive) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveDot()
            Text(
                liveWords(event),
                color = AaruTheme.colors.accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    } else {
        if (look.showsDay) Muted(eventDay(event, look.now), small = true, lines = 1)
        val isAhead = event.status == SportEventStatus.scheduled
        Text(
            statusWords(event, look.now),
            color = if (isAhead) AaruTheme.colors.ink else AaruTheme.colors.muted,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isAhead) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/** Still: the clock beside it is the news. */
@Composable
internal fun LiveDot() = Box(Modifier.size(6.dp).clip(CircleShape).background(AaruTheme.colors.accent))

@Composable
private fun SideLines(event: SportEvent, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val winner = event.winner
        SideLine(event.home, event.hasScore, won = winner != null && winner == event.home)
        SideLine(event.away, event.hasScore, won = winner != null && winner == event.away)
    }

@Composable
private fun SideLine(side: SportSide?, showsScore: Boolean, won: Boolean) = Row(
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)
) {
    Text(
        sideName(side),
        Modifier.weight(1f),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (won) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = nameLines(1),
        overflow = TextOverflow.Ellipsis
    )
    side?.score?.takeIf { showsScore }?.let {
        Text(
            numeral(it),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** A name in large text is never cut: the row grows with it. */
@Composable
private fun nameLines(usually: Int) = if (LocalDensity.current.fontScale > LARGE_TEXT) Int.MAX_VALUE else usually

/** A UFC or WWE card: its sport's symbol, its name and where. */
@Composable
private fun CardLine(event: SportEvent, modifier: Modifier) = Row(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    SportSymbol(event.sport, 36.dp)
    Column(Modifier.weight(1f)) {
        Text(
            event.name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = nameLines(2),
            overflow = TextOverflow.Ellipsis
        )
        event.venue?.let { Muted(it, small = true, lines = 1) }
    }
}

/** Aaru's symbol for a sport on a disc. What it stands beside says the name. */
@Composable
internal fun SportSymbol(sport: String?, size: Dp, modifier: Modifier = Modifier, on: Color = AaruTheme.colors.stone) =
    Box(modifier.size(size).clip(CircleShape).background(on), Alignment.Center) {
        Icon(
            painterResource(Sport.of(sport).icon),
            contentDescription = null,
            Modifier.size(size * SYMBOL),
            tint = AaruTheme.colors.muted
        )
    }

private const val SYMBOL = 0.58f
internal const val LARGE_TEXT = 1.3f
