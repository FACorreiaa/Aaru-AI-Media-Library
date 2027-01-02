package app.aaru.feature.assistant

import android.net.Uri
import app.aaru.api.generated.models.AgentPlan
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatFilesState
import app.aaru.data.assistant.ChatsState
import app.aaru.data.voice.VoiceState
import app.aaru.design.AskedFrom
import app.aaru.rules.LibraryIndex
import app.aaru.shelf.CatalogTaps
import app.aaru.shelf.SharingAsk
import java.time.Instant
import java.util.UUID

/**
 * What the card shows. [needsSharing]: nothing may be sent until the user allows AI data sharing (PRV-002).
 * [asking] is that question with its answer on the way, and [reviewing] that it was opened over an old chat.
 * [library] says which of a reply's titles are in it, and [pending] the writes on their way. [voice]: see there.
 * [files] go with the next question. [handed] is a question a screen asked for the user that could not go yet.
 */
internal data class CardState(
    val chat: AssistantState = AssistantState(),
    val needsSharing: Boolean = false,
    val asking: SharingAsk = SharingAsk(),
    val reviewing: Boolean = false,
    val library: LibraryIndex = LibraryIndex(emptyList()),
    val pending: Set<UUID> = emptySet(),
    val voice: CardVoice = CardVoice(),
    val files: ChatFilesState = ChatFilesState(),
    val handed: AskedFrom? = null
) {
    /** What the field starts with: the user sends it, with the files beside it or without. */
    val draft: String? get() = handed?.question.takeIf { !needsSharing && !asking.answering }

    /** Nothing is being answered, said or read out. */
    val isFree: Boolean get() = !chat.isAnswering && voice.state.phase == VoiceState.Phase.Idle

    /** Whether the next question can take one more file. */
    val takesFiles: Boolean get() = isFree && !needsSharing && files.room > 0

    /** In place of the chat; beside an old one only when asked for, so that one can still be read. */
    val asksSharing: Boolean get() = needsSharing && (reviewing || chat.turns.isEmpty())
}

/** Talking to Aaru. [isOn]: the server takes it and the device has a microphone. */
internal data class CardVoice(
    val isOn: Boolean = false,
    val state: VoiceState = VoiceState(),
    val isMuted: Boolean = false
)

/** What the card shows of the chats from before. [isListed]: they are there in place of its chat. */
internal data class CardChats(
    val isListed: Boolean = false,
    val state: ChatsState = ChatsState(),
    val now: Instant = Instant.EPOCH
)

internal class CardCallbacks(
    val composer: ComposerCallbacks = ComposerCallbacks(),
    val onNewChat: () -> Unit = {},
    val onClose: () -> Unit = {},
    val sharing: SharingCallbacks = SharingCallbacks(),
    val parts: PartCallbacks = PartCallbacks(),
    val chats: ChatsCallbacks = ChatsCallbacks()
)

internal class ComposerCallbacks(
    /** Whether the question was taken. */
    val onSend: (String) -> Boolean = { false },
    val voice: VoiceCallbacks = VoiceCallbacks(),
    val files: FileCallbacks = FileCallbacks()
)

internal class FileCallbacks(
    val onPhotos: () -> Unit = {},
    val onFiles: () -> Unit = {},
    /** Put on the card: dragged from another app, or pasted. */
    val onDropped: (List<Uri>) -> Unit = {},
    /** Whether the long text was taken as a file. */
    val onText: (String) -> Boolean = { false },
    val onRemove: (UUID) -> Unit = {}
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
