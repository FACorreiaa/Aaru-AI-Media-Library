package app.aaru.feature.assistant

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.data.CallResult
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatFile
import app.aaru.data.assistant.ChatFileProblem
import app.aaru.data.assistant.ChatFilesState
import app.aaru.data.voice.VoiceProblem
import app.aaru.data.voice.VoiceState
import app.aaru.data.voice.VoiceState.Phase
import app.aaru.design.AaruTheme
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AssistantCardTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var state by mutableStateOf(CardState(AssistantState(isOn = true)))
    private val on = CardCallbacks(
        composer = ComposerCallbacks(
            onSend = { did.add("send $it") },
            voice = VoiceCallbacks({ did += "talk" }, { did += "done" }, { did += "mute $it" }, { did += "settings" }),
            files = FileCallbacks(
                onPhotos = { did += "photos" },
                onFiles = { did += "files" },
                onDropped = { did += "dropped $it" },
                onText = { did.add("text of ${it.length}") },
                onRemove = { did += "remove $it" }
            )
        ),
        onNewChat = { did += "new" },
        onClose = { did += "close" },
        sharing = SharingCallbacks({ did += "allow" }, { did += "not now" }, { did += "review" })
    )

    private fun show(modifier: Modifier = Modifier) =
        compose.setContent { AaruTheme { AssistantCard(state, on, modifier) } }

    private fun shows(vararg replies: ChatReply) {
        val turns = replies.mapIndexed { at, reply -> asked("question $at", reply, at.toLong()) }
        state = state.copy(chat = AssistantState(true, turns))
    }

    private val field get() = compose.onNode(hasSetTextAction())
    private val send get() = compose.onNodeWithContentDescription("Send")

    @Test
    fun `it opens ready to type, sends what was typed, and empties the field`() {
        show()
        compose.onNodeWithText(
            "Ask about your library, what's airing, or anything you're tracking."
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("New chat").assertDoesNotExist()
        field.assertIsFocused()
        send.assertIsNotEnabled()
        field.performTextInput("what is on tonight?")
        send.performClick()
        send.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("send what is on tonight?", "close"), did)
    }

    @Test
    fun `while an answer comes its status shows, and the next question waits`() {
        show()
        shows(ChatReply())
        compose.onNodeWithText("Aaru is thinking…").assertIsDisplayed()
        field.performTextInput("next")
        send.assertIsNotEnabled()
        shows(ChatReply(status = "Checking your library"))
        compose.onNodeWithText("Aaru is thinking…").assertDoesNotExist()
        compose.onNodeWithText("Checking your library").assertIsDisplayed()
        shows(ChatReply("Two **episodes**", state = State.Answered))
        compose.onNodeWithText("Two episodes").assertIsDisplayed()
        send.assertIsEnabled()
        compose.onNodeWithContentDescription("New chat").performClick()
        assertEquals(listOf("new"), did)
    }

    @Test
    fun `an answer that did not come says why`() {
        show()
        val why = mapOf(
            ChatProblem.Said("Aaru is resting.") to "Aaru is resting.",
            ChatProblem.Unreachable to "Aaru could not reach the server. Check your connection and try again.",
            ChatProblem.CutOff to "That answer was cut off. Ask again.",
            ChatProblem.Busy to "Aaru is still finishing the last answer. Try again in a moment.",
            ChatProblem.FilesGone to "Those files are no longer here. Attach them again."
        )
        why.forEach { (problem, words) ->
            shows(ChatReply(state = State.Failed, problem = problem))
            compose.onNodeWithText(words).assertIsDisplayed()
        }
    }

    @Test
    fun `a question that is too long stays to be cut down when no file can be added`() {
        state = state.copy(files = ChatFilesState(List(5) { file("$it.csv", "an export", it.toLong()) }))
        show()
        field.performTextInput("a".repeat(4001))
        compose.onNodeWithText("That's too long for Aaru. Try something shorter.").assertExists()
        send.assertIsNotEnabled()
    }

    @Test
    fun `without AI sharing the card asks, or beside an old chat says it is off`() {
        state = state.copy(needsSharing = true)
        show()
        compose.onNodeWithText("Allow").performScrollTo().performClick()
        compose.onNodeWithText("Not now").performScrollTo().performClick()
        field.assertDoesNotExist()
        shows(ChatReply("Old words", state = State.Answered))
        compose.onNodeWithText("Old words").assertIsDisplayed()
        field.assertDoesNotExist()
        compose.onNodeWithText("Review").performClick()
        assertEquals(listOf("allow", "not now", "review"), did)
    }

    @Test
    fun `the last line stays in view as it is written, until the user scrolls up`() {
        fun lines(count: Int) = List(count) { "line $it" }.joinToString("\n\n")
        show(Modifier.height(400.dp))
        shows(ChatReply("first answer", state = State.Answered), ChatReply(lines(40), "Writing"))
        compose.onNodeWithText("Writing").assertIsDisplayed()
        shows(ChatReply("first answer", state = State.Answered), ChatReply(lines(80), "Still writing"))
        compose.onNodeWithText("Still writing").assertIsDisplayed()
        compose.onNodeWithText("first answer").performScrollTo().assertIsDisplayed()
        shows(ChatReply("first answer", state = State.Answered), ChatReply(lines(120), "Nearly there"))
        compose.onNodeWithText("first answer").assertIsDisplayed()
        compose.onNodeWithText("Nearly there").assertIsNotDisplayed()
        shows(
            ChatReply("first answer", state = State.Answered),
            ChatReply(lines(120), state = State.Answered),
            ChatReply(status = "On the next one")
        )
        compose.onNodeWithText("On the next one").assertIsDisplayed()
    }

    private fun talks(phase: Phase = Phase.Idle, problem: VoiceProblem? = null) {
        state = state.copy(voice = CardVoice(isOn = true, state = VoiceState(phase, problem)))
    }

    private val microphone get() = compose.onNodeWithContentDescription("Talk to Aaru")

    @Test
    fun `there is no microphone and no mute where there is no voice`() {
        show()
        microphone.assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop reading replies aloud").assertDoesNotExist()
    }

    @Test
    fun `talking takes the field's place, and the words typed before are still there after`() {
        talks()
        show()
        field.performTextInput("half a")
        microphone.performClick()
        talks(Phase.Listening)
        compose.onNodeWithText("Listening…").assertIsDisplayed()
        field.assertDoesNotExist()
        send.assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop and send").performClick()
        talks(Phase.Reading)
        compose.onNodeWithText("Reading what you said…").assertIsDisplayed()
        microphone.assertDoesNotExist()
        talks()
        compose.onNodeWithText("half a").assertIsDisplayed()
        assertEquals(listOf("talk", "done"), did)
    }

    @Test
    fun `the microphone waits while an answer comes`() {
        talks()
        shows(ChatReply("It"))
        show()
        microphone.assertIsNotEnabled()
        shows(ChatReply("It is", state = State.Answered))
        microphone.assertIsEnabled()
    }

    @Test
    fun `each problem says what to do, and a denied microphone leads to Settings`() {
        talks(problem = VoiceProblem.NotHeard)
        show()
        compose.onNodeWithText("I didn't catch that. Try again, or type.").assertIsDisplayed()
        compose.onNodeWithText("Open Settings").assertDoesNotExist()
        val words = mapOf(
            VoiceProblem.TooLong to "That was too long. Try a shorter question.",
            VoiceProblem.TooMany to "Too many spoken questions for now. You can still type.",
            VoiceProblem.Off to "Voice is off right now. You can still type.",
            VoiceProblem.NoMicrophone to "The mic could not start. You can still type.",
            VoiceProblem.Failed(CallResult.Refused("Allow it first.")) to "Allow it first.",
            VoiceProblem.NotAllowed to "Aaru can't use the microphone. Turn it on in Settings."
        )
        for ((problem, said) in words) {
            talks(problem = problem)
            compose.onNodeWithText(said).assertIsDisplayed()
        }
        compose.onNodeWithText("Open Settings").performClick()
        assertEquals(listOf("settings"), did)
    }

    @Test
    fun `mute says what a tap does`() {
        talks()
        show()
        compose.onNodeWithContentDescription("Stop reading replies aloud").performClick()
        state = state.copy(voice = state.voice.copy(isMuted = true))
        compose.onNodeWithContentDescription("Read replies aloud").performClick()
        assertEquals(listOf("mute true", "mute false"), did)
    }

    private val attach get() = compose.onNodeWithContentDescription("Attach a file")

    private fun holds(vararg files: ChatFile, problem: ChatFileProblem? = null) {
        state = state.copy(files = ChatFilesState(files.toList(), problem))
    }

    @Test
    fun `a whole chat pasted becomes a file and the field empties, as soon as an answer has come`() {
        shows(ChatReply("It"))
        show()
        field.performTextInput("a".repeat(4001))
        compose.waitForIdle()
        assertEquals(emptyList<String>(), did)
        shows(ChatReply("It is", state = State.Answered))
        compose.waitForIdle()
        assertEquals(listOf("text of 4001"), did)
        compose.onNodeWithText("That's too long for Aaru. Try something shorter.").assertDoesNotExist()
    }

    @Test
    fun `photos or files are picked, and five are all it takes`() {
        show()
        attach.performClick()
        compose.onNodeWithText("Photos").performClick()
        attach.performClick()
        compose.onNodeWithText("Files").performClick()
        assertEquals(listOf("photos", "files"), did)
        holds(*Array(5) { file("$it.csv", "an export", it.toLong()) })
        attach.assertIsNotEnabled()
    }

    @Test
    fun `a file says what it was read as, and the question waits until it has`() {
        talks()
        holds(file("ratings.csv"), file(null, "a text of 9 lines", 21))
        show()
        compose.onNodeWithText("Reading…").assertIsDisplayed()
        compose.onNodeWithText("Pasted text").assertExists()
        field.performTextInput("import this")
        send.assertIsNotEnabled()
        microphone.assertIsNotEnabled()
        holds(file("ratings.csv", "a Letterboxd export of 412 rows"))
        compose.onNodeWithText("a Letterboxd export of 412 rows").assertIsDisplayed()
        microphone.assertIsEnabled()
        send.performClick()
        send.assertIsEnabled()
        compose.onNodeWithContentDescription("Remove ratings.csv").performClick()
        assertEquals(listOf("send import this", "remove ${UUID(0, 20)}"), did)
    }

    @Test
    fun `why a file was not taken is said`() {
        show()
        val words = mapOf(
            ChatFileProblem.TooMany to "Send up to 5 files at a time.",
            ChatFileProblem.PictureTooLong to "That picture is too long. Paste the text instead.",
            ChatFileProblem.PictureUnreadable to "Aaru could not open that picture.",
            ChatFileProblem.NotRead("film.mkv") to "film.mkv could not be read, or is larger than 24 MB.",
            ChatFileProblem.Refused("a.zip", ChatProblem.Said("Aaru cannot read archives.")) to
                "a.zip: Aaru cannot read archives.",
            ChatFileProblem.Refused(null, ChatProblem.Unreachable) to
                "Pasted text: Aaru could not reach the server. Check your connection and try again."
        )
        words.forEach { (problem, said) ->
            holds(problem = problem)
            compose.onNodeWithText(said).assertIsDisplayed()
        }
    }

    @Test
    fun `a picture put in the field is a file, and words pasted stay words`() {
        show()
        val clipboard = RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
        val picture = Uri.parse("content://pictures/1")
        clipboard.setPrimaryClip(ClipData("picture", arrayOf("image/png"), ClipData.Item(picture)))
        field.performSemanticsAction(SemanticsActions.PasteText)
        compose.waitForIdle()
        clipboard.setPrimaryClip(ClipData.newPlainText("words", "what is on?"))
        field.performSemanticsAction(SemanticsActions.PasteText)
        compose.waitForIdle()
        send.performClick()
        assertEquals(listOf("dropped [$picture]", "send what is on?"), did)
    }

    @Test
    fun `a question shows the names of its files, also without words`() {
        val turn = asked("", ChatReply("Two lists", state = State.Answered)).copy(files = listOf("a.csv", "b.csv"))
        state = state.copy(chat = AssistantState(true, listOf(turn)))
        show()
        compose.onNodeWithText("a.csv").assertIsDisplayed()
        compose.onNodeWithText("b.csv").assertIsDisplayed()
    }
}
