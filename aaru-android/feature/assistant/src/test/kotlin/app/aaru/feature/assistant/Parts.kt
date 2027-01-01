package app.aaru.feature.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.api.generated.models.ChatRoadmap
import app.aaru.api.generated.models.ChatRoadmapItem
import app.aaru.api.generated.models.ChatRoadmapItem.Type
import app.aaru.api.generated.models.ChatRoadmapStep
import app.aaru.api.generated.models.ChatSource
import app.aaru.data.assistant.AssistantState

// Replies with what came beside their words.

internal fun cardWith(parts: ChatComponentsFrame, text: String = "Here") = CardState(
    AssistantState(true, listOf(asked("And now?", ChatReply(text, parts = parts, state = ChatReply.State.Answered))))
)

private const val AUTHOR = "Jonathan Hickman"

internal val secretWars = ChatRoadmap(
    listOf(
        ChatRoadmapStep(
            listOf(
                ChatRoadmapItem("Loki", Type.show, year = 2021, note = "Both seasons"),
                ChatRoadmapItem("What If...?", Type.show, year = 2021, optional = true)
            ),
            "The Multiverse begins",
            "Where the branches start."
        ),
        ChatRoadmapStep(
            listOf(
                ChatRoadmapItem("Secret Wars", Type.book, author = AUTHOR, note = "#1-9", pair = 1),
                ChatRoadmapItem("Avengers: Time Runs Out", Type.book, author = AUTHOR, pair = 1)
            ),
            "Incursions"
        )
    ),
    "Before Secret Wars"
)

internal val sources = listOf(
    ChatSource("https://www.example.com/dune-part-three", "Dune: Part Three dated for December 2026"),
    ChatSource("https://example.org/news", ""),
    ChatSource("javascript:alert(1)", "Not a page")
)

internal val searched = ChatComponentsFrame(titles = listOf(dune), plan = plan(Status.pending), sources = sources)
