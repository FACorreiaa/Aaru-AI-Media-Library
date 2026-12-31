package app.aaru.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration as Look
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.data.widgets.Widgets
import java.time.Clock
import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What runs while the app is closed, and that nothing does without a widget. */
@RunWith(RobolectricTestRunner::class)
class WidgetUpdatesTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val widgets = object : Widgets {
        override val snapshots = MutableStateFlow<WidgetSnapshot?>(full)

        override suspend fun refresh() = Unit

        override suspend fun follow(wanted: () -> Boolean) = Unit

        override suspend fun markWatched(item: UUID, episode: EpisodeRef) = true
    }

    private val updates = WidgetUpdates(context, widgets, Clock.fixed(now.toInstant(), now.zone), scope)

    @Before
    fun work() = WorkManagerTestInitHelper.initializeTestWorkManager(
        context,
        Configuration.Builder().setExecutor(SynchronousExecutor()).build()
    )

    @After
    fun end() = scope.cancel()

    private fun place() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).setAllowedToBindAppWidgets(true)
        manager.bindAppWidgetIdIfAllowed(1, ComponentName(context, StreakReceiver::class.java))
    }

    private fun waiting(name: String): WorkInfo? = WorkManager
        .getInstance(context)
        .getWorkInfosForUniqueWork(name)
        .get()
        .singleOrNull { !it.state.isFinished }

    @Test
    fun `a widget on the home screen reads every hour, when there is a network`() {
        place()
        updates.arrange()
        val hourly = checkNotNull(waiting("widgets hourly"))
        assertEquals(Duration.ofHours(1).toMillis(), hourly.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, hourly.constraints.requiredNetworkType)
        assertTrue("and now, not in an hour", waiting("widgets soon") != null)
    }

    @Test
    fun `with no widget there is nothing to do`() = runBlocking {
        updates.arrange()
        updates.turn()
        assertEquals(listOf(null, null, null), listOf("widgets hourly", "widgets soon", "widgets turn").map(::waiting))
    }

    @Test
    fun `it is drawn again when the time changes what it says`() = runBlocking {
        place()
        updates.turn()
        // The one at eight in the evening is an episode; nine in the evening here.
        assertEquals(Duration.ofHours(6).toMillis(), waiting("widgets turn")?.initialDelayMillis)
        widgets.snapshots.value = null
        updates.turn()
        assertEquals("signed out", null, waiting("widgets turn"))
    }

    @Test
    fun `another theme or text size draws them again, turning the phone does not`() {
        place()
        val phone = context.resources.configuration
        val drawn = updates.turns.value
        updates.restyled(Look(phone).apply { orientation = Look.ORIENTATION_LANDSCAPE })
        assertEquals(drawn, updates.turns.value)
        updates.restyled(Look(phone).apply { uiMode = Look.UI_MODE_TYPE_NORMAL or Look.UI_MODE_NIGHT_YES })
        assertEquals(drawn + 1, updates.turns.value)
        updates.restyled(Look(phone).apply { fontScale = 2f })
        assertTrue(updates.turns.value > drawn + 1)
    }

    @Test
    fun `a streak not read yet is asked for`() = runBlocking {
        place()
        updates.turn()
        assertEquals(null, waiting("widgets soon"))
        widgets.snapshots.value = full.copy(streak = null)
        updates.turn()
        assertTrue(waiting("widgets soon") != null)
    }
}
