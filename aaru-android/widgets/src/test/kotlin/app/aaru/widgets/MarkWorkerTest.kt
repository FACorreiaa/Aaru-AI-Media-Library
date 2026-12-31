package app.aaru.widgets

import android.app.Application
import android.os.Looper
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.data.widgets.Widgets
import dagger.hilt.internal.GeneratedComponent
import dagger.hilt.internal.GeneratedComponentManager
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** What the tap left for later is done, and a save that failed is said. */
@RunWith(RobolectricTestRunner::class)
@Config(application = MarkWorkerTest.App::class)
class MarkWorkerTest {
    /** Gives the worker what the app's Hilt component would. */
    class App :
        Application(),
        GeneratedComponentManager<Any> {
        internal val marked = mutableListOf<Pair<UUID, EpisodeRef>>()
        internal var saves = true

        private val widgets = object : Widgets {
            override val snapshots = MutableStateFlow<WidgetSnapshot?>(null)

            override suspend fun refresh() = Unit

            override suspend fun follow(wanted: () -> Boolean) = Unit

            override suspend fun markWatched(item: UUID, episode: EpisodeRef): Boolean {
                marked += item to episode
                return saves
            }
        }

        override fun generatedComponent(): Any = object : WidgetEntry, GeneratedComponent {
            override fun widgets() = widgets

            override fun updates() = error("not asked for")

            override fun clock() = Clock.systemUTC()
        }
    }

    private val app = RuntimeEnvironment.getApplication() as App

    private fun work(): ListenableWorker.Result {
        val input = Data
            .Builder()
            .putString("item", severance.libraryItemId.toString())
            .putInt("season", 2)
            .putInt("number", 8)
            .build()
        val worker = TestListenableWorkerBuilder<MarkWorker>(app, input).build()
        // Off the main thread, as WorkManager does it: the message needs that one, which is this test's.
        val result = CoroutineScope(Dispatchers.Default).async { withTimeout(10_000) { worker.doWork() } }
        while (!result.isCompleted) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        return runBlocking { result.await() }
    }

    @Test
    fun `the episode the tap named is marked`() {
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals(listOf(severance.libraryItemId to EpisodeRef(2, 8)), app.marked)
        assertEquals(null, ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `one that could not be saved says so, and is not tried again behind the user's back`() {
        app.saves = false
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals(app.getString(R.string.widget_not_saved), ShadowToast.getTextOfLatestToast())
    }
}
