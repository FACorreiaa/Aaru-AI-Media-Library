package app.aaru.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.aaru.R
import app.aaru.design.AaruTheme
import app.aaru.design.Toast
import app.aaru.design.ToastHost
import app.aaru.design.show
import app.aaru.feature.library.LibraryRoute
import app.aaru.feature.library.NowGroupRoute
import app.aaru.feature.title.TitleRoute
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The signed-in frame: a bottom bar on a phone, a rail or drawer on a wider window, chosen by
 * the window's size as the Apple app's `.sidebarAdaptable` tabs are. Each tab keeps its own screens
 * while another is open, and back from a tab's first screen goes Home. A tab whose screens have not
 * been built yet shows its name.
 */
@Composable
fun AaruShell(onSearch: () -> Unit, modifier: Modifier = Modifier) {
    var selected by rememberSaveable { mutableStateOf(AppTab.Home) }
    val said = remember { SnackbarHostState() }
    val words = LocalResources.current
    val scope = rememberCoroutineScope()
    // The page that removed it has closed, so what is under it says so.
    val onRemoved = { title: String ->
        scope.launch { said.show(Toast(words.getString(R.string.removed, title))) }
        Unit
    }
    val stacks = AppTab.entries.associateWith { tab -> key(tab) { rememberNavBackStack(TabStart(tab)) } }
    val entries = stacks.mapValues { (tab, stack) ->
        key(tab) { rememberEntries(stack) { screens(stack, onSearch, onRemoved) } }
    }
    val stack = stacks.getValue(selected)
    NavigationSuiteScaffold(
        modifier = modifier,
        navigationSuiteItems = {
            AppTab.entries.forEach { tab ->
                item(
                    selected = tab == selected,
                    // The open tab again goes back to its first screen.
                    onClick = { if (tab == selected) stack.toStart() else selected = tab },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = { TabLabel(stringResource(tab.label)) }
                )
            }
        }
    ) {
        val under = if (selected == AppTab.Home) emptyList() else entries.getValue(AppTab.Home)
        Box(Modifier.overTheTabs()) {
            NavDisplay(
                entries = under + entries.getValue(selected),
                onBack = { if (stack.size > 1) stack.close() else selected = AppTab.Home }
            )
            ToastHost(said, Modifier.align(Alignment.BottomCenter))
        }
    }
}

private fun screens(stack: NavBackStack<NavKey>, onSearch: () -> Unit, onRemoved: (String) -> Unit) =
    entryProvider<NavKey> {
        entry<TabStart> { (tab) ->
            when (tab) {
                AppTab.Library -> LibraryRoute(
                    onSearch = onSearch,
                    onGroup = { group, kind, backlog -> stack.open(NowPage(group, kind, backlog)) },
                    onOpen = { stack.open(TitlePage(it.toString())) }
                )

                AppTab.Home, AppTab.Discover, AppTab.Calendar, AppTab.More -> TabName(tab)
            }
        }
        entry<NowPage> { (group, kind, backlog) ->
            NowGroupRoute(
                group,
                kind,
                backlog,
                onBack = { stack.close() },
                onOpen = { stack.open(TitlePage(it.toString())) }
            )
        }
        entry<TitlePage> { (id) ->
            TitleRoute(
                UUID.fromString(id),
                onBack = { stack.close() },
                onRemoved = { title ->
                    stack.close()
                    onRemoved(title)
                }
            )
        }
    }

/** Tells the screens inside how much of the window's foot the tabs take, which the keyboard then covers first. */
@Composable
private fun Modifier.overTheTabs(): Modifier {
    var tabs by remember { mutableIntStateOf(0) }
    return onGloballyPositioned { here ->
        tabs = (here.findRootCoordinates().size.height - here.boundsInRoot().bottom).roundToInt()
    }.consumeWindowInsets(WindowInsets(bottom = tabs))
}

private fun NavBackStack<NavKey>.toStart() {
    while (size > 1) removeAt(lastIndex)
}

@Composable
private fun TabName(tab: AppTab) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(tab.label), style = MaterialTheme.typography.headlineMedium)
    }
}

/**
 * A tab's name on one line. Five share a phone's width, so at large text sizes it grows only as far
 * as its tab has room, instead of breaking inside a word.
 */
@Composable
private fun TabLabel(name: String) {
    val size = LocalTextStyle.current.fontSize
    Text(
        name,
        autoSize = TextAutoSize.StepBased(minFontSize = size * SMALLEST_LABEL, maxFontSize = size),
        maxLines = 1,
        softWrap = false
    )
}

private const val SMALLEST_LABEL = 0.5f

@PreviewScreenSizes
@Preview
@Composable
private fun AaruShellPreview() {
    AaruTheme {
        AaruShell(onSearch = {})
    }
}
