package app.aaru.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ImportJob
import app.aaru.design.AaruSpace
import app.aaru.design.SectionTitle
import app.aaru.shelf.CaptureCard
import app.aaru.shelf.RequestCard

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
