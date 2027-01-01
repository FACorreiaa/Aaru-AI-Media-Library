package app.aaru.feature.sports

import androidx.compose.runtime.snapshots.Snapshot
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.data.CallResult
import app.aaru.rules.ref
import app.aaru.testing.MainDispatcherRule
import java.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** One match, one team, and finding them. */
@OptIn(ExperimentalCoroutinesApi::class)
class PageViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val sports = FakeSports()
    private val here = FakeHere()
    private val clock = Clock.fixed(kickedOff.toInstant(), kickedOff.zone)

    private fun onEvent(check: TestScope.(EventViewModel) -> Unit) = runTest(main.dispatcher) {
        val model = EventViewModel("902", sports, here, clock, Marking(FakeMarks()))
        val shown = launch { model.follow() }
        runCurrent()
        check(model)
        shown.cancel()
    }

    @Test
    fun `a live match is read again until it is over`() = onEvent { model ->
        val over = derbyDetail.copy(event = derby.copy(status = SportEventStatus.finished))
        sports.event = CallResult.Done(over)
        advanceTimeBy(91.seconds)
        assertEquals(over, model.state.value.detail.value)
        advanceTimeBy(600.seconds)
        assertEquals(listOf("event 902", "event 902"), sports.asked)
    }

    @Test
    fun `the league's table is read once it is unfolded`() = onEvent { model ->
        assertEquals(listOf("event 902"), sports.asked)
        model.foldTable()
        runCurrent()
        assertEquals("table 4328", sports.asked.last())
        assertEquals(table, model.state.value.table.value)
    }

    @Test
    fun `a country is saved and the channels read again, and one that was not says why`() = onEvent { model ->
        model.watchIn("ES")
        runCurrent()
        assertEquals("ES", here.setting.value?.watchCountryCode)
        assertEquals(2, sports.asked.count { it == "event 902" })
        assertEquals(Unit, model.saved.nowOrNull(this))
        here.answer = CallResult.Offline
        here.gate = CompletableDeferred()
        model.watchIn(null)
        runCurrent()
        assertEquals("the saved one is being removed", "", model.state.value.saving)
        here.gate?.complete(Unit)
        runCurrent()
        assertNull(model.state.value.saving)
        assertEquals(CallResult.Offline, model.state.value.notSaved)
        assertNull("the picker stays open", model.saved.nowOrNull(this))
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.nowOrNull(scope: TestScope): T? {
        var got: T? = null
        val wait = scope.launch { got = first() }
        scope.runCurrent()
        wait.cancel()
        return got
    }

    @Test
    fun `a team still being fetched is read again within seconds`() = runTest(main.dispatcher) {
        sports.page = CallResult.Done(arsenalPage.copy(live = emptyList(), pending = true))
        val model = EntityViewModel(arsenal.ref, sports, clock, Marking(FakeMarks()))
        val shown = launch { model.follow() }
        runCurrent()
        sports.page = CallResult.Done(arsenalPage.copy(live = emptyList()))
        advanceTimeBy(60.seconds)
        assertEquals(listOf("page 133604", "page 133604"), sports.asked)
        assertEquals(false, model.state.value.page.value?.pending)
        shown.cancel()
    }

    @Test
    fun `a name is looked for after a pause, from two letters on, and again among one kind`() =
        runTest(main.dispatcher) {
            val model = FindViewModel(sports, Marking(FakeMarks()))
            fun type(text: String) {
                model.words.edit { replace(0, length, text) }
                Snapshot.sendApplyNotifications()
                runCurrent()
            }
            runCurrent()
            assertEquals(listOf("picks"), sports.asked)
            type("a")
            advanceTimeBy(301.milliseconds)
            assertNull(model.state.value.found)
            type("ars")
            type("arse")
            advanceTimeBy(301.milliseconds)
            model.only(SportEntityKind.team)
            advanceTimeBy(301.milliseconds)
            assertEquals(listOf("picks", "find arse null", "find arse team"), sports.asked)
            assertEquals(listOf(arsenal), model.state.value.found?.value?.items)
            sports.found = CallResult.Offline
            model.again()
            advanceTimeBy(301.milliseconds)
            assertEquals(CallResult.Offline, model.state.value.found?.problem)
        }
}
