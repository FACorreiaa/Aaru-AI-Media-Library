package app.aaru.feature.home

import app.aaru.data.CallResult
import app.aaru.rules.MOST_PICTURES
import app.aaru.shelf.SharingAsk

/** Why a capture was not sent, or a picture not taken. */
internal sealed interface CaptureProblem {
    data object TooLong : CaptureProblem

    data object Unreadable : CaptureProblem

    data class NotSent(val why: CallResult.Failure) : CaptureProblem
}

/**
 * The composer, but for its text.
 *
 * @property pictures the JPEGs that are sent, instead of the text when there are any.
 * @property reading what was picked is being made ready.
 * @property asking the question about AI sharing, which what was typed waits for.
 */
internal data class CaptureState(
    val pictures: List<ByteArray> = emptyList(),
    val reading: Boolean = false,
    val sending: Boolean = false,
    val problem: CaptureProblem? = null,
    val asking: SharingAsk? = null
) {
    val busy: Boolean get() = reading || sending

    /** How many more go with it. */
    val room: Int get() = MOST_PICTURES - pictures.size
}

/** [onPick] opens the photo picker, and [onRemove] takes a picture off by its place. */
internal class CaptureCallbacks(
    val onPick: () -> Unit = {},
    val onRemove: (Int) -> Unit = {},
    val onSend: () -> Unit = {}
)
