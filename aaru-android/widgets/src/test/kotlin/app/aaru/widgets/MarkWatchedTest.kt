package app.aaru.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A tap runs in a broadcast, which has ten seconds. The network may take longer. */
@RunWith(RobolectricTestRunner::class)
class MarkWatchedTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val started = CopyOnWriteArrayList<Data>()

    /** A save that never comes back. */
    private inner class Hanging(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result {
            started += inputData
            awaitCancellation()
        }
    }

    private val hangs = object : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters
        ): ListenableWorker? =
            if (workerClassName == MarkWorker::class.java.name) Hanging(appContext, workerParameters) else null
    }

    @Before
    fun work() = WorkManagerTestInitHelper.initializeTestWorkManager(
        context,
        Configuration
            .Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(hangs)
            .build()
    )

    @Test
    fun `a tap does not wait for the network, and a second one on the way adds nothing`() = runBlocking {
        val tap = MarkWatched()
        val widget = object : GlanceId {}
        withTimeout(5_000) {
            repeat(2) { tap.onAction(context, widget, MarkWatched.of(severance)) }
            while (started.isEmpty()) delay(10)
        }
        val asked = started.single()
        assertEquals(severance.libraryItemId.toString(), asked.getString("item"))
        assertEquals(2 to 8, asked.getInt("season", 0) to asked.getInt("number", 0))
    }
}
