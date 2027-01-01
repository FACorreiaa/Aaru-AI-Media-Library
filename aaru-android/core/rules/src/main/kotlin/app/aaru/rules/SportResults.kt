package app.aaru.rules

import app.aaru.api.generated.models.SportBout
import app.aaru.api.generated.models.SportStandingRow

/** A table's rows of one conference or group. [name] is null in a league that has none. */
public data class StandingsGroup(val name: String?, val rows: List<SportStandingRow>)

/** In the table's order. */
public fun standingsGroups(rows: List<SportStandingRow>): List<StandingsGroup> =
    rows.groupBy { it.group?.ifBlank { null } }.map { (name, rows) -> StandingsGroup(name, rows) }

/** The provider's note on the row at [index], on the first of the rows that share it only. */
public fun List<SportStandingRow>.noteAt(index: Int): String? =
    this[index].note?.takeIf { it.isNotBlank() && it != getOrNull(index - 1)?.note }

/** The last five results, newest last: "WWDLW". */
public val SportStandingRow.lastFive: String? get() = form?.ifBlank { null }?.takeLast(FORM)

private const val FORM = 5

/** A part of a card, "Main card". [name] is null when the provider does not say. */
public data class CardPart(val name: String?, val bouts: List<SportBout>)

/** In the card's order. */
public fun cardParts(bouts: List<SportBout>): List<CardPart> =
    bouts.groupBy { it.segment?.ifBlank { null } }.map { (name, bouts) -> CardPart(name, bouts) }
