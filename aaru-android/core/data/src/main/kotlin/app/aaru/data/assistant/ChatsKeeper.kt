package app.aaru.data.assistant

import app.aaru.api.ChatThread
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.ChatList
import app.aaru.data.CallResult
import app.aaru.data.assistant.ChatsProblem.What
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.session.SessionScoped
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
internal class ChatsKeeper @Inject constructor(
    private val api: DefaultApi,
    private val thread: ChatThread,
    private val assistant: AssistantKeeper,
    @param:ApplicationScope private val scope: CoroutineScope
) : Chats,
    SessionScoped {
    private val held = MutableStateFlow(ChatsState())
    override val state: StateFlow<ChatsState> = held.asStateFlow()

    private val lock = Any()

    /** A page read while a chat is being deleted would bring that one back. */
    private val calls = Mutex()

    /** Moves with a sign-out, after which what was on its way is another account's. */
    private var account = 0

    override suspend fun refresh(): Unit = page(null)

    override suspend fun more() {
        held.value.next?.let { page(it) }
    }

    /** Its own job, as is a delete: the page that asked may be gone before it has come. */
    private suspend fun page(from: String?) {
        val asker = claim(null) ?: return
        scope.async {
            calls.withLock {
                val answer = call({ api.listChats(from) }) { it.body() }
                land(asker) { it.with(answer, isFirst = from == null) }
            }
        }.await()
    }

    override suspend fun read(id: UUID): CallResult<StoredChat> = call({ api.getChat(id) }) { it.body()?.stored() }

    override suspend fun open(id: UUID): Boolean {
        val reader = assistant.account
        val asker = claim(ChatWork.Opening(id)) ?: return false
        var problem: ChatsProblem? = null
        return try {
            when (val chat = read(id)) {
                is CallResult.Done -> {
                    assistant.show(chat.value, reader)
                }

                is CallResult.Failure -> {
                    problem = ChatsProblem(What.Open, chat)
                    false
                }
            }
        } finally {
            // Also when the user did not wait for it.
            land(asker) { it.copy(work = null, problem = problem) }
        }
    }

    override suspend fun delete(id: UUID) {
        val asker = claim(ChatWork.Deleting(id)) ?: return
        scope.async {
            val answer = calls.withLock { call({ api.deleteChat(id) }) { } }
            if (answer is CallResult.Done && thread.current == id) assistant.startOver()
            land(asker) { state ->
                when (answer) {
                    is CallResult.Done -> state.copy(chats = state.chats?.filter { it.id != id }, work = null)
                    is CallResult.Failure -> state.copy(work = null, problem = ChatsProblem(What.Delete, answer))
                }
            }
        }.await()
    }

    override suspend fun deleteAll(): CallResult<Unit> {
        val asker = claim(ChatWork.DeletingAll) ?: return CallResult.Refused(null)
        return scope.async {
            calls.withLock { call({ api.deleteChats() }) { } }.also { answer ->
                land(asker) { state ->
                    if (answer is CallResult.Done) {
                        assistant.startOver()
                        ChatsState(chats = emptyList())
                    } else {
                        state.copy(work = null)
                    }
                }
            }
        }.await()
    }

    override fun reset(): Unit = synchronized(lock) {
        account++
        held.value = ChatsState()
    }

    /**
     * One [work] at a time, and with null one page of the list. The account it is done for, or null when another is
     * on its way.
     */
    private fun claim(work: ChatWork?): Int? = synchronized(lock) {
        val now = held.value
        val isFree = if (work == null) !now.isLoading else now.work == null
        if (isFree) {
            val isLoading = now.isLoading || work == null
            held.value = now.copy(isLoading = isLoading, work = work ?: now.work, problem = null)
        }
        account.takeIf { isFree }
    }

    /** Nothing from before a sign-out is shown after it. */
    private fun land(asker: Int, change: (ChatsState) -> ChatsState) = synchronized(lock) {
        if (asker == account) held.value = change(held.value)
    }
}

/** The list changes between two pages, and a chat in both is shown once. */
private fun ChatsState.with(answer: CallResult<ChatList>, isFirst: Boolean) = when (answer) {
    is CallResult.Done -> copy(
        chats = (chats.orEmpty().takeUnless { isFirst }.orEmpty() + answer.value.items).distinctBy { it.id },
        next = answer.value.page.nextCursor,
        isLoading = false
    )

    is CallResult.Failure -> copy(isLoading = false, problem = ChatsProblem(What.Load, answer))
}
