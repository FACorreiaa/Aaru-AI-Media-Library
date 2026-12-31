package app.aaru.widgets

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/** What the launcher talks to. */
internal abstract class AaruWidgetReceiver(override val glanceAppWidget: GlanceAppWidget) : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        context.widgetEntry.updates().arrange()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        context.widgetEntry.updates().arrange()
    }
}

internal class UpNextReceiver : AaruWidgetReceiver(UpNextWidget())

internal class CountdownReceiver : AaruWidgetReceiver(CountdownWidget())

internal class WeekReceiver : AaruWidgetReceiver(WeekWidget())

internal class ListeningReceiver : AaruWidgetReceiver(ListeningWidget())

internal class StreakReceiver : AaruWidgetReceiver(StreakWidget())

/** The user, or a journey, has set the clock. */
internal class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_CHANGED && intent.action != Intent.ACTION_TIMEZONE_CHANGED) return
        val turn = OneTimeWorkRequestBuilder<TurnWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork("widgets clock", ExistingWorkPolicy.REPLACE, turn)
    }
}
