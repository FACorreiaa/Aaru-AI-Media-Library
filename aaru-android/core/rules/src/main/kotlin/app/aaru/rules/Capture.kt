package app.aaru.rules

import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportJob.State
import java.net.URI
import java.net.URISyntaxException

/** What one capture sends (AG-006). */
public sealed interface Capture {
    public data class Text(val text: String) : Capture

    /** To a title in a catalog. The server reads the address, and never opens it. */
    public data class Link(val url: String) : Capture

    /** JPEGs, [MOST_PICTURES] at most. */
    public class Pictures(public val jpegs: List<ByteArray>) : Capture
}

/** What one capture sends at most; the server holds the same limit. */
public const val MOST_PICTURES: Int = 5

/** Text and pictures are read by the model, so they wait for the user's yes (PRV-002). A link never is. */
public val Capture.goesToModel: Boolean get() = this !is Capture.Link

/** A link alone goes as a link, and anything else as text. Null when nothing was typed. */
public fun captureOf(typed: String): Capture? {
    val text = typed.trim()
    return when {
        text.isEmpty() -> null
        text.isLink -> Capture.Link(text)
        else -> Capture.Text(text)
    }
}

private val String.isLink: Boolean
    get() = try {
        val address = URI(this)
        address.scheme?.lowercase() in setOf("http", "https") && !address.host.isNullOrEmpty()
    } catch (_: URISyntaxException) {
        false
    }

/** A piece of a picture, across its whole width. */
public data class PictureSlice(val top: Int, val height: Int) {
    val end: Int get() = top + height
}

/**
 * Where to cut a picture: a tall screenshot shrunk whole could not be read (BOOK-002). It stays whole up to
 * 12:5. The pieces are 11:5 and share a tenth, so a line cut at one edge is whole in the next.
 */
public fun pictureSlices(width: Int, height: Int): List<PictureSlice> {
    if (width <= 0 || height * SHORT <= width * WHOLE) return listOf(PictureSlice(0, height))
    val piece = width * PIECE / SHORT
    val shared = piece / SHARED
    return (0 until height - shared step piece - shared).map { PictureSlice(it, minOf(piece, height - it)) }
}

private const val SHORT = 5
private const val WHOLE = 12
private const val PIECE = 11
private const val SHARED = 10

/** Being read, or a plan to approve. */
public val ImportJob.isWaitingCapture: Boolean get() = isCapture && isUnderWay

/** What a capture's plan comes to. */
public sealed interface Captured {
    /** [picks]: the titles Aaru could not tell, which the user has to find. */
    public data class Found(val adds: Int, val picks: Int) : Captured

    public data object AllThere : Captured

    public data object NothingChosen : Captured
}

/** Null when there is no plan to approve: not yet, or no more. */
public val ImportJob.captured: Captured?
    get() {
        val adds = stats.created + stats.updated
        return when {
            state != State.planned -> null
            adds > 0 || stats.unmatched > 0 -> Captured.Found(adds, stats.unmatched)
            stats.skipped > 0 -> Captured.AllThere
            else -> Captured.NothingChosen
        }
    }
