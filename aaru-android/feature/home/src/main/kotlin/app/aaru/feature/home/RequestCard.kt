package app.aaru.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.AgentPlanCounts
import app.aaru.design.AaruSpace
import app.aaru.design.Muted
import app.aaru.design.card

/** One agent's request: who asks, what would change, and the two answers, or what came of it. */
@Composable
internal fun RequestCard(plan: AgentPlan, answering: Boolean, onAnswer: (Boolean) -> Unit, onHistory: () -> Unit) =
    Column(
        Modifier
            .fillMaxWidth()
            .card()
            .padding(AaruSpace.large),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        Muted(stringResource(R.string.request_asks, plan.agentName), small = true)
        Text(plan.summary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        val counts = countWords(plan.counts)
        val ended = endedWords(plan.status)
        Muted(if (ended == null) stringResource(R.string.request_note, counts) else counts)
        // One change is the summary already.
        if (plan.changes.size > 1) {
            plan.changes.forEach {
                Text(
                    it.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (ended == null) {
            Answers(answering, onAnswer)
        } else {
            Text(ended, fontWeight = FontWeight.Medium)
            if (plan.status == Status.applied) {
                OutlinedButton(onHistory) { Text(stringResource(R.string.request_history)) }
            }
        }
    }

@Composable
private fun Answers(answering: Boolean, onAnswer: (Boolean) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        Button({ onAnswer(true) }, enabled = !answering) { Text(stringResource(R.string.request_approve)) }
        OutlinedButton({ onAnswer(false) }, enabled = !answering) { Text(stringResource(R.string.request_refuse)) }
    }

@Composable
private fun countWords(counts: AgentPlanCounts): String = listOf(
    R.plurals.request_episodes to counts.episodes,
    R.plurals.request_adds to counts.adds,
    R.plurals.request_updates to counts.updates,
    R.plurals.request_removes to counts.removes
).filter { (_, count) -> count > 0 }
    .map { (words, count) -> pluralStringResource(words, count, count) }
    .joinToString(" · ")

/** What came of it, or null while it waits. */
@Composable
private fun endedWords(status: Status): String? = when (status) {
    Status.applied -> R.string.request_applied
    Status.denied -> R.string.request_denied
    Status.stale -> R.string.request_stale
    Status.expired -> R.string.request_expired
    Status.pending, Status.unknown -> null
}?.let { stringResource(it) }
