package app.aaru.feature.discover

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.design.BarRow
import app.aaru.design.KindMenu
import app.aaru.design.MediaChoice
import app.aaru.design.SearchButton
import app.aaru.design.Segments
import app.aaru.design.TabBar
import app.aaru.design.ToastHost

/** What is out there, the same for everyone, to add from without typing: today, by channel, or by season. */
@Composable
internal fun DiscoverScreen(
    section: DiscoverSection,
    state: DiscoverState,
    toasts: SnackbarHostState,
    on: DiscoverCallbacks,
    modifier: Modifier = Modifier
) {
    // It stays while another view is open.
    val words = rememberTextFieldState()
    Scaffold(
        modifier.imePadding(),
        topBar = { TabBar(stringResource(R.string.discover_page_title), "discover") },
        floatingActionButton = { SearchButton(stringResource(R.string.discover_search), on.onSearch) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Column(Modifier.padding(inside).fillMaxSize()) {
            Segments(
                DiscoverSection.entries.map { it to sectionWords(it) },
                section,
                on.onSection,
                stringResource(R.string.discover_view)
            )
            BarRow { KindMenu(MediaChoice.of(state.kind), on.today.onKind, hasSports = state.hasSports) }
            when (section) {
                DiscoverSection.Today -> Today(state.today.of(state.kind), state.known, words, on)
                DiscoverSection.OnAir -> OnAir(state.onAir, state.known, on)
                DiscoverSection.Seasons -> Seasons(state.seasons, state.known, on)
            }
        }
    }
}
