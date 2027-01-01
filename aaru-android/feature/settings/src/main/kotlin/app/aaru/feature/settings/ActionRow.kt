package app.aaru.feature.settings

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.Action
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.CompactOutlineButton
import app.aaru.design.Muted
import app.aaru.design.R as Design
import java.time.Duration
import java.time.Instant

/** What happened, by whom and when, and Undo. [waits]: an undo is on its way, this one's when [undoing]. */
@Composable
internal fun ActionRow(
    action: Action,
    now: Instant,
    undoing: Boolean,
    waits: Boolean,
    modifier: Modifier = Modifier,
    onUndo: () -> Unit
) {
    val undone = action.undoneAt != null
    val colors = AaruTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.medium),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(action.icon),
            contentDescription = null,
            tint = if (undone) colors.muted else colors.accent
        )
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { },
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
        ) {
            Text(
                action.summary,
                color = if (undone) colors.muted else colors.ink,
                textDecoration = if (undone) TextDecoration.LineThrough else null
            )
            val facts = listOfNotNull(
                byline(action),
                ago(action.createdAt.toInstant(), now),
                if (undone) stringResource(Design.string.said_undone) else null
            )
            Muted(facts.joinToString(BETWEEN))
        }
        if (undoing) {
            val busy = stringResource(Design.string.working)
            CircularProgressIndicator(
                Modifier
                    .size(24.dp)
                    .semantics { contentDescription = busy },
                strokeWidth = 2.dp
            )
        } else if (action.canUndo) {
            val says = stringResource(R.string.history_undo_this, action.summary)
            CompactOutlineButton(onUndo, Modifier.semantics { contentDescription = says }, enabled = !waits) {
                Text(stringResource(Design.string.undo))
            }
        }
    }
}

/** Who made it: a connected app by its name, an import, Aaru, or the user. */
@Composable
private fun byline(action: Action): String = action.agentName ?: stringResource(
    when {
        action.kind == "import" -> R.string.history_import
        action.actor == Action.Actor.user -> R.string.history_you
        action.actor == Action.Actor.agent -> R.string.history_aaru
        else -> R.string.history_connection
    }
)

/** "5 minutes ago", "Yesterday", and the date after a week. */
@Composable
private fun ago(at: Instant, now: Instant): String = if (Duration.between(at, now) < Duration.ofMinutes(1)) {
    stringResource(R.string.history_just_now)
} else {
    DateUtils.getRelativeTimeSpanString(at.toEpochMilli(), now.toEpochMilli(), DateUtils.MINUTE_IN_MILLIS).toString()
}

/** The server names the write, and may name one this version does not know: that is a change too. */
@get:DrawableRes
private val Action.icon: Int
    get() = when (kind) {
        "add", "onboarding" -> R.drawable.ic_added
        "remove" -> R.drawable.ic_removed
        "list" -> R.drawable.ic_list
        "import" -> R.drawable.ic_imported
        "plan" -> R.drawable.ic_planned
        "undo" -> R.drawable.ic_undone
        else -> R.drawable.ic_changed
    }
