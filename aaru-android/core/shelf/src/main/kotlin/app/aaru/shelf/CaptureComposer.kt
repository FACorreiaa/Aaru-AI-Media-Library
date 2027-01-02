package app.aaru.shelf

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.CompactButton
import app.aaru.design.R as Design
import app.aaru.design.card
import java.util.UUID

/**
 * What a capture leads to: its review once it is taken, and before that the question about AI sharing when it is
 * needed. Beside the page and not in it, so it also comes when the composer was scrolled away.
 */
@Composable
public fun CaptureLeads(model: CaptureViewModel, onStarted: (UUID) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val open by rememberUpdatedState(onStarted)
    LaunchedEffect(model) { model.started.collect { open(it) } }
    state.asking?.let { AiSharingSheet(it, model::allow, model::notNow) }
}

/** The composer with the system's photo picker. [booksOnly]: it reads books and nothing else, and says so. */
@Composable
public fun Capturing(model: CaptureViewModel, modifier: Modifier = Modifier, booksOnly: Boolean = false) {
    val state by model.state.collectAsStateWithLifecycle()
    // The picker for several takes two at least.
    val several = rememberLauncherForActivityResult(PickMultipleVisualMedia(maxOf(2, state.room)), model::add)
    val one = rememberLauncherForActivityResult(PickVisualMedia()) { model.add(listOfNotNull(it)) }
    val pictures = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
    CaptureComposer(
        model.words,
        state,
        CaptureCallbacks(
            onPick = { if (state.room > 1) several.launch(pictures) else one.launch(pictures) },
            onRemove = model::remove,
            onSend = { model.send(booksOnly) }
        ),
        modifier,
        booksOnly
    )
}

/** The one composer: titles, a link or pictures, which become a plan to review. */
@Composable
public fun CaptureComposer(
    words: TextFieldState,
    state: CaptureState,
    on: CaptureCallbacks,
    modifier: Modifier = Modifier,
    booksOnly: Boolean = false
): Unit = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
    Column(Modifier.fillMaxWidth().staysOverTheKeyboard().card().padding(bottom = AaruSpace.small)) {
        if (state.pictures.isNotEmpty()) Pictures(state, on.onRemove)
        Words(words, state, booksOnly)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AaruSpace.small),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(on.onPick, enabled = !state.busy && state.room > 0) {
                Icon(painterResource(R.drawable.ic_photo), stringResource(R.string.capture_pick))
            }
            Send(state, state.pictures.isNotEmpty() || words.text.isNotBlank(), on.onSend)
        }
    }
    Text(
        problemWords(state.problem)
            ?: stringResource(if (booksOnly) R.string.capture_note_books else R.string.capture_note),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = if (state.problem == null) AaruTheme.colors.muted else AaruTheme.colors.danger,
        style = MaterialTheme.typography.bodyMedium
    )
}

/**
 * Keeps all of it in view while something in it is typed into. A page only follows the line being typed, which
 * leaves what is under it, as Send is, behind the keyboard.
 */
@Composable
private fun Modifier.staysOverTheKeyboard(): Modifier {
    val whole = remember { BringIntoViewRequester() }
    var typing by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(typing, height, keyboard) {
        if (typing && keyboard > 0) {
            // The page takes the keyboard's new height in this frame's layout.
            withFrameNanos { }
            whole.bringIntoView()
        }
    }
    return bringIntoViewRequester(whole)
        .onFocusChanged { typing = it.hasFocus }
        .onSizeChanged { height = it.height }
}

@Composable
private fun Words(words: TextFieldState, state: CaptureState, booksOnly: Boolean) {
    val label = stringResource(R.string.capture_label)
    val hint = if (state.pictures.isEmpty()) {
        if (booksOnly) R.string.capture_hint_books else R.string.capture_hint
    } else {
        if (booksOnly) R.string.capture_hint_books_pictures else R.string.capture_hint_pictures
    }
    TextField(
        words,
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
        enabled = !state.sending && state.pictures.isEmpty(),
        placeholder = { Text(stringResource(hint)) },
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            disabledPlaceholderColor = AaruTheme.colors.muted
        )
    )
}

@Composable
private fun Send(state: CaptureState, hasSomething: Boolean, onSend: () -> Unit) {
    val working = stringResource(Design.string.working)
    CompactButton(
        onSend,
        Modifier
            .heightIn(min = 48.dp)
            .semantics { if (state.busy) stateDescription = working },
        enabled = hasSomething && !state.busy
    ) {
        if (state.busy) {
            CircularProgressIndicator(Modifier.size(20.dp), color = AaruTheme.colors.muted, strokeWidth = 2.dp)
        } else {
            Text(stringResource(R.string.capture_send))
        }
    }
}

@Composable
private fun Pictures(state: CaptureState, onRemove: (Int) -> Unit) = Row(
    Modifier
        .horizontalScroll(rememberScrollState())
        .padding(start = AaruSpace.large, top = AaruSpace.medium, end = AaruSpace.large),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)
) {
    state.pictures.forEachIndexed { index, jpeg ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(jpeg)
            IconButton({ onRemove(index) }, enabled = !state.busy) {
                Icon(painterResource(Design.drawable.ic_close), stringResource(R.string.capture_remove))
            }
        }
    }
}

@Composable
private fun Picture(jpeg: ByteArray) = Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.small)) {
    // An eighth of what is sent is enough here, and quickly read.
    val small = remember(jpeg) {
        val options = BitmapFactory.Options().apply { inSampleSize = 8 }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)?.asImageBitmap()
    }
    small?.let { Image(it, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
}

@Composable
private fun problemWords(problem: CaptureProblem?): String? = when (problem) {
    null -> null
    CaptureProblem.TooLong -> stringResource(R.string.capture_too_long)
    CaptureProblem.Unreadable -> stringResource(R.string.capture_unreadable)
    is CaptureProblem.NotSent -> failureWords(problem.why)
}
