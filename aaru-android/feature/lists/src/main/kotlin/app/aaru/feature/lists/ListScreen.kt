package app.aaru.feature.lists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.CompactButton
import app.aaru.design.FilterField
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.rules.RoadmapSection
import app.aaru.shelf.R as Shelf
import java.util.UUID

/** One list: its titles in order, or by step when Aaru planned it. */
@Composable
internal fun ListScreen(
    state: ListState,
    words: TextFieldState,
    toasts: SnackbarHostState,
    on: ListCallbacks,
    modifier: Modifier = Modifier
) {
    val view = rememberListView()
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val list = state.list
    Scaffold(
        modifier.imePadding(),
        topBar = { ListBar(list, view, words, on) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Refreshing(state.loading, on.onRefresh, Modifier.padding(inside)) {
            when {
                list == null -> NotHere(
                    state.problem.takeUnless { state.loading },
                    stringResource(R.string.list_failed),
                    on.onRefresh
                )

                list.isEmpty -> Filling {
                    OwlMessage(stringResource(R.string.list_empty_title), stringResource(R.string.list_empty_body)) {
                        CompactButton(on.onAddTitles) { Text(stringResource(R.string.list_add_titles)) }
                    }
                }

                else -> Titles(state, list, view, words, RowTaps(on.members) { opened = it.id.toString() })
            }
        }
    }
    list?.members?.find { it.id.toString() == opened }?.let { member ->
        // Up and down mean something only where every title is seen in order.
        val order = list.members.takeIf { view.steps(list) == null && state.words.isBlank() }
        MemberSheet(member, order, on.members, onClose = { opened = null })
    }
}

/** How the list is looked at: by step, when it has them, and whether it is being edited. */
@Stable
private class ListView(bySteps: MutableState<Boolean>, editing: MutableState<Boolean>) {
    var bySteps by bySteps
    var editing by editing

    /** What shows, when that is the steps. */
    fun steps(list: OpenList): List<RoadmapSection>? = list.steps?.takeIf { bySteps }

    /** The steps are not edited, and there is nothing to edit on an empty list. */
    fun canEdit(list: OpenList): Boolean = steps(list) == null && list.members.isNotEmpty()

    fun edits(list: OpenList): Boolean = editing && canEdit(list)
}

@Composable
private fun rememberListView(): ListView {
    val bySteps = rememberSaveable { mutableStateOf(true) }
    val editing = rememberSaveable { mutableStateOf(false) }
    return remember(bySteps, editing) { ListView(bySteps, editing) }
}

@Composable
private fun ListBar(list: OpenList?, view: ListView, words: TextFieldState, on: ListCallbacks) =
    ListsBar(list?.name ?: stringResource(R.string.list_untitled), on.onBack) {
        AskAaruButton("lists")
        if (list != null && view.canEdit(list)) {
            val edits = view.edits(list)
            TextButton({
                // A row is moved among all of them, not among those that match.
                words.clearText()
                view.editing = !edits
            }) { Text(stringResource(if (edits) R.string.list_done else R.string.list_edit)) }
        }
        // Also of a list without steps, which is drawn in its order (GRAPH-004).
        if (list != null && list.members.isNotEmpty()) {
            IconButton(on.onGraph) {
                Icon(painterResource(Design.drawable.ic_graph), stringResource(R.string.list_graph))
            }
        }
        IconButton(on.onAddTitles, enabled = list != null) {
            Icon(painterResource(Design.drawable.ic_add), stringResource(R.string.list_add_titles))
        }
    }

@Composable
private fun BoxScope.Titles(state: ListState, list: OpenList, view: ListView, words: TextFieldState, taps: RowTaps) =
    Column(Modifier.widthIn(max = WIDEST).align(Alignment.TopCenter)) {
        val steps = view.steps(list)
        val above: @Composable () -> Unit = {
            if (list.steps != null) ViewSwitch(view.bySteps) { view.bySteps = it }
            state.problem?.let { Behind(it) }
        }
        when {
            steps != null -> ListSteps(state, list, steps, taps, above)

            view.edits(list) -> {
                above()
                EditedOrder(state, list.members, taps.members)
            }

            else -> Order(state, list.matching, taps) {
                above()
                FilterField(
                    words,
                    stringResource(R.string.list_filter),
                    Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
                )
            }
        }
    }

@Composable
private fun ViewSwitch(bySteps: Boolean, onChange: (Boolean) -> Unit) = ChoiceStrip(
    choices = listOf(
        Choice(true, stringResource(R.string.list_steps)),
        Choice(false, stringResource(R.string.list_order))
    ),
    selected = bySteps,
    onSelect = onChange,
    label = stringResource(R.string.list_view)
)

@Composable
private fun Order(state: ListState, members: List<Member>, taps: RowTaps, above: @Composable () -> Unit) = LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = AaruSpace.xxlarge)
) {
    item("above") { Column { above() } }
    items(members, key = { it.id.toString() }) { TappedRow(it, state, taps, Modifier.animateItem()) }
    if (members.isEmpty()) item("nothing") { NoResults(state.words) }
}

/** The row, with [more] under what it says of the title, and Add at its end when it is not in the library. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TappedRow(
    member: Member,
    state: ListState,
    taps: RowTaps,
    modifier: Modifier = Modifier,
    more: @Composable ColumnScope.() -> Unit = {}
) = Row(
    modifier
        .fillMaxWidth()
        .combinedClickable(
            onClickLabel = stringResource(Shelf.string.library_open_title),
            onLongClickLabel = stringResource(Shelf.string.library_open_actions),
            onLongClick = { taps.onMore(member) },
            onClick = { taps.members.onOpen(member) }
        )
        .padding(horizontal = AaruSpace.large),
    verticalAlignment = Alignment.CenterVertically
) {
    MemberRow(member, state.now, Modifier.weight(1f), more)
    if (member.entry == null) {
        AddMember(member, member.id in state.pending) { taps.members.onAdd(member, it) }
    }
}

/** The list being edited: a tap takes a title off, and its handle moves it. */
@Composable
private fun EditedOrder(state: ListState, members: List<Member>, on: MemberCallbacks) {
    val scroll = rememberLazyListState()
    val reorder = rememberReorder(scroll, members)
    LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = AaruSpace.xxlarge)) {
        items(reorder.rows ?: members, key = { it.id.toString() }) { member ->
            val moves = moves(member, members, on)
            Row(
                Modifier
                    .reordered(member, reorder, this)
                    .fillMaxWidth()
                    .background(if (reorder.dragged == member.id) AaruTheme.colors.surface else AaruTheme.colors.paper)
                    .semantics { customActions = moves },
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton({ on.onRemove(member) }, enabled = member.id !in state.pending) {
                    Icon(
                        painterResource(Design.drawable.ic_minus),
                        stringResource(R.string.list_remove_this, member.item.title.title),
                        tint = AaruTheme.colors.danger
                    )
                }
                MemberRow(member, state.now, Modifier.weight(1f))
                Box(
                    Modifier
                        .size(48.dp)
                        .dragsRow(member, members, reorder, on.onMove),
                    contentAlignment = Alignment.Center
                ) {
                    // TalkBack moves it by the row's own actions.
                    Icon(painterResource(Design.drawable.ic_drag), null, tint = AaruTheme.colors.muted)
                }
            }
        }
    }
}

/** One place up, and one down: what a drag does, for whoever does not drag. */
@Composable
private fun moves(member: Member, members: List<Member>, on: MemberCallbacks): List<CustomAccessibilityAction> {
    val up = stringResource(R.string.list_move_up)
    val down = stringResource(R.string.list_move_down)
    val at = members.indexOfFirst { it.id == member.id }
    return listOfNotNull(
        members.getOrNull(at - 1)?.let { above ->
            CustomAccessibilityAction(up) {
                on.onMove(member, above.id)
                true
            }
        },
        members.getOrNull(at + 1)?.let {
            CustomAccessibilityAction(down) {
                on.onMove(member, members.getOrNull(at + 2)?.id)
                true
            }
        }
    )
}
