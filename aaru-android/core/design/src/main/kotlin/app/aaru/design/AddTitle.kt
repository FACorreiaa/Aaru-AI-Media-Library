package app.aaru.design

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.MediaKind
import app.aaru.rules.addableStatuses

/**
 * The button that adds a title from the catalog, which [look] draws. A tap adds it as planned; holding
 * offers the other statuses, and a list with [onList], and TalkBack names both.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
public fun AddTitle(
    title: String,
    kind: MediaKind,
    onAdd: (LibraryStatus) -> Unit,
    modifier: Modifier = Modifier,
    onList: (() -> Unit)? = null,
    look: @Composable () -> Unit
) {
    var chooses by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val planned = stringResource(LibraryStatus.wishlist.label(kind))
    val says = stringResource(R.string.add_title, title, planned)
    Box(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.add_other),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    chooses = true
                },
                onClick = { onAdd(LibraryStatus.wishlist) }
            )
            .semantics { contentDescription = says }
            .defaultMinSize(48.dp, 48.dp),
        contentAlignment = Alignment.Center
    ) {
        look()
        DropdownMenu(chooses, { chooses = false }) {
            addableStatuses.forEach { status ->
                DropdownMenuItem(
                    text = { Text(stringResource(status.label(kind))) },
                    onClick = {
                        chooses = false
                        onAdd(status)
                    }
                )
            }
            onList?.let { open ->
                AddToListItem {
                    chooses = false
                    open()
                }
            }
        }
    }
}

/** "Add to a list…", apart from the statuses above it: a title on a list is not in the library for it. */
@Composable
public fun AddToListItem(onClick: () -> Unit) {
    HorizontalDivider(color = AaruTheme.colors.line)
    DropdownMenuItem(text = { Text(stringResource(R.string.add_to_list)) }, onClick = onClick)
}
