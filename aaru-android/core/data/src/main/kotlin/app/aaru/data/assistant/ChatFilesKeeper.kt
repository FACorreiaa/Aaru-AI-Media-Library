package app.aaru.data.assistant

import android.net.Uri
import app.aaru.api.ChatAttached
import app.aaru.api.ChatAttachments
import app.aaru.api.ChatProblem
import app.aaru.api.generated.models.AISharing
import app.aaru.data.di.ApplicationScope
import app.aaru.data.firstrun.AiSharing
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
internal class ChatFilesKeeper @Inject constructor(
    private val attachments: ChatAttachments,
    private val picks: ChatPicks,
    private val sharing: AiSharing,
    @param:ApplicationScope private val scope: CoroutineScope
) : ChatFiles {
    private val held = MutableStateFlow(ChatFilesState())
    override val state: StateFlow<ChatFilesState> = held.asStateFlow()

    private val lock = Any()

    /** One pick is opened and sent before the next: several of 24 MB at once would fill the memory. */
    private val turns = Mutex()

    /** What is on its way for this chat; [clear] ends it. */
    private var work = part()

    /** Not known yet is not a no: the server says. */
    private val isRefused get() = sharing.standing.value.sharing in UNANSWERED

    override fun add(picked: List<Uri>, arePhotos: Boolean): Unit = synchronized(lock) {
        if (isRefused || picked.isEmpty()) return
        val places = picked.take(held.value.room).map { it to ChatFile(UUID.randomUUID(), "") }
        val problem = ChatFileProblem.TooMany.takeIf { places.size < picked.size }
        held.update { ChatFilesState(it.files + places.map { (_, file) -> file }, problem) }
        places.forEach { (from, file) ->
            work.launch { turns.withLock { if (has(file.id)) fill(file.id, picks.read(from, arePhotos)) } }
        }
    }

    override fun addText(text: String): Boolean = synchronized(lock) {
        if (isRefused || held.value.room == 0) return false
        val file = ChatFile(UUID.randomUUID(), null)
        held.update { ChatFilesState(it.files + file) }
        work.launch { send(file.id, ChatPick.Part(null, text.encodeToByteArray())) }
        true
    }

    override fun remove(id: UUID) {
        val gone = synchronized(lock) { held.value.files.firstOrNull { it.id == id }.also { drop(id, null) } }
        gone?.sent?.let { scope.launch { attachments.detach(it) } }
    }

    /** The files of the question being asked, which leave the card; null while one is still being read. */
    fun take(): List<ChatAttached.Done>? = synchronized(lock) {
        if (held.value.isReading) return null
        held.value.files
            .mapNotNull { it.sent }
            .also { held.value = ChatFilesState() }
    }

    /** The chat they were in is over, or the account is another one: nothing more is sent. */
    fun clear(): Unit = synchronized(lock) {
        // First: the file after the one being cancelled looks here whether it is still wanted.
        held.value = ChatFilesState()
        work.cancel()
        work = part()
    }

    private fun part() = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))

    private fun has(id: UUID) = held.value.files.any { it.id == id }

    private fun drop(id: UUID, problem: ChatFileProblem?) =
        held.update { state -> ChatFilesState(state.files.filter { it.id != id }, problem ?: state.problem) }

    /** One pick may be several files: the pieces of a tall picture take its place. */
    private suspend fun fill(id: UUID, pick: ChatPick) {
        val parts = (pick as? ChatPick.Ready)?.parts.orEmpty().map { ChatFile(UUID.randomUUID(), it.name) to it }
        synchronized(lock) {
            if (!has(id)) return
            if (parts.isEmpty() || parts.size - 1 > held.value.room) {
                return drop(id, (pick as? ChatPick.Problem)?.why ?: ChatFileProblem.TooMany)
            }
            held.update { state ->
                val files = state.files.flatMap { old -> if (old.id == id) parts.map { it.first } else listOf(old) }
                state.copy(files = files)
            }
        }
        parts.forEach { (file, part) -> if (has(file.id)) send(file.id, part) }
    }

    private suspend fun send(id: UUID, part: ChatPick.Part) {
        val answer = attachments.attach(part.bytes, part.name)
        val isGone = synchronized(lock) {
            if (answer is ChatAttached.Done) {
                val sent = ChatFile(id, answer.file.name, answer)
                held.update { state -> state.copy(files = state.files.map { if (it.id == id) sent else it }) }
            } else if (answer is ChatAttached.Refused && has(id)) {
                drop(id, ChatFileProblem.Refused(part.name, answer.problem))
            }
            !has(id)
        }
        when (answer) {
            is ChatAttached.Done -> if (isGone) attachments.detach(answer)
            is ChatAttached.Refused -> if (answer.problem.isSharing) sharing.refused()
        }
    }

    private val ChatProblem.isSharing get() = this is ChatProblem.Said && code == "ai_sharing_required"

    private companion object {
        val UNANSWERED = setOf(AISharing.State.unanswered, AISharing.State.declined)
    }
}
