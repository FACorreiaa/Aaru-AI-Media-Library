package app.aaru.api

import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.api.generated.models.ChatTurn

/**
 * An answer as the server keeps it (ASK-011). It is never [ChatReply.State.Working]: one still being written, for
 * another device, does not come here.
 */
public fun ChatTurn.reply(): ChatReply {
    val kept = ChatReply(body, parts = components ?: ChatComponentsFrame())
    return when (state) {
        ChatTurn.State.done -> kept.copy(state = ChatReply.State.Answered)
        ChatTurn.State.failed -> kept.failed(ChatProblem.NotFinished)
        else -> kept.copy(state = ChatReply.State.Cancelled, problem = ChatProblem.StoppedEarly)
    }
}
