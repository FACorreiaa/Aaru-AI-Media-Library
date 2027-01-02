package app.aaru.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruAbout
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.StaysAtStart
import app.aaru.design.ToastHost
import app.aaru.design.icon
import app.aaru.design.label
import app.aaru.rules.MediaKind

/** Finds a title in the catalogs and adds it (APP-004). */
@Composable
internal fun SearchScreen(
    state: SearchState,
    text: TextFieldState,
    focus: FocusRequester,
    toasts: SnackbarHostState,
    on: SearchCallbacks,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier.imePadding(),
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { inside ->
        Box(
            Modifier
                .padding(inside)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.widthIn(max = 720.dp)) {
                SearchField(state.query.kind, text, focus, on.onClose)
                state.into?.let {
                    Muted(
                        stringResource(R.string.search_into, it.words),
                        Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
                    )
                }
                state.row?.let {
                    val name = if (it.year == null) {
                        it.title
                    } else {
                        stringResource(R.string.search_row_name, it.title, it.year)
                    }
                    Muted(
                        stringResource(R.string.search_for_row, name),
                        Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
                    )
                }
                ChoiceStrip(
                    choices = listOf(Choice<MediaKind?>(null, stringResource(Design.string.kind_all))) +
                        MediaKind.entries.map { Choice(it, stringResource(it.label)) },
                    selected = state.query.kind,
                    onSelect = on.onKind,
                    label = stringResource(R.string.search_kinds)
                )
                val list = rememberLazyListState()
                StaysAtStart(list, listOf(state.problem, state.incomplete, state.hits.firstOrNull()?.key))
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = list,
                    contentPadding = PaddingValues(bottom = AaruSpace.large)
                ) {
                    results(state, on)
                }
            }
            if (state.searching && state.hits.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
}

private const val SCREEN = "search"

private fun LazyListScope.results(state: SearchState, on: SearchCallbacks) {
    // While it is asked again, the last failure has nothing to say.
    state.problem?.takeIf { !state.searching }?.let { problem ->
        item("problem") {
            Column {
                Note(words(problem), AaruTheme.colors.danger)
                TextButton(on.onRetry, Modifier.padding(horizontal = AaruSpace.xsmall)) {
                    Text(stringResource(Design.string.try_again))
                }
            }
        }
    }
    if (state.incomplete) {
        item("incomplete") { Note(state.notice ?: stringResource(R.string.search_incomplete), AaruTheme.colors.muted) }
    }
    items(state.hits, key = { it.key }, contentType = { "hit" }) { HitRow(it, state, on) }
    when {
        state.query.kind == null && state.query.asks && (!state.searching || state.hits.isNotEmpty()) ->
            item("elsewhere") { SearchElsewhere(state.query.text, state.nothingFound, on.onKind) }

        state.nothingFound -> item("nothing") {
            OwlMessage(
                stringResource(R.string.search_no_results, state.query.text),
                stringResource(R.string.search_no_results_body)
            ) { if (state.mayAskAaru) AskAaruAbout(state.query.text, SCREEN) }
        }
    }
    if (state.endsWithAsk) {
        item("ask") { AskAaruAbout(state.query.text, SCREEN, Modifier.padding(horizontal = AaruSpace.xsmall)) }
    }
}

@Composable
private fun words(problem: CallResult.Failure): String = when (problem) {
    CallResult.Offline -> stringResource(Design.string.offline)
    is CallResult.Refused -> problem.message ?: stringResource(R.string.search_unavailable)
}

@Composable
private fun Note(text: String, color: Color) {
    Text(
        text,
        Modifier
            .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = color,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun SearchField(kind: MediaKind?, text: TextFieldState, focus: FocusRequester, onClose: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val prompt = when (kind) {
        MediaKind.Book -> R.string.search_prompt_book
        MediaKind.Manga -> R.string.search_prompt_manga
        MediaKind.Music -> R.string.search_prompt_music
        else -> R.string.search_prompt
    }
    Row(
        Modifier.padding(
            start = AaruSpace.xsmall,
            top = AaruSpace.small,
            end = AaruSpace.large,
            bottom = AaruSpace.xsmall
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClose) { Icon(painterResource(Design.drawable.ic_back), stringResource(R.string.search_close)) }
        OutlinedTextField(
            state = text,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
            placeholder = { Text(stringResource(prompt)) },
            trailingIcon = if (text.text.isEmpty()) {
                null
            } else {
                {
                    IconButton({ text.clearText() }) {
                        Icon(painterResource(Design.drawable.ic_close), stringResource(R.string.search_clear))
                    }
                }
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            onKeyboardAction = { keyboard?.hide() },
            shape = CircleShape
        )
    }
}

/** Manga, books and music are searched on their own: their catalogs are slow, and noisy in a mix. */
@Composable
private fun SearchElsewhere(text: String, first: Boolean, onKind: (MediaKind?) -> Unit) {
    Column(
        Modifier.padding(vertical = AaruSpace.small),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
    ) {
        if (first) Note(stringResource(R.string.search_none_of_all), AaruTheme.colors.muted)
        listOf(MediaKind.Manga, MediaKind.Book, MediaKind.Music).forEach { kind ->
            TextButton({ onKind(kind) }, Modifier.padding(horizontal = AaruSpace.xsmall)) {
                Icon(painterResource(kind.icon), contentDescription = null, Modifier.padding(end = AaruSpace.small))
                Text(stringResource(R.string.search_elsewhere, stringResource(kind.label), text))
            }
        }
    }
}
