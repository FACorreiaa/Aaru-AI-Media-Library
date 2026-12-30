package app.aaru.feature.discover

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
        modifier.imePadding(),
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

/** The size at which the longest of [names] fits [room]: a button's own, or smaller where large text would be cut. */
@Composable
private fun fitting(names: List<String>, room: Dp): TextUnit {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val longest = names.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
    return with(LocalDensity.current) {
        // In pixels, because large text does not grow by the same factor at every size.
        val fits = (room.toPx() / longest).coerceAtMost(1f)
        if (fits < 1f) (style.fontSize.toPx() * fits).toSp() else style.fontSize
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
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        val row = (maxWidth - AaruSpace.large * 2).coerceAtMost(WIDEST)
        val names = DiscoverSection.entries.map { sectionWords(it) }
        val size = fitting(names, row / names.size - BESIDE_A_NAME)
        SingleChoiceSegmentedButtonRow(
            Modifier
                .padding(horizontal = AaruSpace.large, vertical = AaruSpace.xsmall)
                .widthIn(max = WIDEST)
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
                ) { Text(names[index], fontSize = size, maxLines = 1) }
            }
        }
    }
}

private val WIDEST = 420.dp

/** What a segment keeps free: its own padding, and its outline. */
private val BESIDE_A_NAME = 28.dp
