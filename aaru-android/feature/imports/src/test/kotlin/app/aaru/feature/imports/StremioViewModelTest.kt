package app.aaru.feature.imports

import androidx.lifecycle.SavedStateHandle
import app.aaru.api.generated.models.StremioLink
import app.aaru.data.CallResult
import app.aaru.data.imports.StremioLinks
import app.aaru.data.imports.StremioPoll
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.net.URI
import java.time.OffsetDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StremioViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class Links : StremioLinks {
        var started = 0
        val polled = mutableListOf<String>()
        val answers = ArrayDeque<StremioPoll>()

        override suspend fun start(): CallResult<StremioLink> {
            started += 1
            val at = OffsetDateTime.parse("2026-12-26T09:00:00Z")
            return CallResult.Done(StremioLink("ABC$started", URI("https://a/link"), URI("https://a/qr.png"), at))
        }

        override suspend fun poll(code: String): StremioPoll {
            polled += code
            return answers.removeFirst()
        }
    }

    private val links = Links()
    private val saved = SavedStateHandle()

    @Test
    fun `it asks every few seconds until the code is approved`() = runTest(main.dispatcher) {
        links.answers += listOf(StremioPoll.Pending, StremioPoll.Pending, StremioPoll.Approved(queued))
        val model = StremioViewModel(links, saved)
        model.begun.test {
            model.watch()
            assertEquals(Begun.Import(queued.id), awaitItem())
        }
        assertEquals(List(3) { "ABC1" }, links.polled)
        assertEquals(6_000L, currentTime)
        assertNull("it is used up", StremioViewModel(links, saved).state.value.code)
    }

    @Test
    fun `the code outlives the app, which the browser may push out`() = runTest(main.dispatcher) {
        val why = CallResult.Refused("The code expired.")
        links.answers += StremioPoll.Pending
        runCatching { StremioViewModel(links, saved).watch() }
        val model = StremioViewModel(links, saved)
        assertEquals(StremioCode("ABC1", "https://a/link", "https://a/qr.png"), model.state.value.code)
        links.answers += StremioPoll.Ended(why)
        model.watch()
        assertEquals(1, links.started)
        assertEquals(StremioState(problem = why), model.state.value)
        model.watch()
        assertEquals("it waits for the user", 1, links.started)
        links.answers += StremioPoll.Approved(queued)
        model.retry()
        model.watch()
        assertEquals("ABC2", links.polled.last())
    }
}
