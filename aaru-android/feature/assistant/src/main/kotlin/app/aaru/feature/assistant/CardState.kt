package app.aaru.feature.assistant

import app.aaru.data.assistant.AssistantState
import app.aaru.shelf.SharingAsk

/**
 * What the card shows. [needsSharing]: nothing may be sent until the user allows AI data sharing (PRV-002).
 * [asking] is that question with its answer on the way, and [reviewing] that it was opened over an old chat.
 */
internal data class CardState(
    val chat: AssistantState = AssistantState(),
    val needsSharing: Boolean = false,
    val asking: SharingAsk = SharingAsk(),
    val reviewing: Boolean = false
) {
    /** In place of the chat; beside an old one only when asked for, so that one can still be read. */
    val asksSharing: Boolean get() = needsSharing && (reviewing || chat.turns.isEmpty())
}

internal data class CardCallbacks(
    /** Whether the question was taken. */
    val onSend: (String) -> Boolean = { false },
    val onNewChat: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onAllow: () -> Unit = {},
    val onNotNow: () -> Unit = {},
    val onReview: () -> Unit = {}
)

/** What the server reads in one question, in characters as it counts them. */
internal fun isTooLong(question: String): Boolean = question.trim().let { it.codePointCount(0, it.length) } > LONGEST

private const val LONGEST = 4000
