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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruTheme
import app.aaru.design.ToastHost
import app.aaru.feature.calendar.CalendarPlaces
import app.aaru.feature.calendar.CalendarRoute
import app.aaru.feature.discover.DiscoverPlaces
import app.aaru.feature.discover.DiscoverRoute
import app.aaru.feature.discover.KindPlaces
import app.aaru.feature.discover.KindRoute
import app.aaru.feature.home.BeyondHome
import app.aaru.feature.home.HomePlaces
import app.aaru.feature.home.HomeRoute
import app.aaru.feature.library.LibraryPlaces
import app.aaru.feature.library.LibraryRoute
import app.aaru.feature.library.LibraryView
import app.aaru.feature.library.NowGroupRoute
import app.aaru.feature.lists.ListPlaces
import app.aaru.feature.lists.ListRoute
import app.aaru.feature.lists.ListsRoute
import app.aaru.feature.settings.AccountRoute
import app.aaru.feature.settings.DeleteAccountRoute
import app.aaru.feature.settings.MorePlaces
import app.aaru.feature.settings.MoreScreen
import app.aaru.feature.settings.SharingRoute
import app.aaru.feature.settings.YourDataRoute
import app.aaru.rules.MediaKind
import java.util.UUID
import kotlin.math.roundToInt

/**
 * The signed-in frame: a bottom bar on a phone, a rail or drawer on a wider window, chosen by
 * the window's size as the Apple app's `.sidebarAdaptable` tabs are. Each tab keeps its own screens
 * while another is open, and back from a tab's first screen goes Home. [onSearch] is told what is searched
 * for. [home] and [discover] are those tabs' own screens, which a test can stand in for.
 */
@Composable
fun AaruShell(
    onSearch: (Search) -> Unit,
    modifier: Modifier = Modifier,
    home: @Composable (HomePlaces) -> Unit = { HomeRoute(it) },
    discover: @Composable (DiscoverPlaces) -> Unit = { DiscoverRoute(it) }
) {
    var selected by rememberSaveable { mutableStateOf(AppTab.Home) }
    var askedStatus by rememberSaveable { mutableStateOf<LibraryStatus?>(null) }
    var askedKind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    val said = remember { SnackbarHostState() }
    val stacks = AppTab.entries.associateWith { tab -> key(tab) { rememberNavBackStack(TabStart(tab)) } }
    val onRemoved = rememberSaysRemoved(said) { stacks.getValue(selected).open(History) }
    val between = BetweenTabs(
        onSearch = onSearch,
        onRemoved = onRemoved,
        onLibrary = { view ->
            askedStatus = view?.status
            askedKind = view?.kind
            stacks.getValue(AppTab.Library).toStart()
            selected = AppTab.Library
        },
        onCalendar = {
            stacks.getValue(AppTab.Calendar).toStart()
            selected = AppTab.Calendar
        },
        asked = { askedStatus?.let { LibraryView(it, askedKind) } },
        onAsked = { askedStatus = null }
    )
    val entries = stacks.mapValues { (tab, stack) ->
        key(tab) { rememberEntries(stack) { screens(stack, between, home, discover) } }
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

/** What a tab's screens reach outside their own tab. [asked] is what another tab wants the library opened on. */
private class BetweenTabs(
    val onSearch: (Search) -> Unit,
    val onRemoved: (String) -> Unit,
    val onLibrary: (LibraryView?) -> Unit,
    val onCalendar: () -> Unit,
    val asked: () -> LibraryView?,
    val onAsked: () -> Unit
)

private fun screens(
    stack: NavBackStack<NavKey>,
    between: BetweenTabs,
    home: @Composable (HomePlaces) -> Unit,
    discover: @Composable (DiscoverPlaces) -> Unit
) = entryProvider<NavKey> {
    entry<TabStart> { (tab) ->
        when (tab) {
            AppTab.Home -> home(homePlaces(stack, between))

            AppTab.Library -> LibraryRoute(
                LibraryPlaces(
                    onSearch = { between.onSearch(Search()) },
                    onLists = { stack.open(ListsPage) },
                    onGroup = { group, kind, backlog -> stack.open(NowPage(group, kind, backlog)) },
                    onOpen = { stack.open(TitlePage(it.toString())) },
                    onHistory = { stack.open(History) },
                    onImport = { stack.open(ImportsPage) }
                ),
                asked = between.asked(),
                onAsked = between.onAsked
            )

            AppTab.More -> MoreScreen(
                MorePlaces(
                    onKind = { stack.open(KindPage(it)) },
                    onImport = { stack.open(ImportsPage) },
                    onHistory = { stack.open(History) },
                    onData = { stack.open(YourDataPage) },
                    onAccount = { stack.open(AccountPage) }
                )
            )

            AppTab.Calendar -> CalendarRoute(
                CalendarPlaces(
                    onOpen = { stack.open(TitlePage(it.toString())) },
                    onSearch = { between.onSearch(Search()) }
                )
            )

            AppTab.Discover -> discover(
                DiscoverPlaces(
                    onOpen = { stack.open(TitlePage(it.toString())) },
                    onHit = { stack.open(CatalogTitle(it)) },
                    onSearch = { between.onSearch(Search()) }
                )
            )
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
    kindPages(stack, between)
    lists(stack, between.onSearch)
    imports(stack, between.onSearch)
    entry<AccountPage> { AccountRoute({ stack.close() }, onDelete = { stack.open(DeleteAccountPage) }) }
    entry<DeleteAccountPage> { DeleteAccountRoute({ stack.close() }, onExport = { stack.open(YourDataPage) }) }
    entry<YourDataPage> { YourDataRoute({ stack.close() }, onSharing = { stack.open(SharingPage) }) }
    entry<SharingPage> { SharingRoute({ stack.close() }) }
    pages(stack, between.onRemoved)
}

private fun homePlaces(stack: NavBackStack<NavKey>, between: BetweenTabs) = HomePlaces(
    onOpen = { stack.open(TitlePage(it.toString())) },
    onHit = { stack.open(CatalogTitle(it)) },
    onGroup = { group, kind, backlog -> stack.open(NowPage(group, kind, backlog)) },
    onList = { stack.openList(it) },
    onImport = { stack.openImport(it) },
    beyond = BeyondHome(
        onLibrary = { status -> between.onLibrary(status?.let { LibraryView(it) }) },
        onCalendar = between.onCalendar,
        onSearch = { between.onSearch(Search()) },
        onHistory = { stack.open(History) }
    )
)

private fun EntryProviderScope<NavKey>.kindPages(stack: NavBackStack<NavKey>, between: BetweenTabs) =
    entry<KindPage> { (kind) ->
        val places = remember(stack, between, kind) {
            KindPlaces(
                onBack = { stack.close() },
                onOpen = { stack.open(TitlePage(it.toString())) },
                onHit = { stack.open(CatalogTitle(it)) },
                onSearch = { between.onSearch(Search()) },
                onLibrary = { between.onLibrary(LibraryView(it, kind)) },
                onImport = { stack.openImport(it) }
            )
        }
        KindRoute(kind, places)
    }

internal fun EntryProviderScope<NavKey>.lists(stack: NavBackStack<NavKey>, onSearch: (Search) -> Unit) {
    entry<ListsPage> {
        ListsRoute(
            onBack = { stack.close() },
            onOpen = { stack.openList(it) },
            onHistory = { stack.open(History) }
        )
    }
    entry<ListPage> { page ->
        val id = remember(page) { UUID.fromString(page.id) }
        val places = remember(stack, id, onSearch) {
            ListPlaces(
                onBack = { stack.close() },
                onOpen = { stack.open(TitlePage(it.toString())) },
                onHit = { stack.open(CatalogTitle(it)) },
                onAddTitles = { onSearch(Search(list = page.id)) },
                onHistory = { stack.open(History) }
            )
        }
        ListRoute(id, places)
    }
}

/** The list, or with null all of them. */
private fun NavBackStack<NavKey>.openList(id: UUID?) = open(if (id == null) ListsPage else ListPage(id.toString()))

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
internal fun TabName(tab: AppTab) {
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
        AaruShell(onSearch = {}, home = { TabName(AppTab.Home) })
    }
}
