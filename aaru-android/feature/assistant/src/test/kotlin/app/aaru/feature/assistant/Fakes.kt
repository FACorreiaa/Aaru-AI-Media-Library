package app.aaru.feature.assistant

import android.net.Uri
import app.aaru.api.ChatAttached
import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.AgentPlanCounts
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ChatAttachment
import app.aaru.api.generated.models.ChatHint
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.assistant.Asked
import app.aaru.data.assistant.Assistant
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatFile
import app.aaru.data.assistant.ChatFiles
import app.aaru.data.assistant.ChatFilesState
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Saved
import app.aaru.data.library.Shelf
import app.aaru.data.voice.Voice
import app.aaru.rules.NowItem
import app.aaru.shelf.LibraryActions
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal fun asked(question: String, reply: ChatReply, id: Long = 1) = Asked(UUID(0, id), question, reply = reply)

internal class FakeAssistant : Assistant {
    val did = mutableListOf<String>()
    val hints = mutableListOf<ChatHint?>()
    override val state = MutableStateFlow(AssistantState(isOn = true))

    override suspend fun look() {
        did += "look"
    }

    override fun open() {
        did += "open"
    }

    override fun ask(question: String, hint: ChatHint?): Boolean {
        did += "ask $question"
        hints += hint
        return true
    }

    override fun close() {
        did += "close"
    }

    override fun startOver() {
        did += "start over"
    }

    var ends = Status.applied
    var failure: CallResult.Failure? = null

    override suspend fun answer(plan: UUID, approved: Boolean): CallResult<AgentPlan> {
        did += "answer $approved"
        failure?.let { return it }
        return CallResult.Done(plan(ends))
    }

    override suspend fun undo(action: UUID): CallResult<Unit> {
        did += "undo $action"
        return failure ?: CallResult.Done(Unit)
    }
}

internal class FakeFiles : ChatFiles {
    val did = mutableListOf<String>()
    override val state = MutableStateFlow(ChatFilesState())

    override fun add(picked: List<Uri>, arePhotos: Boolean) {
        did += "add $picked"
    }

    override fun addText(text: String): Boolean = did.add("text of ${text.length}")

    override fun remove(id: UUID) {
        did += "remove $id"
    }
}

/** A file the server has read as [summary], or is still reading. */
internal fun file(name: String?, summary: String? = null, id: Long = 20): ChatFile {
    val read = summary?.let { ChatAttachment(UUID(1, id), ChatAttachment.Kind.export, name.orEmpty(), 10, it) }
    return ChatFile(UUID(0, id), name, read?.let { ChatAttached.Done(UUID(0, 1), it) })
}

internal val action: UUID = UUID(0, 6)

internal fun plan(status: Status) = AgentPlan(
    UUID(0, 5),
    status,
    "Aaru",
    "Add 2 titles",
    emptyList(),
    AgentPlanCounts(adds = 2, updates = 0, removes = 0, episodes = 0),
    OffsetDateTime.parse("2027-01-01T10:00:00Z"),
    OffsetDateTime.parse("2027-01-02T10:00:00Z"),
    actionId = action.toString().takeIf { status == Status.applied }
)

internal val dune = TitleSummary(UUID(0, 7), MediaType.movie, "Dune", false, ExternalIds(tmdb = "438631"), year = 2021)

internal fun model(
    assistant: Assistant,
    sharing: AiSharing = FakeSharing(AISharing.State.allowed),
    library: Library = FakeLibrary(),
    voice: Voice = FakeVoice(),
    files: ChatFiles = FakeFiles()
) = AssistantViewModel(assistant, files, voice, sharing, library, LibraryActions(library))

internal class FakeLibrary : Library {
    override val shelf = MutableStateFlow(Shelf())
    val added = mutableListOf<String>()

    override suspend fun sync() = Unit

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        added += "${hit.title} $status"
        return CallResult.Offline
    }

    override suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved> = error("not from the card")

    override suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched> = error("not from the card")

    override suspend fun remove(id: UUID): CallResult<Unit> = error("not from the card")

    override suspend fun undo(action: UUID): CallResult<Unit> = error("the assistant's")

    override suspend fun watching(): CallResult<List<WatchingItem>> = error("not from the card")
}

internal class FakeSharing(known: AISharing.State?) : AiSharing {
    var failure: CallResult.Failure? = null
    var gate = CompletableDeferred(Unit)
    override val standing = MutableStateFlow(Standing(sharing = known))

    override suspend fun look(): CallResult<Unit> = CallResult.Done(Unit)

    override suspend fun answer(allowed: Boolean): CallResult<Unit> {
        gate.await()
        failure?.let { return it }
        standing.update { it.copy(sharing = if (allowed) AISharing.State.allowed else AISharing.State.declined) }
        return CallResult.Done(Unit)
    }

    override fun refused() = standing.update { it.copy(sharing = AISharing.State.unanswered) }
}
