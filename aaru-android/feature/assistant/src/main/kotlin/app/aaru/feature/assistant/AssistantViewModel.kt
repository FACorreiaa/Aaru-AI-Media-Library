package app.aaru.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ChatHint
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.assistant.Assistant
import app.aaru.data.assistant.ChatFiles
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.library.Library
import app.aaru.data.voice.Voice
import app.aaru.design.AskedFrom
import app.aaru.rules.LibraryIndex
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.shelf.SharingAsk
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The card over the whole app. The chat is [Assistant]'s and talking [Voice]'s; this adds the AI sharing question. */
@HiltViewModel
public class AssistantViewModel @Inject internal constructor(
    private val assistant: Assistant,
    internal val files: ChatFiles,
    private val voice: Voice,
    private val sharing: AiSharing,
    library: Library,
    private val actions: LibraryActions
) : ViewModel() {
    private val held = MutableStateFlow(CardState())

    /** Not built again for each word of an answer. */
    private val titles = library.shelf.map { it.entries }.distinctUntilChanged().map(::LibraryIndex)
    internal val said: Flow<Said> = actions.said

    private val talk = combine(assistant.state, files.state, voice.state, voice.isMuted) { chat, files, talk, muted ->
        CardState(chat, files = files, voice = CardVoice(chat.hasVoice && voice.hasMicrophone, talk, muted))
    }

    internal val state: StateFlow<CardState> = combine(
        held,
        talk,
        sharing.standing,
        titles,
        actions.pending
    ) { held, chat, standing, titles, pending ->
        held.copy(
            chat = chat.chat,
            voice = chat.voice,
            files = chat.files,
            needsSharing = standing.sharing in UNANSWERED,
            library = titles,
            pending = pending
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CardState())

    private val hasFiles get() = files.state.value.files.isNotEmpty()

    internal val talking = Talking(voice, viewModelScope) { state.value }

    /** Whether there is anybody to ask, each time the app comes to the front. */
    public suspend fun look(): Unit = assistant.look()

    /**
     * A question that [from] brings goes at once, as if it was typed here. Without AI sharing it waits for a yes, and
     * beside files left in the card it waits in the field: they may not be for it.
     */
    internal fun open(from: AskedFrom) {
        held.value = CardState()
        assistant.open()
        val question = from.question ?: return
        if (hasFiles || !send(question, from)) {
            held.update { it.copy(handed = from, reviewing = assistant.state.value.turns.isNotEmpty()) }
        }
    }

    internal fun close() {
        voice.cancel()
        assistant.close()
    }

    internal fun startOver() {
        voice.cancel()
        assistant.startOver()
    }

    /** A typed question is answered in writing, and ends the reading aloud of the answer before. */
    internal fun send(question: String, from: AskedFrom, mayShare: Boolean = !state.value.needsSharing): Boolean {
        val asked = mayShare && !isTooLong(question) && assistant.ask(question, ChatHint(from.screen, from.title))
        if (asked) {
            voice.cancel()
            held.update { it.copy(handed = null) }
        }
        return asked
    }

    internal fun allow() {
        if (held.value.asking.answering) return
        held.update { it.copy(asking = SharingAsk(answering = true)) }
        viewModelScope.launch {
            val answer = sharing.answer(true)
            val next = held.value.handed
            if (answer is CallResult.Done && next != null && !hasFiles) {
                send(next.question.orEmpty(), next, mayShare = true)
            }
            held.update {
                it.copy(
                    asking = SharingAsk(problem = answer as? CallResult.Failure),
                    reviewing = it.reviewing && answer is CallResult.Failure
                )
            }
        }
    }

    /** Opened over an old chat or not, which is shown again when it was. A question that waited is then dropped. */
    internal fun review(opened: Boolean) = held.update {
        it.copy(reviewing = opened, asking = SharingAsk(), handed = it.handed.takeIf { opened })
    }

    internal fun add(card: CatalogCard, status: LibraryStatus) {
        viewModelScope.launch { actions.add(card.hit, card.kind, status) }
    }

    /** Only an applied plan is said aloud, for its Undo. What else came of it is on its card. */
    internal fun answer(plan: AgentPlan, approved: Boolean) {
        viewModelScope.launch {
            actions.write(plan.id, { assistant.answer(plan.id, approved) }) { ended ->
                Said.Applied(ended.summary, ended.actionId?.let(UUID::fromString))
                    .takeIf { ended.status == AgentPlan.Status.applied }
            }
        }
    }

    internal fun undo(action: UUID) {
        viewModelScope.launch { actions.write(action, { assistant.undo(action) }) { Said.Undone } }
    }

    private companion object {
        /** Not known yet is neither: the server says. */
        val UNANSWERED = setOf(AISharing.State.unanswered, AISharing.State.declined)
    }
}
