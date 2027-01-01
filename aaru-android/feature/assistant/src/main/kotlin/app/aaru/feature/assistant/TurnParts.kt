package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.AgentPlan
import app.aaru.data.assistant.Asked
import app.aaru.design.AaruSpace
import app.aaru.design.CompactButton
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.card
import app.aaru.rules.hit
import app.aaru.shelf.CardSizes
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.CatalogPoster
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.RequestCard
import java.util.UUID

/** What came with a reply's words, in the iPhone's order. Only what the server sent: one change, or a plan. */
@Composable
internal fun TurnParts(asked: Asked, state: CardState, on: PartCallbacks) {
    val parts = asked.reply.parts
    Sources(parts.sources.orEmpty(), on.onPage)
    val cards = parts.titles.orEmpty().mapNotNull { CatalogCard.of(it.hit, state.library, state.pending) }
    if (cards.isNotEmpty()) Titles(cards, on.titles)
    asked.plan?.let { plan -> key(plan.id) { Plan(plan, state, on) } }
    val roadmap = parts.roadmap
    val review = parts.importId?.let { id -> { on.onImport(id) } }
    if (roadmap != null) {
        RoadmapCard(roadmap, review)
    } else if (review != null) {
        CompactButton(review) { Text(stringResource(R.string.assistant_review_import)) }
    }
    parts.actionId?.let { Change(parts.actionSummary, it, state, on.onUndo) }
}

@Composable
private fun Titles(cards: List<CatalogCard>, taps: CatalogTaps) {
    val width = CardSizes.of(LocalWindowInfo.current.containerDpSize.width).poster
    LazyRow(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        items(cards) { CatalogPoster(it, taps, Modifier.width(width)) }
    }
}

/** One that was taken back no longer says that it was applied. */
@Composable
private fun Plan(plan: AgentPlan, state: CardState, on: PartCallbacks) {
    val applied = plan.actionId?.let(UUID::fromString)
    if (applied != null && applied in state.chat.undone) {
        Muted(stringResource(Design.string.said_undone))
    } else {
        RequestCard(plan, plan.id in state.pending, { on.onAnswer(plan, it) }, on.onHistory)
    }
}

/** What the turn changed, and its Undo. It stays with the turn: a misread question can change something at once. */
@Composable
private fun Change(summary: String?, action: UUID, state: CardState, onUndo: (UUID) -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .card()
        .padding(start = AaruSpace.large, end = AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    if (action in state.chat.undone) {
        Muted(stringResource(Design.string.said_undone), Modifier.padding(vertical = AaruSpace.medium))
    } else {
        Text(
            summary ?: stringResource(R.string.assistant_changed),
            Modifier
                .weight(1f)
                .padding(vertical = AaruSpace.medium)
        )
        TextButton({ onUndo(action) }, enabled = action !in state.pending) {
            Text(stringResource(Design.string.undo), fontWeight = FontWeight.SemiBold)
        }
    }
}
