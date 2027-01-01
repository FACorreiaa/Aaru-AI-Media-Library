package app.aaru.feature.assistant

import app.aaru.api.generated.models.AgentPlan
import app.aaru.data.assistant.AssistantState
import app.aaru.data.voice.VoiceState
import app.aaru.rules.LibraryIndex
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.SharingAsk
import java.util.UUID

/**
 * What the card shows. [needsSharing]: nothing may be sent until the user allows AI data sharing (PRV-002).
 * [asking] is that question with its answer on the way, and [reviewing] that it was opened over an old chat.
 * [library] says which of a reply's titles are in it, and [pending] the writes on their way. [voice]: see there.
 */
internal data class CardState(
    val chat: AssistantState = AssistantState(),
    val needsSharing: Boolean = false,
    val asking: SharingAsk = SharingAsk(),
    val reviewing: Boolean = false,
    val library: LibraryIndex = LibraryIndex(emptyList()),
    val pending: Set<UUID> = emptySet(),
    val voice: CardVoice = CardVoice()
) {
    /** In place of the chat; beside an old one only when asked for, so that one can still be read. */
    val asksSharing: Boolean get() = needsSharing && (reviewing || chat.turns.isEmpty())
}

/** Talking to Aaru. [isOn]: the server takes it and the device has a microphone. */
internal data class CardVoice(
    val isOn: Boolean = false,
    val state: VoiceState = VoiceState(),
    val isMuted: Boolean = false
)

internal class CardCallbacks(
    /** Whether the question was taken. */
    val onSend: (String) -> Boolean = { false },
    val onNewChat: () -> Unit = {},
    val onClose: () -> Unit = {},
    val sharing: SharingCallbacks = SharingCallbacks(),
    val parts: PartCallbacks = PartCallbacks(),
    val voice: VoiceCallbacks = VoiceCallbacks()
)

internal class VoiceCallbacks(
    val onTalk: () -> Unit = {},
    /** The user has said it all. */
    val onDone: () -> Unit = {},
    val onMuted: (Boolean) -> Unit = {},
    /** Where the phone keeps what Aaru may use. */
    val onSettings: () -> Unit = {}
)

internal class SharingCallbacks(
    val onAllow: () -> Unit = {},
    val onNotNow: () -> Unit = {},
    val onReview: () -> Unit = {}
)

/** What came with a reply's words leads to: a title, the yes or no to a plan, an import to review, an Undo, a page. */
internal class PartCallbacks(
    val titles: CatalogTaps = CatalogTaps(),
    val onAnswer: (AgentPlan, Boolean) -> Unit = { _, _ -> },
    val onUndo: (UUID) -> Unit = {},
    val onImport: (UUID) -> Unit = {},
    val onHistory: () -> Unit = {},
    val onPage: (String) -> Unit = {}
)

/** What the server reads in one question, in characters as it counts them. */
internal fun isTooLong(question: String): Boolean = question.trim().let { it.codePointCount(0, it.length) } > LONGEST

private const val LONGEST = 4000
