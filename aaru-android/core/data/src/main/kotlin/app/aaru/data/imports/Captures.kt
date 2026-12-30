package app.aaru.data.imports

import android.net.Uri
import app.aaru.api.generated.models.ImportJob
import app.aaru.data.CallResult
import app.aaru.rules.Capture

/** Pasted text, a link or pictures, which the server makes an import of to review (AG-006). */
public interface Captures {
    /**
     * It is under way when this returns, also when the screen that asked is gone. With [booksOnly] the server
     * reads books and nothing else (BOOK-001).
     */
    public suspend fun send(capture: Capture, booksOnly: Boolean = false): CallResult<CaptureAnswer>
}

public sealed interface CaptureAnswer {
    public data class Started(val job: ImportJob) : CaptureAnswer

    /** Nothing was read: the user has not allowed AI sharing, or no longer does (PRV-002). */
    public data object SharingNeeded : CaptureAnswer
}

public sealed interface PickedPicture {
    /** The JPEGs it sends: one, or the pieces of a tall one from the top down. */
    public class Read(public val jpegs: List<ByteArray>) : PickedPicture

    /** It would take more pieces than a capture sends. */
    public data object TooLong : PickedPicture

    public data object Unreadable : PickedPicture
}

/** Makes what the system's photo picker gave ready to send. */
public interface CapturePictures {
    public suspend fun read(picked: Uri): PickedPicture
}
