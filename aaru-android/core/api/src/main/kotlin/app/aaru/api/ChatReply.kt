package app.aaru.api

import app.aaru.api.generated.models.ChatComponentsFrame

/** Why an answer is not all there. The app words all but what the server [Said] itself. */
public sealed interface ChatProblem {
    /** [code] is the refusal's, such as `ai_sharing_required`; an answer that stopped midway has none. */
    public data class Said(val message: String, val code: String? = null) : ChatProblem

    public data object Unreachable : ChatProblem

    /** The connection was lost before the answer's end. */
    public data object CutOff : ChatProblem

    /** The chat was still answering the question before, every time it was asked. */
    public data object Busy : ChatProblem

    /** The question's files went with the chat they were in. */
    public data object FilesGone : ChatProblem

    /** An old answer that Aaru could not finish. */
    public data object NotFinished : ChatProblem

    /** An old answer that was stopped, or that another device is still getting. */
    public data object StoppedEarly : ChatProblem
}

/**
 * What the answer to one question looks like so far, built from the frames of its stream (ASK-009;
 * iOS: `ChatReply`). Once it has ended, later frames and endings change nothing.
 */
public data class ChatReply(
    val text: String = "",
    /** What Aaru is doing, until the next words. */
    val status: String? = null,
    /** All that came with the words: titles, a plan, an import, a change and the pages it cites. */
    val parts: ChatComponentsFrame = ChatComponentsFrame(),
    val state: State = State.Working,
    val problem: ChatProblem? = null
) {
    public enum class State { Working, Answered, Stopped, CutOff, Cancelled, Failed }

    public fun with(frame: ChatFrame): ChatReply = when {
        state != State.Working -> this
        frame is ChatFrame.Status -> copy(status = frame.text)
        frame is ChatFrame.Delta -> copy(text = text + frame.text, status = null)
        frame is ChatFrame.Components -> copy(parts = parts.with(frame.frame))
        frame is ChatFrame.Done -> ended(State.Answered)
        frame is ChatFrame.Error -> ended(State.Stopped, ChatProblem.Said(frame.message))
        else -> this
    }

    /** The stream closed with neither `done` nor `error` before it. */
    public fun cutOff(): ChatReply = ended(State.CutOff, ChatProblem.CutOff)

    /** The user closed the card. What was written stays, and so does a change already made. */
    public fun cancelled(): ChatReply = ended(State.Cancelled)

    public fun failed(problem: ChatProblem): ChatReply = ended(State.Failed, problem)

    private fun ended(state: State, problem: ChatProblem? = null): ChatReply =
        if (this.state == State.Working) copy(status = null, state = state, problem = problem) else this
}

/** Titles add up; of everything else the last one counts. */
private fun ChatComponentsFrame.with(later: ChatComponentsFrame) = ChatComponentsFrame(
    titles = (titles.orEmpty() + later.titles.orEmpty()).distinctBy { it.id }.ifEmpty { null },
    plan = later.plan ?: plan,
    importId = later.importId ?: importId,
    roadmap = later.roadmap ?: roadmap,
    actionId = later.actionId ?: actionId,
    actionSummary = later.actionSummary ?: actionSummary,
    sources = later.sources ?: sources
)
