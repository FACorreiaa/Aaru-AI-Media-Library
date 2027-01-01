package app.aaru.feature.discover

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.R as Design
import app.aaru.design.Segments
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
        topBar = { DiscoverBar(on.onSearch) },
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
            when (section) {
                DiscoverSection.Today -> Today(state.today, state.known, words, on)
                DiscoverSection.OnAir -> OnAir(state.onAir, state.known, on)
                DiscoverSection.Seasons -> Seasons(state.seasons, state.known, on)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverBar(onSearch: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                stringResource(R.string.discover_page_title),
                Modifier.semantics { heading() },
                fontWeight = FontWeight.SemiBold
            )
        },
        actions = {
            AskAaruButton("discover")
            IconButton(onSearch) {
                Icon(painterResource(Design.drawable.ic_search), stringResource(R.string.discover_search))
            }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}
