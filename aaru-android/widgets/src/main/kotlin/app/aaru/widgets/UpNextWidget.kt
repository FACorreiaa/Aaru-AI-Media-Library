package app.aaru.widgets

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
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
import app.aaru.api.generated.models.ContinueEntry
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.design.AaruRadius
import app.aaru.design.AaruSpace
import app.aaru.design.R as DesignR
import app.aaru.rules.AppLink
import java.time.ZonedDateTime

/** The next episode of each show being watched, with a check that marks it in place (WID-002). */
internal class UpNextWidget : AaruWidget() {
    override fun pictures(snapshot: WidgetSnapshot): List<Picture> =
        snapshot.upNext.take(MOST).mapNotNull { it.picture(thumb) } +
            listOfNotNull(snapshot.upNext.firstOrNull()?.picture(strip))

    @Composable
    override fun Content(snapshot: WidgetSnapshot, now: ZonedDateTime, art: Artwork) {
        val context = LocalContext.current
        val size = LocalSize.current
        val first = snapshot.upNext.firstOrNull()
        when {
            first == null -> Column(GlanceModifier.fillMaxSize()) {
                Words(context.getString(R.string.widget_up_next), Type.title, strong = true)
                Words(context.getString(R.string.widget_caught_up), color = Tint.muted, lines = 2)
            }

            size.width < WIDE -> OneShow(first, art[first.picture(strip)])

            else -> {
                val fit = UpNextFit.of(size.height, context.textScale)
                Column(GlanceModifier.fillMaxSize()) {
                    Words(context.getString(R.string.widget_up_next), color = Tint.accent, strong = true)
                    snapshot.upNext.take(fit.rows).forEach { card ->
                        ShowRow(card, art[card.picture(thumb)], fit)
                    }
                }
            }
        }
    }

    private companion object {
        const val MOST = 5
    }
}

/** How many shows a height has room for, never fewer than one, how high each is, and whether it has a third line. */
internal data class UpNextFit(val rows: Int, val detailed: Boolean, val row: Dp) {
    companion object {
        private const val FEW = 3
        private const val MANY = 5
        private val around = 2 * AaruSpace.medium

        /** Of the heading, and of a row's two or three lines, at the usual text size. */
        private val heading = 18.dp
        private val two = 38.dp
        private val three = 52.dp

        /** A smaller one is hard to hit, and a taller one falls apart. */
        private val target = 48.dp
        private val tallest = 64.dp

        fun of(height: Dp, textScale: Float): UpNextFit {
            val room = height - around - textScale * heading
            fun rows(lines: Dp) = (room / maxOf(textScale * lines, target)).toInt()
            val detailed = rows(three) > FEW
            val rows = if (detailed) rows(three).coerceAtMost(MANY) else rows(two).coerceIn(1, FEW)
            return UpNextFit(rows, detailed, minOf(room / rows, textScale * tallest))
        }
    }
}

private val thumb = DpSize(64.dp, 36.dp)

/** Across the small widget, which is at most this wide. */
private val strip = DpSize(WIDE, 72.dp)

private fun ContinueEntry.picture(size: DpSize): Picture? =
    (title.backdropUrl ?: title.posterUrl)?.let { Picture(it, size) }

@Composable
private fun OneShow(card: ContinueEntry, art: Bitmap?) {
    val context = LocalContext.current
    val size = LocalSize.current
    Column(GlanceModifier.fillMaxSize().clickable(open(context, AppLink.Title(card.libraryItemId)))) {
        // The words and the check come first: with large text there is no room for a picture.
        val room = size.height - 2 * AaruSpace.medium - context.textScale * 38.dp - 48.dp
        if (room >= 24.dp) {
            Art(art, DpSize(size.width - 2 * AaruSpace.medium, minOf(room, strip.height)), AaruRadius.field)
        }
        Words(card.title.title, Type.title, Tint.accent, strong = true, modifier = GlanceModifier.padding(top = 4.dp))
        Words(context.code(card.next))
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Words(
                if (card.isFinale) context.getString(R.string.widget_finale) else context.left(card.remainingCount),
                Type.small,
                if (card.isFinale) Tint.gold else Tint.muted,
                strong = true,
                modifier = GlanceModifier.defaultWeight()
            )
            Check(card)
        }
    }
}

@Composable
private fun ShowRow(card: ContinueEntry, art: Bitmap?, fit: UpNextFit) {
    val context = LocalContext.current
    Row(GlanceModifier.fillMaxWidth().height(fit.row), verticalAlignment = Alignment.CenterVertically) {
        Row(
            GlanceModifier.defaultWeight().clickable(open(context, AppLink.Title(card.libraryItemId))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Art(art, thumb, AaruRadius.thumb)
            Spacer(GlanceModifier.size(10.dp))
            Column {
                Words(card.title.title, Type.title, strong = true)
                val code = context.code(card.next)
                val left = context.left(card.remainingCount)
                val finale = context.getString(R.string.widget_finale)
                if (fit.detailed) {
                    Words(context.parts(code, card.nextName), color = Tint.muted)
                    val time = context.parts(left, context.duration(card.remainingMinutes))
                    Words(
                        if (card.isFinale) context.parts(finale, time) else time,
                        Type.small,
                        if (card.isFinale) Tint.gold else Tint.accent,
                        strong = true
                    )
                } else {
                    Words(context.parts(code, if (card.isFinale) finale else left), color = Tint.muted)
                }
            }
        }
        Check(card)
    }
}

@Composable
private fun Check(card: ContinueEntry) {
    val context = LocalContext.current
    val says = context.getString(R.string.widget_mark_watched, card.title.title, context.code(card.next))
    Box(
        GlanceModifier
            .size(48.dp)
            .clickable(actionRunCallback<MarkWatched>(MarkWatched.of(card)))
            .semantics { contentDescription = says },
        contentAlignment = Alignment.CenterEnd
    ) {
        Image(
            ImageProvider(DesignR.drawable.ic_check_circle),
            contentDescription = null,
            modifier = GlanceModifier.size(24.dp),
            colorFilter = ColorFilter.tint(Tint.accent)
        )
    }
}
