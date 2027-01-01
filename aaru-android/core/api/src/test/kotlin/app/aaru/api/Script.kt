package app.aaru.api

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockResponseBody
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okio.BufferedSink

/**
 * Answers from a list, in order; the last answer repeats (iOS: `ScriptedTransport`). The request at
 * index [holding] waits for [release] and only then takes its answer.
 */
internal class Script(vararg answers: MockResponse, private val holding: Int = -1) : Dispatcher() {
    private val left = ArrayDeque(answers.toList())
    private val held = CountDownLatch(1)
    private val arrived = CountDownLatch(1)
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    val asked: List<String> get() = requests.map { "${it.method} ${it.url.encodedPath}" }
    val bodies: List<String> get() = requests.map { it.body?.utf8().orEmpty() }

    override fun dispatch(request: RecordedRequest): MockResponse {
        val index = synchronized(left) { requests.add(request).let { requests.lastIndex } }
        if (index == holding) {
            arrived.countDown()
            held.within()
        }
        return synchronized(left) { if (left.size > 1) left.removeFirst() else left.first() }
    }

    fun awaitHeld() = arrived.within()

    fun release() = held.countDown()

    override fun close() = release()
}

/** Waits, but never for ever: a test that goes wrong fails instead of hanging. */
internal fun CountDownLatch.within(seconds: Long = 10) = check(await(seconds, TimeUnit.SECONDS)) { "waited in vain" }

internal fun json(code: Int, body: String): MockResponse =
    MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

internal fun delta(text: String) = "event: delta\ndata: {\"text\":\"$text\"}\n\n"

internal const val DONE = "event: done\ndata: {\"turnId\":\"00000000-0000-0000-0000-0000000000d1\"}\n\n"

private fun stream() = MockResponse.Builder().addHeader("Content-Type", "text/event-stream")

/** A whole answer, cut into pieces that do not fall on its lines. */
internal fun frames(vararg text: String): MockResponse = stream().chunkedBody(text.joinToString(""), PIECE).build()

/** An answer whose connection is lost after [text]. */
internal fun lostAfter(text: String): MockResponse = stream()
    .body(Written(text.length + 1L) { it.writeUtf8(text) })
    .onResponseEnd(SocketEffect.CloseSocket())
    .build()

/** An answer [write] puts out as it likes, until it returns or the app hangs up. */
internal fun written(write: (BufferedSink) -> Unit): MockResponse =
    stream().body(Written(-1, write)).onResponseEnd(SocketEffect.CloseSocket()).build()

private class Written(override val contentLength: Long, private val write: (BufferedSink) -> Unit) : MockResponseBody {
    override fun writeTo(sink: BufferedSink) {
        write(sink)
        sink.flush()
    }
}

private const val PIECE = 7
