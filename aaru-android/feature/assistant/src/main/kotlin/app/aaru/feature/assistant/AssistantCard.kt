package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.data.assistant.Asked
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Owl
import app.aaru.design.R as Design
import app.aaru.shelf.AiSharingAsk

/** One chat with Aaru: who it is, the turns, and the field. It grows with the answer, and then the turns scroll. */
@Composable
internal fun AssistantCard(state: CardState, on: CardCallbacks, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().imePadding()) {
        Header(state.chat.turns.isNotEmpty(), on)
        if (state.asksSharing) {
            AiSharingAsk(state.asking, on.onAllow, on.onNotNow, Modifier.weight(1f, fill = false))
        } else {
            Turns(state.chat.turns, Modifier.weight(1f, fill = false))
            HorizontalDivider(color = AaruTheme.colors.line)
            if (state.needsSharing) SharingOff(on.onReview) else Composer(state.chat.isAnswering, on.onSend)
        }
    }

@Composable
private fun Header(hasTurns: Boolean, on: CardCallbacks) = Row(
    Modifier
        .fillMaxWidth()
        .padding(start = AaruSpace.large, end = AaruSpace.xsmall),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    Owl(
        Modifier
            .height(32.dp)
            .clearAndSetSemantics { }
    )
    Text(
        stringResource(R.string.assistant_name),
        Modifier
            .weight(1f)
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
    if (hasTurns) {
        IconButton(on.onNewChat) {
            Icon(painterResource(Design.drawable.ic_new_chat), stringResource(R.string.assistant_new_chat))
        }
    }
    IconButton(on.onClose) {
        Icon(painterResource(Design.drawable.ic_close), stringResource(R.string.assistant_close))
    }
}

@Composable
private fun Turns(turns: List<Asked>, modifier: Modifier = Modifier) = Column(
    modifier
        .fillMaxWidth()
        .verticalScroll(rememberPinnedScroll(turns.size))
        .padding(horizontal = AaruSpace.large)
        .padding(top = AaruSpace.xsmall, bottom = AaruSpace.medium),
    verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)
) {
    if (turns.isEmpty()) Text(stringResource(R.string.assistant_empty), color = AaruTheme.colors.muted)
    turns.forEach { Turn(it) }
}

@Composable
private fun SharingOff(onReview: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(stringResource(R.string.assistant_sharing_off), Modifier.weight(1f), color = AaruTheme.colors.muted)
    OutlinedButton(onReview) { Text(stringResource(R.string.assistant_sharing_review)) }
}
