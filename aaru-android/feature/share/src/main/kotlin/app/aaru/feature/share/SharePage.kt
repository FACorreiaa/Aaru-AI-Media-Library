package app.aaru.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ShareKind
import app.aaru.api.generated.models.SharePreview
import app.aaru.api.generated.models.ShareSender
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.TitleDetail
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.LoadFailed
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.OutlineButton
import app.aaru.design.OwlMessage
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.label
import app.aaru.design.noun
import app.aaru.rules.MediaKind
import app.aaru.rules.ShareLoadFailure
import app.aaru.rules.called
import app.aaru.shelf.failureWords

/** What was shared, signed in or not: the same as the web's page at `/s/`[code]. */
@Composable
internal fun SharePage(code: String, state: ShareState, faces: SharedFaces, on: ShareCallbacks) {
    val preview = state.preview
    when {
        preview != null -> Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)) {
            preview.from?.let { Sender(it) }
            Shared(code, preview, state, faces, on)
            state.problem?.let { Problem(failureWords(it)) }
            if (state.noBrowser) Problem(stringResource(R.string.link_no_browser))
            TextButton({
                on.onWeb(ABOUT)
            }) { Text(stringResource(R.string.share_about), color = AaruTheme.colors.muted) }
        }

        state.failed == ShareLoadFailure.Missing ->
            OwlMessage(stringResource(R.string.share_missing), stringResource(R.string.share_missing_body))

        state.failed != null ->
            LoadFailed(stringResource(R.string.share_failed), stringResource(Design.string.offline), on.onRetry)

        else -> Loading()
    }
}

/** One of these, and only the one the server could give. A kind added later has none. */
@Composable
private fun Shared(code: String, preview: SharePreview, state: ShareState, faces: SharedFaces, on: ShareCallbacks) {
    val title = preview.title
    val event = preview.sportEvent
    val concert = preview.concert
    val list = preview.list
    when {
        preview.unavailable -> Away(preview.kind)

        title != null -> {
            TitleCard(title)
            TitleAction(title, preview, state, on)
        }

        event != null -> {
            faces.event(event)
            EventAction(event, state, on)
        }

        concert != null -> {
            faces.concert(concert, on.onWeb)
            if (!state.signedIn) {
                MainButton(stringResource(R.string.share_sign_in_concerts), { on.onSignIn(false) })
            }
        }

        list != null -> Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            SectionTitle(list.name)
            Muted(stringResource(R.string.share_list_body), lines = Int.MAX_VALUE)
            MainButton(stringResource(R.string.share_open_web), { on.onWeb("$ROADMAP$code") })
        }

        else -> Away(preview.kind)
    }
}

@Composable
private fun Away(kind: ShareKind) = OwlMessage(
    stringResource(
        when (kind) {
            ShareKind.sportEvent -> R.string.share_event_away
            ShareKind.concert -> R.string.share_concert_away
            else -> R.string.share_away
        }
    ),
    stringResource(R.string.share_away_body)
)

/** Only the sender and their friends are told who it is from. */
@Composable
private fun Sender(from: ShareSender) =
    Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(AaruSpace.xsmall)) {
        Text(stringResource(R.string.share_from, from.user.called), fontWeight = FontWeight.SemiBold)
        from.note?.takeIf { it.isNotBlank() }?.let {
            Text(stringResource(R.string.share_quoted, it), fontStyle = FontStyle.Italic)
        }
    }

@Composable
private fun TitleCard(title: TitleDetail) {
    val kind = MediaKind.of(title.type, title.isAnime)
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        if (kind != null) {
            Poster(title.posterUrl, kind, Modifier.width(if (kind == MediaKind.Music) 220.dp else 150.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
            Text(
                title.title,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            listOfNotNull(kind?.let { stringResource(it.noun) }, title.year?.toString(), title.byline)
                .filter { it.isNotBlank() }
                .ifEmpty { null }
                ?.let { Muted(it.joinToString(BETWEEN), lines = FACT_LINES) }
        }
        title.synopsis?.takeIf { it.isNotBlank() }?.let {
            Text(it, maxLines = SYNOPSIS_LINES, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TitleAction(title: TitleDetail, preview: SharePreview, state: ShareState, on: ShareCallbacks) {
    val kind = MediaKind.of(title.type, title.isAnime)
    val item = preview.libraryItemId
    when {
        item != null -> Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            val status = preview.status
            Muted(
                if (status == null) {
                    stringResource(Design.string.in_library)
                } else {
                    stringResource(R.string.share_in_library, stringResource(status.label(kind)))
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            OutlineButton(stringResource(R.string.share_open), { on.onTitle(item) })
        }

        !state.signedIn -> MainButton(stringResource(R.string.share_sign_in_title), { on.onSignIn(true) })

        // A kind added after this app was built has no shelf here.
        kind != null -> MainButton(
            stringResource(R.string.share_add, stringResource(LibraryStatus.wishlist.label(kind))),
            on.onAdd,
            working = state.adding
        )
    }
}

@Composable
private fun EventAction(event: SportEvent, state: ShareState, on: ShareCallbacks) {
    when {
        !state.signedIn -> MainButton(stringResource(R.string.share_sign_in_sports), { on.onSignIn(false) })
        state.hasSports -> MainButton(stringResource(R.string.share_open_sports), { on.onEvent(event.id) })
    }
}

@Composable
internal fun Problem(text: String) =
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = AaruTheme.colors.danger)

@Composable
internal fun Loading() = Box(Modifier.fillMaxWidth().heightIn(min = 240.dp), Alignment.Center) {
    val says = stringResource(R.string.link_loading)
    CircularProgressIndicator(Modifier.semantics { contentDescription = says })
}

private const val ABOUT = "https://aaruapp.com/"

/** The app does not claim this path yet (AND-072b), so it opens the browser. */
private const val ROADMAP = "https://aaruapp.com/r/"
private const val FACT_LINES = 3
private const val SYNOPSIS_LINES = 8
