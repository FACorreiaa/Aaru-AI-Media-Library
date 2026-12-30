package app.aaru.feature.settings

import android.net.Uri
import app.aaru.data.CallResult
import app.aaru.data.account.ExportFile
import app.aaru.data.account.ExportFormat
import app.aaru.data.account.Exports
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExportViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val file = ExportFile("aaru-library-2026-12-30.csv", "text/csv", byteArrayOf(1))
    private val place = Uri.parse("content://documents/1")

    private inner class Made : Exports {
        val asked = mutableListOf<ExportFormat>()
        val saved = mutableListOf<Pair<ExportFile, Uri>>()
        var gate = CompletableDeferred(Unit)
        var answer: CallResult<ExportFile> = CallResult.Done(file)
        var saves = true

        override suspend fun make(format: ExportFormat): CallResult<ExportFile> {
            asked += format
            gate.await()
            return answer
        }

        override suspend fun save(file: ExportFile, to: Uri): Boolean {
            saved += file to to
            return saves
        }
    }

    private val exports = Made()
    private val model = ExportViewModel(exports)
    private val state get() = model.state.value

    @Test
    fun `one export at a time, saved where the user chose`() = runTest(main.dispatcher) {
        exports.gate = CompletableDeferred()
        model.toSave.test {
            model.make(ExportFormat.Library)
            model.make(ExportFormat.Everything)
            assertEquals(ExportState(making = ExportFormat.Library), state)
            exports.gate.complete(Unit)
            assertEquals(file, awaitItem())
            model.picked(place)
        }
        assertEquals(listOf(ExportFormat.Library), exports.asked)
        assertEquals(listOf(file to place), exports.saved)
        assertEquals(ExportState(came = Exported.Saved), state)
    }

    @Test
    fun `choosing no place saves nothing, and says nothing`() = runTest(main.dispatcher) {
        model.make(ExportFormat.Library)
        model.picked(null)
        assertEquals(emptyList<Any>(), exports.saved)
        assertEquals(ExportState(), state)
    }

    @Test
    fun `an export that was not made is not saved`() = runTest(main.dispatcher) {
        exports.answer = CallResult.Offline
        model.toSave.test {
            model.make(ExportFormat.Everything)
            expectNoEvents()
        }
        assertEquals(ExportState(came = Exported.NotMade(CallResult.Offline)), state)
    }

    @Test
    fun `a file that could not be written is said to be`() = runTest(main.dispatcher) {
        exports.saves = false
        model.make(ExportFormat.Library)
        model.picked(place)
        assertEquals(ExportState(came = Exported.NotSaved), state)
    }

    /** Android may end the app while its file picker is open. The place comes back, the file does not. */
    @Test
    fun `a place chosen for a file that is gone is not said to have it`() = runTest(main.dispatcher) {
        model.picked(place)
        assertEquals(ExportState(came = Exported.NotSaved), state)
        assertEquals(emptyList<Any>(), exports.saved)
    }
}
