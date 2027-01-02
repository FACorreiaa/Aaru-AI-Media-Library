package app.aaru.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.InvitePreview.Relationship
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitleSummary
import app.aaru.design.AaruSpace
import app.aaru.design.LoadFailed
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.Owl
import app.aaru.design.OwlMessage
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.SwitchRow
import app.aaru.design.label
import app.aaru.rules.MediaKind
import app.aaru.rules.ShareLoadFailure
import app.aaru.rules.called
import app.aaru.rules.kind
import app.aaru.shelf.failureWords

/** Who sent the invite and the title it carries, then one tap to become friends. */
@Composable
internal fun InvitePage(state: InviteState, on: InviteCallbacks) {
    val preview = state.preview
    val accepted = state.accepted
    when {
        accepted != null -> Accepted(accepted, preview?.title, on.onClose)

        preview != null -> when (preview.relationship) {
            Relationship.self ->
                OwlMessage(stringResource(R.string.invite_own), stringResource(R.string.invite_own_body))

            Relationship.friend -> OwlMessage(
                stringResource(R.string.invite_already, preview.inviter.called),
                stringResource(R.string.invite_already_body)
            )

            else -> Letter(preview, state, on)
        }

        state.failed == ShareLoadFailure.Missing ->
            OwlMessage(stringResource(R.string.invite_missing), stringResource(R.string.invite_missing_body))

        state.failed != null ->
            LoadFailed(stringResource(R.string.invite_failed), stringResource(Design.string.offline), on.onRetry)

        else -> Loading()
    }
}

@Composable
private fun Accepted(accepted: InviteRedemption, title: TitleSummary?, onClose: () -> Unit) {
    val said = if (accepted.titleAdded && title != null) {
        val status = stringResource(LibraryStatus.wishlist.label(title.kind))
        stringResource(R.string.invite_done_title_body, title.title, status)
    } else {
        stringResource(R.string.invite_done_body)
    }
    OwlMessage(stringResource(R.string.invite_done, accepted.friend.called), said) {
        MainButton(stringResource(R.string.invite_close), onClose)
    }
}

@Composable
private fun Letter(preview: InvitePreview, state: InviteState, on: InviteCallbacks) {
    val handle = rememberTextFieldState()
    val from = preview.inviter.called
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)) {
        Owl(Modifier.align(Alignment.CenterHorizontally).height(112.dp).clearAndSetSemantics { })
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Text(
                stringResource(R.string.invite_title, from),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            "@${preview.inviter.handle}".takeIf { it != from }?.let { Muted(it) }
        }
        preview.title?.let { Offer(it, state.addTitle, enabled = !state.working, on.onAddTitle) }
        if (state.needsHandle) HandleField(handle, from, state.problem) { on.onAccept(handle.text.toString()) }
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            MainButton(
                stringResource(R.string.invite_accept, from),
                { on.onAccept(handle.text.toString()) },
                working = state.working
            )
            (state.problem as? InviteProblem.NotSaved)?.let { Problem(failureWords(it.why)) }
            Muted(stringResource(R.string.invite_private), lines = Int.MAX_VALUE)
        }
    }
}

/** The title in the sender's voice, and the choice to plan it. A kind added later has no shelf to plan it on. */
@Composable
private fun Offer(title: TitleSummary, adds: Boolean, enabled: Boolean, onAdd: (Boolean) -> Unit) {
    val kind = title.kind
    Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.large)) {
        kind?.let { Poster(title.posterUrl, it, Modifier.width(80.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            Text(
                stringResource(R.string.share_quoted, pleaWords(title.title, kind)),
                style = MaterialTheme.typography.titleMedium,
                fontStyle = FontStyle.Italic
            )
            val status = stringResource(LibraryStatus.wishlist.label(kind))
            SwitchRow(stringResource(R.string.invite_add, status), adds, enabled = enabled, onChange = onAdd)
        }
    }
}

@Composable
private fun pleaWords(title: String, kind: MediaKind?): String = stringResource(
    when (kind) {
        MediaKind.Book, MediaKind.Manga -> R.string.invite_read
        MediaKind.Music -> R.string.invite_listen
        MediaKind.Film, MediaKind.Show, MediaKind.Anime, null -> R.string.invite_watch
    },
    title
)

@Composable
private fun HandleField(typed: TextFieldState, from: String, problem: InviteProblem?, onDone: () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
        Text(stringResource(R.string.invite_handle_why, from), fontWeight = FontWeight.SemiBold)
        val wrong = when (problem) {
            InviteProblem.NoHandle -> R.string.invite_handle_none
            InviteProblem.BadHandle -> R.string.invite_handle_bad
            is InviteProblem.NotSaved, null -> null
        }
        OutlinedTextField(
            typed,
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.invite_handle)) },
            prefix = { Text("@") },
            supportingText = wrong?.let { { Problem(stringResource(it)) } },
            isError = wrong != null,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done
            ),
            onKeyboardAction = { onDone() }
        )
    }
