package app.aaru.data.assistant

import android.net.Uri
import app.aaru.api.ChatAttached
import app.aaru.api.ChatProblem
import app.aaru.api.generated.models.ChatAttachment
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/**
 * A file for the next question. [name] is null for pasted text, and empty until the file has been opened. [sent] is
 * null until the server has read it.
 */
public data class ChatFile(val id: UUID, val name: String?, val sent: ChatAttached.Done? = null) {
    public val read: ChatAttachment? get() = sent?.file
}

/** Why a file did not go with the others. */
public sealed interface ChatFileProblem {
    public data object TooMany : ChatFileProblem

    /** Not to be opened, or larger than any file Aaru reads. */
    public data class NotRead(val name: String?) : ChatFileProblem

    public data object PictureTooLong : ChatFileProblem

    public data object PictureUnreadable : ChatFileProblem

    /** The server's own reason. */
    public data class Refused(val name: String?, val why: ChatProblem) : ChatFileProblem
}

public data class ChatFilesState(val files: List<ChatFile> = emptyList(), val problem: ChatFileProblem? = null) {
    /** The question waits for it. */
    public val isReading: Boolean get() = files.any { it.sent == null }
    public val room: Int get() = (MOST - files.size).coerceAtLeast(0)

    public companion object {
        /** In one question; the server holds the same limit. */
        public const val MOST: Int = 5
    }
}

/**
 * The files the next question carries (ASK-010; iOS: `AssistantFiles`). Each goes to the chat as soon as it is
 * picked, so it can say what the server read it as. Closing the card keeps them.
 */
public interface ChatFiles {
    public val state: StateFlow<ChatFilesState>

    /**
     * Pictures are made smaller, as a capture's are; anything else goes as it is. Nothing is opened or sent without
     * a yes to AI sharing (PRV-002). [arePhotos]: from the photo picker, whose names say nothing.
     */
    public fun add(picked: List<Uri>, arePhotos: Boolean = false)

    /** A paste too long to be a question. False when it is not taken, as when there is no room for it. */
    public fun addText(text: String): Boolean

    public fun remove(id: UUID)
}
