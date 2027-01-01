package app.aaru.feature.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.SportBout
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.design.AaruSpace
import app.aaru.design.BETWEEN
import app.aaru.design.Muted
import app.aaru.design.SectionTitle
import app.aaru.design.numeral
import app.aaru.rules.cardParts

/** A card's fights under its parts, as the provider posts them. */
@Composable
internal fun CardResults(detail: SportEventDetail) =
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        SectionTitle(stringResource(R.string.sports_results))
        val bouts = detail.bouts.orEmpty()
        if (bouts.isEmpty()) {
            val isOver = detail.event.status == SportEventStatus.finished
            QuietLine(stringResource(if (isOver) R.string.sports_no_results else R.string.sports_results_later))
        }
        cardParts(bouts).forEach { part ->
            part.name?.let {
                Text(
                    it,
                    Modifier.padding(top = AaruSpace.small).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            part.bouts.forEach { Bout(it) }
        }
    }

@Composable
private fun Bout(bout: SportBout) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
    Text(
        stringResource(
            when (bout.outcome) {
                SportBout.Outcome.draw -> R.string.sports_draw
                SportBout.Outcome.noContest -> R.string.sports_no_contest
                else -> R.string.sports_win
            },
            bout.winner,
            bout.loser
        ),
        fontWeight = FontWeight.Medium
    )
    val facts = listOfNotNull(
        bout.weightClass,
        bout.method,
        bout.round?.let { stringResource(R.string.sports_round, numeral(it)) },
        bout.time
    ).filter { it.isNotBlank() }
    if (facts.isNotEmpty()) Muted(facts.joinToString(BETWEEN), small = true)
}
