package app.aaru.shelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.ListSummary
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import java.util.UUID

/** Picks lists for one title: a tap adds it, and a new list can be made on the spot. Shown while [model] has a title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AddToListSheet(model: AddToListViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    if (state.title == null) return
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(model::close, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
        AddToListContent(state, onAdd = model::add, onNew = { model.name(asks = true) }, onRetry = model::retry)
    }
    state.naming?.let { ListNameDialog(it, onSave = model::create, onCancel = { model.name(asks = false) }) }
}

@Composable
public fun AddToListContent(
    state: AddToListState,
    onAdd: (UUID) -> Unit,
    onNew: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = AaruSpace.large)
    ) {
        SectionTitle(
            stringResource(R.string.list_add_title, state.title?.name.orEmpty()),
            Modifier.padding(horizontal = AaruSpace.xxlarge, vertical = AaruSpace.small)
        )
        SheetAction(Design.drawable.ic_add, stringResource(R.string.list_new_ellipsis), enabled = true, onClick = onNew)
        val lists = state.index.lists
        val why = state.index.problem.takeUnless { state.index.loading }
        when {
            lists != null -> lists.forEach {
                ListLine(it, it.id in state.holding, it.id in state.working) { onAdd(it.id) }
            }

            why != null -> Problem(why) {
                TextButton(onRetry) { Text(stringResource(Design.string.try_again)) }
            }

            else -> Box(Modifier.fillMaxWidth().padding(AaruSpace.large), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.problem?.let { Problem(it) }
    }
}

@Composable
private fun Problem(why: CallResult.Failure, action: @Composable () -> Unit = {}) {
    Column(Modifier.padding(horizontal = AaruSpace.xxlarge, vertical = AaruSpace.small)) {
        Text(
            failureWords(why),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = AaruTheme.colors.danger
        )
        action()
    }
}

/** A tap adds the title. A list that has it says so, and takes no tap. */
@Composable
private fun ListLine(list: ListSummary, holds: Boolean, working: Boolean, onAdd: () -> Unit) {
    val says = when {
        holds -> stringResource(R.string.list_has_it)
        working -> stringResource(Design.string.adding)
        else -> null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !holds && !working, role = Role.Button, onClick = onAdd)
            .semantics { says?.let { stateDescription = it } }
            .heightIn(min = 56.dp)
            .padding(horizontal = AaruSpace.xxlarge, vertical = AaruSpace.medium),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.large),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(list.name, Modifier.weight(1f))
        when {
            holds -> Icon(
                painterResource(Design.drawable.ic_check),
                contentDescription = null,
                tint = AaruTheme.colors.accent
            )

            working -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}
