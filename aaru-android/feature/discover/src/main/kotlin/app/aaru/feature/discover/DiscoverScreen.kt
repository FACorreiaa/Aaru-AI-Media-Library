package app.aaru.feature.discover

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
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
        modifier,
        topBar = { DiscoverBar(on.onSearch) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Column(Modifier.padding(inside).fillMaxSize()) {
            Sections(section, on.onSection)
            when (section) {
                DiscoverSection.Today -> Today(state.today, state.known, words, on)
                DiscoverSection.OnAir -> OnAir(state.onAir, state.known, on)
                DiscoverSection.Seasons -> Seasons(state.seasons, state.known, on)
            }
        }
    }
}

/** Smaller where large text would be cut off: a third of a small phone's width is all there is. */
@Composable
private fun SectionName(name: String) {
    val size = LocalTextStyle.current.fontSize
    Text(
        name,
        autoSize = TextAutoSize.StepBased(minFontSize = size * SMALLEST, maxFontSize = size),
        maxLines = 1
    )
}

private const val SMALLEST = 0.6f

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
            IconButton(onSearch) {
                Icon(painterResource(Design.drawable.ic_search), stringResource(R.string.discover_search))
            }
        },
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = AaruTheme.colors.paper)
    )
}

@Composable
private fun Sections(selected: DiscoverSection, onSelect: (DiscoverSection) -> Unit) {
    val label = stringResource(R.string.discover_view)
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        SingleChoiceSegmentedButtonRow(
            Modifier
                .padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .semantics { contentDescription = label }
        ) {
            DiscoverSection.entries.forEachIndexed { index, section ->
                SegmentedButton(
                    selected = section == selected,
                    onClick = { onSelect(section) },
                    shape = SegmentedButtonDefaults.itemShape(index, DiscoverSection.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = AaruTheme.colors.ink,
                        activeContentColor = AaruTheme.colors.paper,
                        activeBorderColor = AaruTheme.colors.ink,
                        inactiveBorderColor = AaruTheme.colors.lineStrong
                    ),
                    icon = {}
                ) { SectionName(sectionWords(section)) }
            }
        }
    }
}
