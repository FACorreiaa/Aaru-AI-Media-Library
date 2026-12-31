package app.aaru.widgets

import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.design.AaruDarkColors
import app.aaru.design.AaruLightColors
import app.aaru.design.AaruSpace
import app.aaru.rules.AppLink
import app.aaru.rules.Countdown
import app.aaru.rules.episode
import java.time.Duration
import java.time.ZonedDateTime

/** What just came out, or what comes next and when (WID-003). */
internal class CountdownWidget : AaruWidget() {
    @Composable
    override fun Content(snapshot: WidgetSnapshot, now: ZonedDateTime, art: Artwork) {
        val context = LocalContext.current
        val countdown = Countdown.of(snapshot.airings, now)
        if (countdown == null) {
            Words(context.getString(R.string.widget_nothing_airing), color = Tint.muted, lines = 2)
            return
        }
        val airing = countdown.airing
        val fit = CountdownFit.of(LocalSize.current.height, context.textScale)
        Column(GlanceModifier.fillMaxSize().clickable(open(context, AppLink.Title(airing.libraryItemId)))) {
            if (fit.heading) Words(context.getString(R.string.widget_next), Type.small, Tint.accent, strong = true)
            Words(airing.title.title, Type.heading, strong = true, lines = fit.titleLines)
            Words(context.parts(context.code(airing.episode), airing.episodeName), color = Tint.muted)
            Spacer(GlanceModifier.defaultWeight())
            when (val time = countdown.time) {
                Countdown.Time.Out ->
                    Words(context.getString(R.string.widget_out_now), Type.heading, Tint.gold, strong = true)

                Countdown.Time.Soon -> Clock(Duration.between(now.toOffsetDateTime(), airing.airsAt))

                is Countdown.Time.On -> Day(context.whenWords(time.day, airing, now.zone))
            }
            if (fit.heading) airing.title.network?.let { Words(it, Type.small, Tint.muted) }
        }
    }
}

/** What a height has room for beside the title, the episode and when, which are always there. */
internal data class CountdownFit(val titleLines: Int, val heading: Boolean) {
    companion object {
        private val around = 2 * AaruSpace.medium

        /** One line of the title, the episode and when, at the usual text size. */
        private val always = 62.dp
        private val line = 22.dp

        /** "Next episode", and the network. */
        private val more = 29.dp

        fun of(height: Dp, textScale: Float): CountdownFit {
            val room = (height - around) / textScale - always
            return CountdownFit(titleLines = if (room >= line) 2 else 1, heading = room >= line + more)
        }
    }
}

/** Counted down by the launcher, second by second, without waking the app. */
@Composable
private fun Clock(left: Duration) {
    val context = LocalContext.current
    val clock = RemoteViews(context.packageName, R.layout.widget_clock)
    val end = SystemClock.elapsedRealtime() + left.toMillis()
    clock.setChronometer(R.id.widget_when, end, context.getString(R.string.widget_in), true)
    OneLine(clock)
}

@Composable
private fun Day(words: String) {
    val day = RemoteViews(LocalContext.current.packageName, R.layout.widget_day)
    day.setTextViewText(R.id.widget_when, words)
    OneLine(day)
}

/** Left to themselves they take all the height there is. */
@Composable
private fun OneLine(views: RemoteViews) {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val (light, dark) = AaruLightColors.accent.toArgb() to AaruDarkColors.accent.toArgb()
        views.setColorInt(R.id.widget_when, "setTextColor", light, dark)
    } else {
        views.setTextColor(R.id.widget_when, Tint.accent.getColor(context).toArgb())
    }
    AndroidRemoteViews(views, GlanceModifier.fillMaxWidth().height(context.textScale * 24.dp))
}
