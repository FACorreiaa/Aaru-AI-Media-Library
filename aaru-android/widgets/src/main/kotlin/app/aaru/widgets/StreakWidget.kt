package app.aaru.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.rules.on
import app.aaru.rules.week
import java.time.ZonedDateTime

/** The streak as it stands today, and the last seven days (WID-007). */
internal class StreakWidget : AaruWidget() {
    @Composable
    override fun Content(snapshot: WidgetSnapshot, now: ZonedDateTime, art: Artwork) {
        val streak = snapshot.streak ?: return SetUp()
        val context = LocalContext.current
        val today = now.toLocalDate()
        val summary = streak.on(today)
        val week = streak.week(today)
        val alive = summary.current > 0
        val ask = if (alive && !summary.today) context.getString(R.string.widget_tick_today) else null
        val says = context.resources.getQuantityString(
            R.plurals.widget_streak_says,
            summary.current,
            summary.current,
            week.count { it }
        )
        Column(GlanceModifier.fillMaxSize().semantics { contentDescription = context.parts(says, ask) }) {
            // The flame goes first when large text needs its place.
            if (LocalSize.current.height >= 44.dp + context.textScale * 84.dp) {
                Image(
                    ImageProvider(R.drawable.widget_flame),
                    contentDescription = null,
                    modifier = GlanceModifier.size(20.dp),
                    colorFilter = ColorFilter.tint(if (alive) Tint.accent else Tint.muted)
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            Words(context.number(summary.current), 30.sp, strong = true)
            Words(context.getString(R.string.widget_day_streak), color = Tint.muted)
            Spacer(GlanceModifier.height(4.dp))
            Bars(week)
            if (ask != null) Words(ask, Type.small, Tint.muted)
        }
    }
}

/** Seven, oldest first. The gaps are inside them: Glance draws ten things in a row and drops the rest. */
@Composable
private fun Bars(week: List<Boolean>) = Row(GlanceModifier.fillMaxWidth()) {
    week.forEach { active ->
        val bar = if (active) R.drawable.widget_bar else R.drawable.widget_bar_idle
        Box(GlanceModifier.defaultWeight().padding(end = 3.dp)) {
            Box(GlanceModifier.fillMaxWidth().height(8.dp).background(ImageProvider(bar))) {}
        }
    }
}
