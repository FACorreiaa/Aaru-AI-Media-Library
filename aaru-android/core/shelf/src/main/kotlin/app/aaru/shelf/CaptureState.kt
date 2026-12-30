package app.aaru.shelf

import app.aaru.data.CallResult
import app.aaru.rules.MOST_PICTURES

/** Why a capture was not sent, or a picture not taken. */
public sealed interface CaptureProblem {
    public data object TooLong : CaptureProblem

    public data object Unreadable : CaptureProblem

    public data class NotSent(public val why: CallResult.Failure) : CaptureProblem
}

/**
 * The composer, but for its text.
 *
 * @property pictures the JPEGs that are sent, instead of the text when there are any.
 * @property reading what was picked is being made ready.
 * @property asking the question about AI sharing, which what was typed waits for.
 */
public data class CaptureState(
    public val pictures: List<ByteArray> = emptyList(),
    public val reading: Boolean = false,
    public val sending: Boolean = false,
    public val problem: CaptureProblem? = null,
    public val asking: SharingAsk? = null
) {
    public val busy: Boolean get() = reading || sending

    /** How many more go with it. */
    public val room: Int get() = MOST_PICTURES - pictures.size
}

/** [onPick] opens the photo picker, and [onRemove] takes a picture off by its place. */
public class CaptureCallbacks(
    public val onPick: () -> Unit = {},
    public val onRemove: (Int) -> Unit = {},
    public val onSend: () -> Unit = {}
)
