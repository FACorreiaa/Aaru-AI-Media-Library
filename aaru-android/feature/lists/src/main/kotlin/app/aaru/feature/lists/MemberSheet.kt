package app.aaru.feature.lists

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.shelf.SheetAction
import kotlinx.coroutines.launch

/** What can be done with a title on its list. In [order], when that is what is on screen, it also moves by one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberSheet(member: Member, order: List<Member>?, on: MemberCallbacks, onClose: () -> Unit) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val finish = { then: () -> Unit ->
        then()
        scope.launch { sheet.hide() }.invokeOnCompletion { onClose() }
        Unit
    }
    ModalBottomSheet(onClose, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
        MemberSheetContent(
            member,
            order,
            MemberCallbacks(
                onRemove = { finish { on.onRemove(it) } },
                onMove = { moved, before -> finish { on.onMove(moved, before) } }
            )
        )
    }
}

@Composable
internal fun MemberSheetContent(member: Member, order: List<Member>?, on: MemberCallbacks) = Column(
    Modifier
        .verticalScroll(rememberScrollState())
        .padding(bottom = AaruSpace.large)
) {
    SectionTitle(
        member.item.title.title,
        Modifier.padding(horizontal = AaruSpace.xxlarge, vertical = AaruSpace.small)
    )
    if (order != null) {
        val at = order.indexOfFirst { it.id == member.id }
        SheetAction(Design.drawable.ic_up, stringResource(R.string.list_move_up), enabled = at > 0) {
            on.onMove(member, order[at - 1].id)
        }
        SheetAction(Design.drawable.ic_down, stringResource(R.string.list_move_down), enabled = at < order.lastIndex) {
            on.onMove(member, order.getOrNull(at + 2)?.id)
        }
    }
    SheetAction(
        Design.drawable.ic_minus,
        stringResource(R.string.list_remove),
        enabled = true,
        color = AaruTheme.colors.danger
    ) { on.onRemove(member) }
}
