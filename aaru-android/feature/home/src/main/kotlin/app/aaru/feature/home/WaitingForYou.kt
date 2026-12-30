package app.aaru.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.Owl
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.card
import app.aaru.rules.captured
import app.aaru.rules.isWorking
import app.aaru.shelf.captureWords
import app.aaru.shelf.importName
import app.aaru.shelf.importStateWords

/** What does nothing until the user says yes: the captures being read or with a plan, and agents' [requests]. */
@Composable
internal fun WaitingForYou(
    captures: List<ImportJob>,
    requests: RequestsState,
    to: HomePlaces,
    onAnswer: (AgentPlan, Boolean) -> Unit,
    modifier: Modifier = Modifier
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
    SectionTitle(stringResource(R.string.waiting_title))
    captures.forEach { CaptureCard(it) { to.onImport(it.id) } }
    requests.requests.forEach { plan ->
        key(plan.id) {
            RequestCard(plan, plan.id in requests.answering, { onAnswer(plan, it) }, to.beyond.onHistory)
        }
    }
}

@Composable
private fun CaptureCard(job: ImportJob, onOpen: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .card()
        .clickable(onClick = onOpen)
        .padding(AaruSpace.large),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
        Muted(importName(job), small = true)
        val plan = job.captured
        if (plan == null) {
            Muted(importStateWords(job))
        } else {
            Text(captureWords(plan), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
            Muted(stringResource(R.string.waiting_note))
        }
    }
    if (job.isWorking) {
        // The words beside it say what Aaru does.
        Owl(Modifier.height(44.dp).clearAndSetSemantics { })
    } else {
        Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = AaruTheme.colors.muted)
    }
}
