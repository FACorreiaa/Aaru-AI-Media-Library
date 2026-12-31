package app.aaru.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.design.AaruSpace
import app.aaru.rules.AppLink
import app.aaru.rules.WeekDay
import app.aaru.rules.weekOf
import java.time.ZoneId
import java.time.ZonedDateTime

/** Seven days from Monday, each with what airs (WID-004). */
internal class WeekWidget : AaruWidget() {
    @Composable
    override fun Content(snapshot: WidgetSnapshot, now: ZonedDateTime, art: Artwork) {
        val context = LocalContext.current
        val size = LocalSize.current
        val fit = WeekFit(
            perDay = WeekFit.perDay(size.height, context.textScale),
            roomy = size.width >= ROOMY,
            tight =
                context.textScale > 1.3f
        )
        Column(GlanceModifier.fillMaxSize()) {
            Words(context.getString(R.string.widget_week), color = Tint.accent, strong = true)
            Row(GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 4.dp)) {
                weekOf(snapshot.airings, now).forEach { day ->
                    // The gap is inside: Glance draws ten things in a row and drops the rest.
                    Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(end = 3.dp)) {
                        DayColumn(day, fit, now.zone)
                    }
                }
            }
        }
    }

    private companion object {
        /** From here a day is wide enough for the network and the time. */
        val ROOMY = 560.dp
    }
}

/**
 * How many episodes a day shows before "+2".
 *
 * @property roomy whether each says where and when.
 * @property tight whether the text is so large that a day has no room for the season.
 */
internal data class WeekFit(val perDay: Int, val roomy: Boolean, val tight: Boolean) {
    companion object {
        private const val MOST = 3
        private val around = 2 * AaruSpace.medium

        /** The heading, the day's number and name, and "+2" under its episodes. */
        private val fixed = 78.dp

        /** Two lines of the title, the code, and the gap to the next. */
        private val episode = 50.dp

        fun perDay(height: Dp, textScale: Float): Int =
            ((height - around - textScale * fixed) / (textScale * episode)).toInt().coerceIn(1, MOST)
    }
}

@Composable
private fun DayColumn(day: WeekDay, fit: WeekFit, zone: ZoneId) {
    val context = LocalContext.current
    val paper = if (day.isToday) R.drawable.widget_day_today else R.drawable.widget_day
    Column(GlanceModifier.fillMaxSize().background(ImageProvider(paper)).padding(2.dp)) {
        val head = GlanceModifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 1.dp)
        val ink = if (day.isToday) Tint.onAccent else Tint.ink
        Column(if (day.isToday) head.background(ImageProvider(R.drawable.widget_day_head)) else head) {
            Words(context.dayWords(day.date, "d"), Type.title, ink, strong = true)
            Words(context.dayWords(day.date, if (fit.tight) "EEEEE" else "EEE"), Type.tiny, ink, strong = true)
        }
        day.airings.take(fit.perDay).forEach { airing ->
            Spacer(GlanceModifier.height(3.dp))
            Airing(airing, if (fit.roomy) context.whereAndWhen(airing, zone) else null, fit.tight)
        }
        val more = day.airings.size - fit.perDay
        if (more > 0) {
            val words = context.getString(R.string.widget_week_more, more)
            Words(words, Type.tiny, Tint.muted, strong = true, modifier = GlanceModifier.padding(start = 3.dp))
        }
    }
}

/** What was watched stays, quieter. */
@Composable
private fun Airing(airing: CalendarEntry, detail: String?, tight: Boolean) {
    val context = LocalContext.current
    val code = context.getString(R.string.widget_week_code, airing.season, airing.number)
    val says = context.parts(context.parts(airing.title.title, code), detail)
        .let { if (airing.watched) context.getString(R.string.widget_week_watched, it) else it }
    val cell = GlanceModifier
        .fillMaxWidth()
        .clickable(open(context, AppLink.Title(airing.libraryItemId)))
        .semantics { contentDescription = says }
    val edge = when (airing.kind) {
        CalendarEntry.Kind.premiere -> R.drawable.widget_edge_premiere
        CalendarEntry.Kind.finale -> R.drawable.widget_edge_finale
        else -> null
    }
    Column((if (edge == null) cell else cell.background(ImageProvider(edge))).padding(start = 3.dp)) {
        Words(airing.title.title, Type.tiny, if (airing.watched) Tint.muted else Tint.accent, strong = true, lines = 2)
        val short = if (tight) context.getString(R.string.widget_week_episode, airing.number) else code
        Words(short, Type.tiny, if (airing.watched) Tint.muted else Tint.ink)
        if (detail != null) Words(detail, Type.tiny, Tint.muted)
    }
}
