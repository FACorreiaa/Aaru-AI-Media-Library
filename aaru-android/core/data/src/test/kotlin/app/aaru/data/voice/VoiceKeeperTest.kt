package app.aaru.data.voice

import app.aaru.api.AaruClient
import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import app.aaru.data.voice.VoiceState.Phase
import app.aaru.testing.ApiServerRule
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The real upload against a stand-in server; only the microphone, the speaker and the chat are made up. */
class VoiceKeeperTest {
    @get:Rule
    val server = ApiServerRule()

    private val did = Diary()
    private val recorder = FakeRecorder(did)
    private val speaker = FakeSpeaker(did)
    private val assistant = AskedAssistant()
    private val settings = MuteSetting()
    private val sharing = RefusedSharing()
    private val voice: VoiceKeeper by lazy {
        val uploads = AaruClient.voice(server.url, AaruClient.http(server.url, { "t1" }, { }))
        VoiceKeeper(
            VoiceEar(recorder, Transcripts(uploads, sharing)),
            ReplyReader(speaker, assistant, settings),
            assistant,
            CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )
    }

    private fun words(text: String, language: String = "english") =
        server.answer(200, """{"text":"$text","language":"$language"}""")

    private suspend fun <T> soon(wait: suspend () -> T): T = withTimeout(WAIT) { wait() }

    private suspend fun until(phase: Phase) = soon { voice.state.first { it.phase == phase } }

    private suspend fun problem() = soon { voice.state.first { it.problem != null } }

    private suspend fun until(entry: String) = soon { while (entry !in did) delay(STEP) }

    private suspend fun askAloud(text: String = "what is on?") {
        recorder.readings = FakeRecorder.question
        words(text)
        voice.listen()
        soon { assistant.asked.receive() }
    }

    @Test
    fun `a question is heard until the quiet, sent, asked, and its answer read aloud`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.question
        words("what is on?", "portuguese")
        voice.listen(ChatHint("calendar"))
        assertEquals("what is on?" to ChatHint("calendar"), soon { assistant.asked.receive() })
        assertEquals(VoiceState(), voice.state.value)
        val sent = server.server.takeRequest()
        assertEquals("/v1/chats/transcribe", sent.target)
        assertEquals("audio/mp4", sent.headers["Content-Type"])
        assertEquals("2.5", sent.headers["X-Audio-Seconds"])
        assertEquals(listOf<Byte>(1, 2, 3), sent.body?.toByteArray()?.toList())
        assistant.replies(ChatReply("It"))
        assertTrue("not before it is all there", speaker.spoken.tryReceive().isFailure)
        assistant.replies(ChatReply("It is *Dune*.", state = State.Answered))
        assertEquals("portuguese: It is *Dune*.", soon { speaker.spoken.receive() })
    }

    @Test
    fun `the recording is deleted before its words come back`(): Unit = runBlocking {
        askAloud()
        assertEquals(listOf("start", "stop", "discard"), did.dropWhile { it != "start" })
    }

    @Test
    fun `the user can end it, and then it is sent as it is`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.speech
        words("what is on?")
        voice.listen()
        until(Phase.Listening)
        soon { voice.level.first { it > 0 } }
        voice.finish()
        assertEquals("what is on?", soon { assistant.asked.receive() }.first)
        assertEquals(0f, voice.level.value)
    }

    @Test
    fun `nothing is sent when nobody spoke, or a call took the microphone`(): Unit = runBlocking {
        for (readings in listOf(FakeRecorder.nobody, FakeRecorder.speech + null)) {
            recorder.readings = readings
            voice.listen()
            assertEquals(VoiceState(problem = VoiceProblem.NotHeard), problem())
            voice.cancel()
        }
        assertEquals(0, server.server.requestCount)
        assertFalse("stop" in did)
    }

    @Test
    fun `a microphone that is nearly silent as it opens does not make the room a voice`(): Unit = runBlocking {
        recorder.readings = listOf(VoiceReading(-85f, 0.0), VoiceReading(-85f, 0.2), VoiceReading(-55f, 1.0)) +
            VoiceReading(-55f, 9.0)
        voice.listen()
        assertEquals(VoiceState(problem = VoiceProblem.NotHeard), problem())
        assertEquals(0, server.server.requestCount)
    }

    @Test
    fun `someone who talks on is sent after a minute`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.speech + VoiceReading(-20f, 60.0)
        words("what is on?")
        voice.listen()
        assertEquals("what is on?", soon { assistant.asked.receive() }.first)
    }

    @Test
    fun `without the microphone it says so`(): Unit = runBlocking {
        recorder.isAllowed = false
        voice.listen()
        assertEquals(VoiceProblem.NotAllowed, problem().problem)
        assertFalse("start" in did)
        recorder.isAllowed = true
        recorder.starts = false
        voice.listen()
        soon { voice.state.first { it.problem == VoiceProblem.NoMicrophone } }
        assertEquals(0, server.server.requestCount)
    }

    @Test
    fun `each refusal has its own words, and the server is asked again whether it has voice`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.question
        val refusals = listOf(
            422 to VoiceProblem.NotHeard,
            413 to VoiceProblem.TooLong,
            429 to VoiceProblem.TooMany,
            503 to VoiceProblem.Off,
            403 to VoiceProblem.Failed(CallResult.Refused("Allow it first."))
        )
        for ((status, why) in refusals) {
            server.answer(status, """{"code":"ai_sharing_required","message":"Allow it first."}""")
            voice.listen()
            assertEquals(why, problem().problem)
            voice.cancel()
        }
        soon { assistant.looks.receive() }
        assertEquals("only the 403 is about sharing", 1, sharing.refusals)
        server.server.close()
        voice.listen()
        assertEquals(VoiceProblem.Failed(CallResult.Offline), problem().problem)
    }

    @Test
    fun `words that are none are not asked`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.question
        words("  ")
        voice.listen()
        assertEquals(VoiceProblem.NotHeard, problem().problem)
    }

    @Test
    fun `closing the card deletes the recording and sends nothing`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.speech
        voice.listen()
        until(Phase.Listening)
        did.clear()
        voice.cancel()
        assertEquals(VoiceState(), voice.state.value)
        until("discard")
        delay(QUIET)
        assertEquals(VoiceState(), voice.state.value)
        assertEquals(0, server.server.requestCount)
        assertFalse("stop" in did)
    }

    @Test
    fun `leaving the app lets go of the microphone`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.speech
        voice.listen()
        until(Phase.Listening)
        did.clear()
        voice.leave()
        assertEquals(VoiceState(), voice.state.value)
        until("discard")
    }

    @Test
    fun `an answer is not read aloud once the app is left, muted, or the answer stopped`(): Unit = runBlocking {
        val silences = listOf<suspend () -> Unit>(
            { voice.leave() },
            { voice.setMuted(true) },
            { voice.cancel() }
        )
        for (silence in silences) {
            settings.isMuted.value = false
            askAloud()
            silence()
            assistant.replies(ChatReply("It is Dune.", state = State.Answered))
            delay(QUIET)
        }
        settings.isMuted.value = false
        askAloud()
        assistant.replies(ChatReply("It is", state = State.Cancelled))
        delay(QUIET)
        assertFalse("speak" in did)
    }

    @Test
    fun `muting, leaving or a typed question stops the reading midway`(): Unit = runBlocking {
        speaker.isLong = true
        for (stop in listOf<suspend () -> Unit>({ voice.setMuted(true) }, { voice.leave() }, { voice.cancel() })) {
            settings.isMuted.value = false
            askAloud()
            assistant.replies(ChatReply("It is Dune.", state = State.Answered))
            soon { speaker.spoken.receive() }
            did.clear()
            stop()
            until("silent")
        }
    }

    @Test
    fun `Aaru is silent before the microphone opens again`(): Unit = runBlocking {
        speaker.isLong = true
        askAloud()
        assistant.replies(ChatReply("It is Dune.", state = State.Answered))
        soon { speaker.spoken.receive() }
        did.clear()
        recorder.readings = FakeRecorder.speech
        voice.listen()
        until(Phase.Listening)
        assertEquals(listOf("silent", "start"), did.toList())
    }

    @Test
    fun `it does not listen while an answer is on its way, nor twice at once`(): Unit = runBlocking {
        recorder.readings = FakeRecorder.speech
        voice.listen()
        until(Phase.Listening)
        voice.listen()
        delay(QUIET)
        assertEquals(1, did.count { it == "start" })
        voice.cancel()
        assistant.ask("typed", null)
        voice.listen()
        assertEquals(VoiceState(), voice.state.value)
    }

    @Test
    fun `an answer that failed is read in the server's words, when it has some`(): Unit = runBlocking {
        askAloud()
        assistant.replies(ChatReply(state = State.Failed, problem = ChatProblem.Said("Too many questions today.")))
        assertEquals("english: Too many questions today.", soon { speaker.spoken.receive() })
    }

    private companion object {
        val WAIT = 10.seconds
        const val STEP = 10L

        /** Long enough for what must not happen to have happened. */
        const val QUIET = 300L
    }
}
