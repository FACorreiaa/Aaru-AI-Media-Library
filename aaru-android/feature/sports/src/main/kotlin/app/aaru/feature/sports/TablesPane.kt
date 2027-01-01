package app.aaru.feature.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportStandings
import app.aaru.design.AaruSpace
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.rules.standingsGroups

/** A card for each league the user follows, and for their teams' leagues. */
@Composable
internal fun TablesPane(state: SportsState, on: SportsCallbacks) = Answered(
    state.tables,
    stringResource(R.string.sports_tables_not_loaded),
    on.onRefresh,
    isSilent = { it.unavailable && it.items.isEmpty() }
) { tables ->
    LazyColumn(Modifier.fillMaxSize()) {
        behind(state.tables.problem)
        items(tables.items, key = { it.leagueId }) {
            TableCard(it, Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.medium))
        }
        if (tables.pending) {
            item("pending") {
                QuietLine(
                    stringResource(R.string.sports_fetching_leagues),
                    Modifier.padding(AaruSpace.large),
                    working = true
                )
            }
        } else if (tables.items.isEmpty()) {
            item("none") {
                OwlMessage(
                    stringResource(R.string.sports_no_tables),
                    stringResource(R.string.sports_no_tables_body)
                ) { Find(on.to.onFind) }
            }
        }
        credit()
    }
}

@Composable
private fun TableCard(table: SportStandings, modifier: Modifier) =
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SportSymbol(table.sport, 36.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    table.league ?: stringResource(R.string.sports_league),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                table.season?.let { Muted(it, small = true) }
            }
        }
        TableRows(table)
    }

/** The rows, or why there are none. */
@Composable
internal fun TableRows(table: SportStandings) {
    when {
        table.rows.isNotEmpty() -> standingsGroups(table.rows).forEach { group ->
            group.name?.let {
                Text(
                    it,
                    Modifier.padding(top = AaruSpace.small).semantics { heading() },
                    style = MaterialTheme.typography.labelLarge
                )
            }
            StandingsTable(group.rows)
        }

        table.pending -> QuietLine(stringResource(R.string.sports_fetching_table), working = true)

        table.unavailable -> QuietLine(stringResource(R.string.sports_silent))

        else -> QuietLine(stringResource(R.string.sports_no_table))
    }
}
