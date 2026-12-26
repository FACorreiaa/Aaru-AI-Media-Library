package app.aaru.feature.imports

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportStart
import app.aaru.data.imports.PickedFile
import app.aaru.rules.ImportSource
import app.aaru.rules.MOST_EXPORT_BYTES
import app.aaru.rules.MOST_HISTORY_BYTES
import app.aaru.shelf.NameSaving
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImportsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val imports = FakeImports(queued, running, planned, imported, failed)
    private val files = FakeFiles()
    private val trakt = FakeTrakt()
    private val saved = SavedStateHandle()
    private val file = Uri.parse("content://a/1")

    private fun TestScope.model() =
        ImportsViewModel(imports, files, trakt, saved).also { it.state.launchIn(backgroundScope) }

    @Test
    fun `what is under way is apart from what is done, and both follow the page`() = runTest(main.dispatcher) {
        val model = model()
        model.watch()
        assertEquals(listOf(queued, running, planned), model.state.value.underWay)
        assertEquals(listOf(imported, failed), model.state.value.done)
        assertEquals(TraktConnection(false), model.state.value.trakt)
        assertEquals(listOf("watch"), imports.asked)
    }

    @Test
    fun `a picked file goes to the source the picker was opened for, also after the app was closed`() =
        runTest(main.dispatcher) {
            model().picking(ImportSource.Spotify)
            val model = model()
            model.begun.test {
                model.picked(file)
                assertEquals(Begun.Import(queued.id), awaitItem())
                assertEquals(ImportSource.Spotify, (imports.started.single() as ImportStart.Export).source)
                assertEquals(MOST_HISTORY_BYTES, files.most)
                model.picked(file)
                expectNoEvents()
                model.picking(ImportSource.Imdb)
                model.picked(null)
                model.picked(file)
                expectNoEvents()
                assertEquals("neither was asked for", 1, imports.started.size)
            }
        }

    @Test
    fun `a file that is too large or cannot be read is not sent`() = runTest(main.dispatcher) {
        val model = model()
        model.begun.test {
            files.answer = PickedFile.TooLarge
            model.picking(ImportSource.Imdb)
            model.picked(file)
            assertEquals(Begun.Not(NotBegun.TooLarge(ImportSource.Imdb)), awaitItem())
            assertEquals(MOST_EXPORT_BYTES, files.most)
            files.answer = PickedFile.Unreadable
            model.picking(ImportSource.Imdb)
            model.picked(file)
            assertEquals(Begun.Not(NotBegun.Unreadable), awaitItem())
        }
        assertEquals(emptyList<ImportStart>(), imports.started)
        assertNull("the next one can begin", model.state.value.doing)
    }

    @Test
    fun `the username is asked for until its import is under way`() = runTest(main.dispatcher) {
        val model = model()
        val refused = CallResult.Refused("AniList has no user ann.")
        model.ask(ImportSource.AniList)
        imports.answer = CompletableDeferred()
        model.account("ann")
        assertEquals(Asking(ImportSource.AniList, NameSaving(saving = true)), model.state.value.asking)
        imports.answer.complete(refused)
        assertEquals(Asking(ImportSource.AniList, NameSaving(problem = refused)), model.state.value.asking)
        imports.answer = CompletableDeferred(CallResult.Done(queued))
        model.begun.test {
            model.account("anne")
            assertEquals(Begun.Import(queued.id), awaitItem())
        }
        assertNull(model.state.value.asking)
        assertEquals(ImportStart.Account(ImportSource.AniList, "anne"), imports.started.last())
    }

    @Test
    fun `Trakt is opened, imported from and disconnected, one at a time`() = runTest(main.dispatcher) {
        val model = model()
        model.begun.test {
            model.trakt(TraktStep.Connect)
            assertEquals(Begun.Page("https://trakt.tv/oauth/authorize"), awaitItem())
            trakt.returned("failed")
            assertEquals(Begun.Not(NotBegun.TraktFailed), awaitItem())
            imports.answer = CompletableDeferred()
            model.trakt(TraktStep.Import)
            assertEquals(TraktStep.Import, model.state.value.doing)
            model.trakt(TraktStep.Disconnect)
            assertNull("it waits for its turn", trakt.connection.value)
            imports.answer.complete(CallResult.Offline)
            assertEquals(Begun.Not(NotBegun.Failed(CallResult.Offline)), awaitItem())
            model.trakt(TraktStep.Disconnect)
            assertEquals(TraktConnection(false), model.state.value.trakt)
        }
    }
}
