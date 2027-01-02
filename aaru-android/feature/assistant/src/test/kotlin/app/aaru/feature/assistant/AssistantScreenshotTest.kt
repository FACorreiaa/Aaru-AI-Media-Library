package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.data.CallResult
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatFileProblem
import app.aaru.data.assistant.ChatFilesState
import app.aaru.data.assistant.ChatWork
import app.aaru.data.assistant.ChatsProblem
import app.aaru.data.assistant.ChatsState
import app.aaru.data.voice.VoiceProblem
import app.aaru.data.voice.VoiceState
import app.aaru.data.voice.VoiceState.Phase
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import app.aaru.design.LocalAskAaru
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The card without the sheet around it, which draws in a window of its own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AssistantScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val talk = AssistantState(
        isOn = true,
        turns = listOf(
            asked(
                "Where do I start with Dune?",
                ChatReply(
                    "Start with **Dune** (1965). Then read *Dune Messiah*: it is short, and it changes how you " +
                        "see the first one.\n\nThe films follow the same order.",
                    state = State.Answered
                ),
                id = 1
            ),
            asked("And the newest film?", ChatReply("It is ", "Checking your library"), id = 2)
        )
    )

    /** The card comes after an empty first frame, or its picture was at times blank. */
    private fun capture(name: String, content: @Composable () -> Unit) {
        var opened by mutableStateOf(false)
        compose.setContent { AaruTheme { if (opened) Surface(color = AaruTheme.colors.surface, content = content) } }
        compose.waitForIdle()
        opened = true
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/assistant-$name.png")
    }

    private fun card(name: String, state: CardState) = capture(name) {
        AssistantCard(state, CardCallbacks(), level = { 0.6f })
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `an empty card`() = card("empty-light", CardState(AssistantState(isOn = true)))

    @Test
    @Config(qualifiers = PHONE)
    fun `an answer being written`() = card("talk-light", CardState(talk))

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `an answer being written, dark`() = card("talk-dark", CardState(talk))

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `a small phone with text at 200 percent`() = card("talk-small-dark-large-text", CardState(talk))

    @Test
    @Config(qualifiers = PHONE)
    fun `an old chat while AI sharing is off, and an answer that failed`() {
        val failed =
            asked("And the newest film?", ChatReply(state = State.Failed, problem = ChatProblem.CutOff), id = 2)
        card("sharing-off-light", CardState(talk.copy(turns = talk.turns.take(1) + failed), needsSharing = true))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `AI sharing asked in the card`() =
        card("sharing-ask-light", CardState(AssistantState(isOn = true), needsSharing = true))

    @Test
    @Config(qualifiers = PHONE)
    fun `what comes with a searched answer`() = card("searched-light", cardWith(searched, "Two have a date."))

    @Test
    @Config(qualifiers = TABLET_DARK)
    fun `a roadmap on a tablet, dark`() = card("roadmap-tablet-dark", cardWith(roadmap, "This is the order."))

    @Test
    @Config(qualifiers = TALL, fontScale = 2f)
    fun `a roadmap on a small phone with text at 200 percent`() =
        card("roadmap-small-large-text", cardWith(roadmap, "This is the order."))

    @Test
    @Config(qualifiers = PHONE)
    fun `a change and its Undo`() = card(
        "change-light",
        cardWith(ChatComponentsFrame(actionId = action, actionSummary = "Added Dune to Plan to watch"), "Done.")
    )

    @Test
    @Config(qualifiers = PHONE)
    fun `the owl in a top bar`() = capture("owl-light") {
        CompositionLocalProvider(LocalAskAaru provides {}) { Row { AskAaruButton("home") } }
    }

    private fun talking(phase: Phase = Phase.Idle, problem: VoiceProblem? = null, isMuted: Boolean = false) =
        CardState(talk.copy(turns = talk.turns.take(1)), voice = CardVoice(true, VoiceState(phase, problem), isMuted))

    @Test
    @Config(qualifiers = PHONE)
    fun `a card that can listen`() = card("voice-light", talking(isMuted = true))

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `listening, dark`() = card("listening-dark", talking(Phase.Listening))

    @Test
    @Config(qualifiers = PHONE)
    fun `reading what was said`() = card("reading-light", talking(Phase.Reading))

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `a denied microphone on a small phone with text at 200 percent`() =
        card("microphone-denied-small-dark-large-text", talking(problem = VoiceProblem.NotAllowed))

    private val roadmap = ChatComponentsFrame(roadmap = secretWars, importId = action)

    private val withFiles = CardState(
        AssistantState(
            isOn = true,
            hasVoice = true,
            turns = listOf(
                asked("Import these", ChatReply("Both are ready to review.", state = State.Answered))
                    .copy(files = listOf("ratings.csv", "Pasted text"))
            )
        ),
        voice = CardVoice(isOn = true),
        files = ChatFilesState(
            listOf(file("ratings.csv", "a Letterboxd export of 412 rows"), file(null, id = 21)),
            ChatFileProblem.Refused("a.zip", ChatProblem.Said("Aaru cannot read archives."))
        )
    )

    @Test
    @Config(qualifiers = PHONE)
    fun `files for the next question`() = card("files-light", withFiles)

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `files on a small phone with text at 200 percent`() = card("files-small-dark-large-text", withFiles)

    private fun chats(name: String, chats: ChatsState = ChatsState(before, next = "c1")) = capture(name) {
        AssistantCard(CardState(talk), CardCallbacks(), chats = CardChats(isListed = true, chats, now))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `the chats from before`() = chats("chats-light")

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `a chat that was not deleted, on a small phone with text at 200 percent`() {
        val problem = ChatsProblem(ChatsProblem.What.Delete, CallResult.Refused(null))
        chats("chats-small-dark-large-text", ChatsState(before, problem = problem))
    }

    @Test
    @Config(qualifiers = TABLET_DARK)
    fun `the chats in Your data on a tablet, dark`() = capture("chats-page-tablet-dark") {
        ChatsScreen(ChatsState(before, work = ChatWork.Deleting(before.first().id)), now, {}, ChatsCallbacks())
    }

    @Test
    @Config(qualifiers = TALL)
    fun `a chat to read`() = capture("stored-light") {
        StoredChatScreen(CallResult.Done(stored), StoredChatCallbacks())
    }

    private companion object {
        const val TABLET_DARK = "w840dp-h1100dp-night-320dpi"
        const val TALL = "w360dp-h1600dp-notnight-320dpi"
        const val PHONE = "w411dp-h891dp-notnight-420dpi"
        const val PHONE_DARK = "w411dp-h891dp-night-420dpi"
        const val SMALL_DARK = "w360dp-h640dp-night-320dpi"
    }
}
