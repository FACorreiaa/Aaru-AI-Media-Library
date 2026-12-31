package app.aaru.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.aaru.data.di.ApplicationScope
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.data.widgets.Widgets
import app.aaru.rules.nextWidgetChange
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps the widgets on the home screen level with the app, and right while it is closed: they are drawn
 * again when the snapshot changes and when the time makes them read differently, and what they show is read
 * from the server about once an hour. With no widget on the home screen nothing of this runs.
 */
@Singleton
public class WidgetUpdates @Inject internal constructor(
    @param:ApplicationContext private val context: Context,
    private val widgets: Widgets,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope
) {
    private val turned = MutableStateFlow(0)
    private val look = Configuration(context.resources.configuration)

    /** Grows when the time has changed what a widget says. */
    internal val turns: StateFlow<Int> = turned.asStateFlow()

    private val work get() = WorkManager.getInstance(context)

    /** For as long as the process lives, whatever started it. */
    public fun start() {
        scope.launch { widgets.snapshots.collect { if (placed()) draw(it) } }
        scope.launch { widgets.follow(::placed) }
    }

    /** The first widget was placed, or the last one taken away. */
    internal fun arrange() {
        if (placed()) {
            work.enqueueUniquePeriodicWork(HOURLY, ExistingPeriodicWorkPolicy.KEEP, hourly)
            readSoon()
        } else {
            listOf(HOURLY, SOON, TURN).forEach(work::cancelUniqueWork)
        }
    }

    /**
     * The theme, the text size or the language is another one. Only a process that is running hears of it;
     * otherwise the widgets stay as they are until the next read, within the hour.
     */
    public fun restyled(now: Configuration) {
        if (look.updateFrom(now) and LOOKS != 0) scope.launch { turn() }
    }

    /** The time has changed what they say. */
    internal suspend fun turn() {
        if (placed()) draw(widgets.snapshots.first())
    }

    private fun placed(): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return every.any { (_, receiver) -> manager.getAppWidgetIds(ComponentName(context, receiver)).isNotEmpty() }
    }

    private suspend fun draw(snapshot: WidgetSnapshot?) {
        turned.update { it + 1 }
        every.forEach { (widget, _) -> widget.updateAll(context) }
        if (snapshot == null) {
            work.cancelUniqueWork(TURN)
            return
        }
        val now = ZonedDateTime.now(clock)
        val wait = Duration.between(now.toInstant(), nextWidgetChange(snapshot.airings, now))
        val next = OneTimeWorkRequestBuilder<TurnWorker>().setInitialDelay(wait).build()
        work.enqueueUniqueWork(TURN, ExistingWorkPolicy.REPLACE, next)
        // Nothing in the app reads the streak yet, so a new sign-in has none.
        if (snapshot.streak == null) readSoon()
    }

    private fun readSoon() {
        val once = OneTimeWorkRequestBuilder<ReadWorker>().setConstraints(online).build()
        work.enqueueUniqueWork(SOON, ExistingWorkPolicy.KEEP, once)
    }

    private companion object {
        const val LOOKS = ActivityInfo.CONFIG_UI_MODE or ActivityInfo.CONFIG_FONT_SCALE or ActivityInfo.CONFIG_LOCALE

        const val HOURLY = "widgets hourly"
        const val SOON = "widgets soon"
        const val TURN = "widgets turn"

        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val hourly = PeriodicWorkRequestBuilder<ReadWorker>(Duration.ofHours(1)).setConstraints(online).build()

        /** Each widget, and what the launcher knows it by. */
        val every = listOf(
            UpNextWidget() to UpNextReceiver::class.java,
            CountdownWidget() to CountdownReceiver::class.java,
            WeekWidget() to WeekReceiver::class.java,
            ListeningWidget() to ListeningReceiver::class.java,
            StreakWidget() to StreakReceiver::class.java
        )
    }
}

/** Reads what the widgets show. That draws them, when it is anything new. */
internal class ReadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        applicationContext.widgetEntry.widgets().refresh()
        return Result.success()
    }
}

internal class TurnWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        applicationContext.widgetEntry.updates().turn()
        return Result.success()
    }
}
