package app.aaru.feature.assistant

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import app.aaru.data.assistant.ChatFiles

/** The system's pickers, which need no permission. [room]: how many more files the question takes. */
@Composable
internal fun rememberFilePicking(room: Int, files: ChatFiles): FileCallbacks {
    // The picker for several takes two at least.
    val several = rememberLauncherForActivityResult(PickMultipleVisualMedia(maxOf(2, room))) { files.add(it, true) }
    val one = rememberLauncherForActivityResult(PickVisualMedia()) { files.add(listOfNotNull(it), true) }
    val documents = rememberLauncherForActivityResult(OpenMultipleDocuments()) { files.add(it) }
    val pictures = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
    return FileCallbacks(
        onPhotos = { if (room > 1) several.launch(pictures) else one.launch(pictures) },
        // An export's type is whatever the app that made it says: the server reads what is in it.
        onFiles = { documents.launch(arrayOf("*/*")) },
        onDropped = { files.add(it) },
        onText = files::addText,
        onRemove = files::remove
    )
}

/** Files dragged from the app beside this one, or a picture pasted or sent by the keyboard. Words go in the field. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.takesFiles(isOpen: Boolean, onDropped: (List<Uri>) -> Unit): Modifier {
    val takes by rememberUpdatedState(isOpen)
    val drop by rememberUpdatedState(onDropped)
    val listener = remember {
        ReceiveContentListener { content ->
            val files = mutableListOf<Uri>()
            val rest = if (takes) {
                content.consume { item ->
                    item.uri?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }?.let(files::add) ?: false
                }
            } else {
                content
            }
            if (files.isNotEmpty()) drop(files)
            rest
        }
    }
    return contentReceiver(listener)
}
