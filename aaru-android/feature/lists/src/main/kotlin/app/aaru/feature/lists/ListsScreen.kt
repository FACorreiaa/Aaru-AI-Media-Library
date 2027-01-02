package app.aaru.feature.lists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ListSummary
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.CompactButton
import app.aaru.design.FilterField
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.R as Design
import app.aaru.design.ToastHost
import app.aaru.shelf.ListNameDialog
import app.aaru.shelf.R as Shelf
import app.aaru.shelf.failureWords

/** Every list by name (APP-006), to open, rename or delete, and the way to a new one. */
@Composable
internal fun ListsScreen(
    state: ListsState,
    words: TextFieldState,
    toasts: SnackbarHostState,
    on: ListsCallbacks,
    modifier: Modifier = Modifier
) {
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val lists = state.index.lists
    Scaffold(
        modifier.imePadding(),
        topBar = {
            ListsBar(stringResource(R.string.lists_title), on.onBack) {
                AskAaruButton("lists")
                IconButton({ on.onName(Naming()) }) {
                    Icon(painterResource(Design.drawable.ic_add), stringResource(Shelf.string.list_new))
                }
            }
        },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Refreshing(state.index.loading, on.onRefresh, Modifier.padding(inside)) {
            when {
                lists == null -> NotHere(
                    state.index.problem.takeUnless { state.index.loading },
                    stringResource(R.string.lists_failed),
                    on.onRefresh
                )

                lists.isEmpty() -> Filling {
                    OwlMessage(stringResource(R.string.lists_empty_title), stringResource(R.string.lists_empty_body)) {
                        CompactButton({ on.onName(Naming()) }) { Text(stringResource(Shelf.string.list_new)) }
                    }
                }

                else -> LazyColumn(
                    Modifier.widthIn(max = WIDEST).fillMaxHeight().align(Alignment.TopCenter),
                    contentPadding = PaddingValues(bottom = AaruSpace.large)
                ) {
                    item("above") {
                        Column {
                            state.index.problem?.let { Behind(it) }
                            FilterField(
                                words,
                                stringResource(R.string.lists_filter),
                                Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
                            )
                        }
                    }
                    items(state.matching, key = { it.id.toString() }) { list ->
                        ListLine(list, on, onDelete = { deleting = list.id.toString() }, Modifier.animateItem())
                    }
                    if (state.matching.isEmpty()) item("nothing") { NoResults(state.words) }
                }
            }
        }
    }
    lists?.find { it.id.toString() == deleting }?.let { list ->
        DeleteDialog(list.name, onCancel = { deleting = null }) {
            deleting = null
            on.onDelete(list)
        }
    }
    state.naming?.let { ListNameDialog(it.saving, on.onSave, onCancel = { on.onName(null) }, name = it.list?.name) }
}

@Composable
private fun ListLine(list: ListSummary, on: ListsCallbacks, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.lists_open)) { on.onOpen(list) }
            .heightIn(min = 64.dp)
            .padding(start = AaruSpace.large, end = AaruSpace.xsmall),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(Design.drawable.ic_lists), contentDescription = null, tint = AaruTheme.colors.accent)
        Column(Modifier.weight(1f).padding(vertical = AaruSpace.medium)) {
            Text(
                list.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Muted(pluralStringResource(R.plurals.lists_titles, list.itemCount, list.itemCount))
        }
        Box {
            IconButton({ menu = true }) {
                Icon(painterResource(Design.drawable.ic_more), stringResource(R.string.lists_more, list.name))
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.lists_rename)) },
                    onClick = {
                        menu = false
                        on.onName(Naming(list))
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.lists_delete), color = AaruTheme.colors.danger) },
                    onClick = {
                        menu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun DeleteDialog(name: String, onCancel: () -> Unit, onDelete: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.lists_delete_title, name)) },
    text = { Text(stringResource(R.string.lists_delete_body)) },
    confirmButton = {
        TextButton(onDelete) { Text(stringResource(R.string.lists_delete_confirm), color = AaruTheme.colors.danger) }
    },
    dismissButton = { TextButton(onCancel) { Text(stringResource(Design.string.cancel)) } }
)
