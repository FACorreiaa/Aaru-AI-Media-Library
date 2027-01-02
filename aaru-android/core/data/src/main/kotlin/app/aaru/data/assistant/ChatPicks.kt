package app.aaru.data.assistant

import android.content.Context
import android.net.Uri
import app.aaru.data.imports.CapturePictures
import app.aaru.data.imports.ImportFiles
import app.aaru.data.imports.PickedFile
import app.aaru.data.imports.PickedPicture
import app.aaru.data.imports.displayName
import app.aaru.data.session.attempt
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** What was picked, ready to send: one file, or the pieces of a tall picture; or why not. */
internal sealed interface ChatPick {
    class Ready(val parts: List<Part>) : ChatPick

    data class Problem(val why: ChatFileProblem) : ChatPick

    /** [name] is null for pasted text. */
    class Part(val name: String?, val bytes: ByteArray)
}

internal interface ChatPicks {
    suspend fun read(picked: Uri, isPhoto: Boolean): ChatPick
}

/** The app that has the file says what it is called and what is in it, and may fail to. */
internal class DeviceChatPicks @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val pictures: CapturePictures,
    private val files: ImportFiles
) : ChatPicks {
    override suspend fun read(picked: Uri, isPhoto: Boolean): ChatPick {
        val isPicture = isPhoto || attempt { context.contentResolver.getType(picked) }?.startsWith("image/") == true
        val name = if (isPhoto) null else attempt { context.displayName(picked) }?.takeIf { it.isNotBlank() }
        return if (isPicture) picture(picked, name?.substringBeforeLast('.') ?: PICTURE) else file(picked, name)
    }

    private suspend fun picture(picked: Uri, name: String): ChatPick = when (val picture = pictures.read(picked)) {
        PickedPicture.TooLong -> ChatPick.Problem(ChatFileProblem.PictureTooLong)

        PickedPicture.Unreadable -> ChatPick.Problem(ChatFileProblem.PictureUnreadable)

        is PickedPicture.Read -> {
            val count = picture.jpegs.size
            // The name must say what the bytes are now, or the server refuses it.
            ChatPick.Ready(
                picture.jpegs.mapIndexed { at, jpeg ->
                    ChatPick.Part(if (count > 1) "$name (${at + 1} of $count).jpg" else "$name.jpg", jpeg)
                }
            )
        }
    }

    private suspend fun file(picked: Uri, name: String?): ChatPick = when (val file = files.read(picked, LARGEST)) {
        is PickedFile.Read -> ChatPick.Ready(listOf(ChatPick.Part(name ?: FILE, file.file.bytes)))
        PickedFile.TooLarge, PickedFile.Unreadable -> ChatPick.Problem(ChatFileProblem.NotRead(name))
    }

    /** The names are the server's to read, and the iPhone app's. */
    private companion object {
        /** What the server takes at most: a listening history. */
        const val LARGEST = 24 shl 20
        const val PICTURE = "Picture"

        /** A file with no name is a pasted text to the server. */
        const val FILE = "File"
    }
}
