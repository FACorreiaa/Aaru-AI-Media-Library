package app.aaru.data.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.Chat
import app.aaru.api.generated.models.ChatTurn
import app.aaru.api.reply
import java.util.UUID

/** A chat from before (ASK-011). [title] is the start of its first question, if it has one; [turns] the last 200. */
public data class StoredChat(val id: UUID, val title: String?, val turns: List<Asked>)

internal fun Chat.stored() = StoredChat(id, title, turns.asked())

/** Each question with its answer, oldest first. One whose answer was never kept still shows. */
private fun List<ChatTurn>.asked(): List<Asked> {
    val asked = mutableListOf<Asked>()
    var question: ChatTurn? = null
    forEach { turn ->
        val open = question
        when (turn.role) {
            ChatTurn.Role.user -> {
                open?.let { asked += it.unanswered() }
                question = turn
            }

            ChatTurn.Role.agent -> {
                asked += Asked(turn.id, open?.body.orEmpty(), reply = turn.reply())
                question = null
            }

            ChatTurn.Role.unknown -> Unit
        }
    }
    question?.let { asked += it.unanswered() }
    return asked
}

private fun ChatTurn.unanswered() = Asked(id, body, reply = ChatReply().cancelled())
