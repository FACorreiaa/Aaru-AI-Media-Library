package app.aaru.feature.assistant

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.data.assistant.ChatFile
import app.aaru.data.assistant.ChatFileProblem
import app.aaru.data.assistant.ChatFilesState
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import java.util.UUID

/** The paperclip beside the field: photos or files. */
@Composable
internal fun Attach(enabled: Boolean, on: FileCallbacks) {
    var isOpen by remember { mutableStateOf(false) }
    fun choose(pick: () -> Unit): () -> Unit = {
        isOpen = false
        pick()
    }
    Box(Modifier.padding(bottom = AaruSpace.xsmall)) {
        IconButton({ isOpen = true }, enabled = enabled) {
            Icon(painterResource(Design.drawable.ic_attach), stringResource(R.string.assistant_attach))
        }
        DropdownMenu(isOpen, { isOpen = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.assistant_attach_photos)) }, choose(on.onPhotos))
            DropdownMenuItem({ Text(stringResource(R.string.assistant_attach_files)) }, choose(on.onFiles))
        }
    }
}

/** What goes with the next question, each with what Aaru read it as. */
@Composable
internal fun FileChips(files: List<ChatFile>, canRemove: Boolean, onRemove: (UUID) -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small)
) {
    files.forEach { file -> FileChip(file, canRemove) { onRemove(file.id) } }
}

@Composable
private fun FileChip(file: ChatFile, canRemove: Boolean, onRemove: () -> Unit) = Row(
    Modifier
        .border(1.dp, AaruTheme.colors.line, MaterialTheme.shapes.large)
        .padding(start = AaruSpace.medium),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    val name = fileName(file.name)
    if (file.read == null) {
        CircularProgressIndicator(Modifier.size(16.dp).clearAndSetSemantics { }, strokeWidth = 2.dp)
    }
    Column(
        Modifier
            .widthIn(max = 220.dp)
            .padding(vertical = AaruSpace.xsmall)
            .semantics(mergeDescendants = true) { }
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis
        )
        Text(
            file.read?.summary ?: stringResource(R.string.assistant_file_reading),
            color = AaruTheme.colors.muted,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    IconButton(onRemove, enabled = canRemove) {
        Icon(painterResource(Design.drawable.ic_close), stringResource(R.string.assistant_file_remove, name))
    }
}

@Composable
private fun fileName(name: String?): String = when {
    name == null -> stringResource(R.string.assistant_file_pasted)
    name.isEmpty() -> stringResource(R.string.assistant_file_unnamed)
    else -> name
}

@Composable
internal fun ChatFileProblem.words(): String = when (this) {
    ChatFileProblem.TooMany ->
        pluralStringResource(R.plurals.assistant_files_full, ChatFilesState.MOST, ChatFilesState.MOST)

    ChatFileProblem.PictureTooLong -> stringResource(R.string.assistant_picture_too_long)

    ChatFileProblem.PictureUnreadable -> stringResource(R.string.assistant_picture_unreadable)

    is ChatFileProblem.NotRead -> stringResource(R.string.assistant_file_unreadable, fileName(name.orEmpty()))

    is ChatFileProblem.Refused -> stringResource(R.string.assistant_file_refused, fileName(name), words(why))
}
