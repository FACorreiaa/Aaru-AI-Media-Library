package app.aaru.shelf

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.MediaType
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.design.RemoveDialog
import app.aaru.rules.canMarkWatched
import kotlinx.coroutines.launch

/** What can be done with one title from the shelf, without opening its page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun TitleSheet(
    title: ShelfTitle,
    pending: Boolean,
    onMarkWatched: () -> Unit,
    onList: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit
) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    var asksRemove by remember { mutableStateOf(false) }
    val finish = { then: () -> Unit ->
        then()
        scope.launch { sheet.hide() }.invokeOnCompletion { onClose() }
        Unit
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = AaruTheme.colors.paper) {
        TitleSheetContent(
            title,
            pending,
            onMarkWatched = { finish(onMarkWatched) },
            onList = { finish(onList) },
            onRemove = { asksRemove = true }
        )
    }
    if (asksRemove) {
        RemoveDialog(
            title.entry.title.title,
            onRemove = {
                asksRemove = false
                finish(onRemove)
            },
            onCancel = { asksRemove = false }
        )
    }
}

@Composable
public fun TitleSheetContent(
    title: ShelfTitle,
    pending: Boolean,
    onMarkWatched: () -> Unit,
    onList: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = AaruSpace.large)
    ) {
        TitleRow(title, taps = null, Modifier.padding(horizontal = AaruSpace.large, vertical = AaruSpace.small))
        if (title.entry.canMarkWatched) {
            val words = if (title.entry.title.type == MediaType.movie) {
                R.string.now_mark_watched
            } else {
                R.string.item_mark_show
            }
            SheetAction(Design.drawable.ic_check, stringResource(words), !pending, onClick = onMarkWatched)
        }
        SheetAction(
            Design.drawable.ic_lists,
            stringResource(Design.string.add_to_list),
            enabled = true,
            onClick = onList
        )
        SheetAction(
            Design.drawable.ic_delete,
            stringResource(R.string.item_remove),
            !pending,
            AaruTheme.colors.danger,
            onRemove
        )
    }
}

/** One thing a sheet offers, across its whole width. */
@Composable
public fun SheetAction(
    @DrawableRes icon: Int,
    text: String,
    enabled: Boolean,
    color: Color = AaruTheme.colors.ink,
    onClick: () -> Unit
) {
    val tint = if (enabled) color else AaruTheme.colors.muted
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = AaruSpace.xxlarge, vertical = AaruSpace.medium),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.large),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint)
        Text(text, color = tint)
    }
}
