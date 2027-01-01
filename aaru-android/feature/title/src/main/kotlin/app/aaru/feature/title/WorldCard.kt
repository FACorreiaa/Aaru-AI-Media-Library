package app.aaru.feature.title

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.aaru.api.generated.models.World
import app.aaru.design.AaruColors
import app.aaru.design.AaruTheme
import app.aaru.design.label
import app.aaru.rules.isFinished
import app.aaru.rules.kind

/** What the picture of a World says: a row of [CardLane]s under its name and the user's own count. */
internal data class WorldCard(val name: String, val count: String, val lanes: List<CardLane>)

/** A kind, and for each of its titles whether the user finished it. */
internal data class CardLane(val name: String, val done: List<Boolean>)

internal fun World.card(words: Resources) = WorldCard(
    name = name.orEmpty(),
    count = words.getString(R.string.world_count, finished, total),
    lanes = lanes.mapNotNull { lane ->
        lane.kind.kind?.let { kind -> CardLane(words.getString(kind.label), lane.titles.map { it.isFinished }) }
    }
)

/**
 * The user's path through a World as a picture, the same size on every phone: their count and a dot for each title,
 * filled where they finished it. It has no posters, which are not the user's to post.
 */
@Composable
internal fun rememberWorldCard(): (World) -> ImageBitmap {
    val fonts = LocalFontFamilyResolver.current
    val languages = LocalLocaleList.current
    val words = LocalResources.current
    val colors = AaruTheme.colors
    return remember(fonts, languages, words, colors) {
        val painter = CardPainter(
            TextMeasurer(fonts, languages, PIXELS, LayoutDirection.Ltr),
            colors,
            words.getString(R.string.world_card_over)
        )
        val paint = { world: World -> painter.paint(world.card(words)) }
        paint
    }
}

private class CardPainter(private val text: TextMeasurer, private val colors: AaruColors, private val over: String) {
    fun paint(card: WorldCard): ImageBitmap {
        val picture = ImageBitmap(WIDTH, HEIGHT)
        val size = Size(WIDTH.toFloat(), HEIGHT.toFloat())
        CanvasDrawScope().draw(PIXELS, LayoutDirection.Ltr, Canvas(picture), size) {
            drawRect(Brush.linearGradient(listOf(colors.accent, colors.ink)))
            val top = heading(card)
            val foot = foot()
            lanes(card.lanes, top + SPACE, foot - SPACE)
        }
        return picture
    }

    /** Where it ends. */
    private fun DrawScope.heading(card: WorldCard): Float {
        var y = EDGE
        val parts = listOf(
            written(over, OVER) to 0f,
            name(card.name) to OVER / 2,
            written(card.count, COUNT, FontWeight.SemiBold) to OVER / 2
        )
        for ((words, gap) in parts) {
            y += gap
            drawText(words, topLeft = Offset(EDGE, y))
            y += words.size.height
        }
        return y
    }

    /** As large as two lines hold it. */
    private fun name(name: String): TextLayoutResult = NAME_SIZES.firstNotNullOfOrNull { size ->
        written(name, size, FontWeight.Bold, lines = 2).takeIf { !it.hasVisualOverflow }
    } ?: written(name, NAME_SIZES.last(), FontWeight.Bold, lines = 2)

    /** Where it begins. */
    private fun DrawScope.foot(): Float {
        val brand = written(BRAND, FOOT, FontWeight.SemiBold)
        val site = written(SITE, SITE_SIZE)
        val y = HEIGHT - EDGE - brand.size.height
        drawText(brand, topLeft = Offset(EDGE, y))
        drawText(site, topLeft = Offset(WIDTH - EDGE - site.size.width, y + brand.firstBaseline - site.firstBaseline))
        return y
    }

    /** Each lane's name over its dots, all smaller when there are too many for the room between [top] and [bottom]. */
    private fun DrawScope.lanes(lanes: List<CardLane>, top: Float, bottom: Float) {
        val height = ((bottom - top) / lanes.size.coerceAtLeast(1)).coerceAtMost(LANE)
        val scale = height / LANE
        lanes.forEachIndexed { at, lane ->
            val y = top + at * height
            val name = written(lane.name, LANE_NAME * scale)
            drawText(name, topLeft = Offset(EDGE, y), alpha = QUIET)
            dots(lane.done, y + name.size.height + LANE_GAP * scale, DOT * scale)
        }
    }

    private fun DrawScope.dots(done: List<Boolean>, top: Float, size: Float) {
        val step = size * DOT_STEP
        val radius = (size - DOT_LINE) / 2
        done.take(MOST_DOTS).forEachIndexed { at, finished ->
            val centre = Offset(EDGE + at * step + size / 2, top + size / 2)
            drawCircle(colors.paper, radius, centre, style = Stroke(DOT_LINE))
            if (finished) drawCircle(colors.paper, radius, centre, style = Fill)
        }
        if (done.size > MOST_DOTS) {
            val more = written("+${done.size - MOST_DOTS}", size * MORE)
            drawText(more, topLeft = Offset(EDGE + MOST_DOTS * step, top + (size - more.size.height) / 2))
        }
    }

    private fun written(words: String, size: Float, weight: FontWeight = FontWeight.Medium, lines: Int = 1) =
        text.measure(
            words,
            TextStyle(color = colors.paper, fontSize = size.sp, fontWeight = weight),
            overflow = TextOverflow.Ellipsis,
            maxLines = lines,
            constraints = Constraints(maxWidth = WIDTH - 2 * EDGE.toInt())
        )

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1350
        const val EDGE = 96f
        const val SPACE = 64f
        const val OVER = 40f
        const val COUNT = 72f
        const val FOOT = 44f
        const val SITE_SIZE = 32f
        const val BRAND = "Aaru"
        const val SITE = "aaruapp.com"
        const val QUIET = 0.8f
        const val LANE = 166f
        const val LANE_NAME = 40f
        const val LANE_GAP = 16f
        const val DOT = 48f
        const val DOT_LINE = 4f
        const val DOT_STEP = 1.4f
        const val MOST_DOTS = 12
        const val MORE = 0.8f
        val NAME_SIZES = listOf(120f, 96f, 80f, 64f, 52f)
    }
}

/** One of the picture's own units is one of its pixels, whatever the phone's screen or text size. */
private val PIXELS = Density(1f)
