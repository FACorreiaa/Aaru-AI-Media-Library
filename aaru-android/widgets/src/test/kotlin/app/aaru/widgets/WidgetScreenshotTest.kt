package app.aaru.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.aaru.data.widgets.WidgetSnapshot
import app.aaru.design.AaruLightColors
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ErrorCollector
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The widgets as a launcher draws them, from the same RemoteViews: `src/test/screenshots`. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetScreenshotTest {
    /** One that changed does not hide the next. */
    @get:Rule
    val every = ErrorCollector()

    private val context: Context = RuntimeEnvironment.getApplication().withLauncher()

    private val small = DpSize(150.dp, 150.dp)
    private val medium = DpSize(330.dp, 150.dp)
    private val large = DpSize(330.dp, 340.dp)

    /** Laid out as a launcher does. */
    private fun place(
        widget: AaruWidget,
        size: DpSize,
        snapshot: WidgetSnapshot?,
        at: ZonedDateTime = now,
        art: Artwork = some
    ): View {
        val views = runBlocking {
            GlanceRemoteViews().compose(context, size) { widget.Drawn(snapshot, at, art) }.remoteViews
        }
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), size.width.pixels(density), size.height.pixels(density))
        parent.measure(exactly(size.width.pixels(density)), exactly(size.height.pixels(density)))
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        return parent
    }

    private fun draw(widget: AaruWidget, size: DpSize, snapshot: WidgetSnapshot?, art: Artwork = some): Bitmap =
        place(widget, size, snapshot, art = art).let { view ->
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }

    /** A picture for the first show and the first album; the rest have none. */
    private val some = Artwork(
        (UpNextWidget().pictures(full) + ListeningWidget().pictures(full))
            .filter { it.url.endsWith("/1.jpg") || it.url.endsWith("/20.jpg") }
            .associateWith { sky(it.largest, Color.BLUE, Color.RED) }
    )

    /** For the launcher's picker, where people see it: a picture for each, in Aaru's own colours. */
    private val brand = with(AaruLightColors) {
        val skies = listOf(night to accent, accent to medallion, night to gold, muted to medallion)
        Artwork(
            (UpNextWidget().pictures(full) + ListeningWidget().pictures(full))
                .distinct()
                .withIndex()
                .associate { (at, picture) ->
                    val (from, to) = skies[at % skies.size]
                    picture to sky(picture.largest, from.toArgb(), to.toArgb())
                }
        )
    }

    /** The show, the episode and the service that belong together. */
    private val soon = tonight.copy(title = severance.title.copy(network = "Apple TV"))

    /** An episode on Saturday, days away. */
    private val later = full.copy(airings = listOf(airing(6, "2026-10-24T19:00:00Z")))

    private fun sky(size: DpSize, from: Int, to: Int): Bitmap {
        val (width, height) = size.width.pixels(2f) to size.height.pixels(2f)
        val paint = Paint().apply {
            shader =
                LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), from, to, Shader.TileMode.CLAMP)
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawPaint(paint) }
    }

    private fun View.words(): List<String> = when (this) {
        is TextView -> listOf(text.toString())
        is ViewGroup -> children.flatMap { it.words() }.toList()
        else -> emptyList()
    }

    /** What the launcher's picker shows: the same widgets, so that they cannot grow old there. */
    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
    fun previews() = listOf(
        "up_next" to draw(UpNextWidget(), medium, full, brand),
        "countdown" to draw(CountdownWidget(), small, full.copy(airings = listOf(soon))),
        "week" to draw(WeekWidget(), large, full),
        "listening" to draw(ListeningWidget(), medium, full, brand),
        "streak" to draw(StreakWidget(), small, full)
    ).forEach { (name, bitmap) ->
        every.checkSucceeds { bitmap.captureRoboImage("src/main/res/drawable-nodpi/widget_preview_$name.png") }
    }

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
    fun `nothing is dropped on the way to the launcher`() {
        val week = place(WeekWidget(), large, full).words()
        assertEquals((19..25).map { "$it" }, week.filter { it.all(Char::isDigit) })
        assertEquals("+1", week.single { it.startsWith("+") })
        val next = place(CountdownWidget(), small, full).words()
        assertEquals("In 6:00:00", next.single { "6:00" in it })
        assertEquals("HBO", next.last())
        val monday = place(CountdownWidget(), small, full.copy(airings = listOf(tonight)), now.minusDays(2)).words()
        assertTrue("$monday", monday.any { it.startsWith("Wednesday 9:00") })
        val tomorrow = listOf(airing(1, "2026-10-22T00:00:00Z", known = false))
        assertTrue("Tomorrow" in place(CountdownWidget(), small, full.copy(airings = tomorrow)).words())
        assertEquals(5, place(UpNextWidget(), large, full).words().count { "left" in it })
    }

    /** Before Android 12 the launcher would change it with the theme, and leave the words as they were drawn. */
    @Test
    fun `nothing on a widget takes its colour from a resource`() {
        val files = listOf("drawable", "layout").flatMap { File("src/main/res/$it").listFiles().orEmpty().toList() }
        assertTrue(files.size > 5)
        assertEquals(emptyList<String>(), files.filter { "@color/" in it.readText() }.map { it.name })
    }

    private fun exactly(pixels: Int) = View.MeasureSpec.makeMeasureSpec(pixels, View.MeasureSpec.EXACTLY)

    /** One sheet a look: every widget at its sizes, with something to show and with nothing. */
    private fun sheet(name: String) {
        val drawn = listOf(
            listOf(
                draw(UpNextWidget(), small, full),
                draw(CountdownWidget(), small, full),
                draw(ListeningWidget(), small, full),
                draw(StreakWidget(), small, full)
            ),
            listOf(draw(UpNextWidget(), medium, full), draw(ListeningWidget(), medium, full)),
            listOf(draw(UpNextWidget(), large, full), draw(WeekWidget(), large, full)),
            listOf(
                draw(UpNextWidget(), small, empty),
                draw(CountdownWidget(), small, later),
                draw(StreakWidget(), small, empty),
                draw(UpNextWidget(), small, null)
            ),
            listOf(draw(ListeningWidget(), medium, empty), draw(StreakWidget(), medium, null))
        )
        val gap = (12 * context.resources.displayMetrics.density).roundToInt()
        val width = drawn.maxOf { row -> row.sumOf { it.width + gap } } + gap
        val sheet = Bitmap.createBitmap(width, drawn.sumOf { it.first().height + gap } + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(context.getColor(android.R.color.darker_gray))
        var top = gap
        drawn.forEach { row ->
            row.fold(gap) { left, bitmap ->
                canvas.drawBitmap(bitmap, left.toFloat(), top.toFloat(), null)
                left + bitmap.width + gap
            }
            top += row.first().height + gap
        }
        sheet.captureRoboImage("src/test/screenshots/widgets-$name.png")
    }

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi")
    fun light() = sheet("light")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-night-xhdpi")
    fun dark() = sheet("dark")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-notnight-xhdpi", fontScale = 2f)
    fun `text at 200 percent`() = sheet("large-text")

    @Test
    @Config(qualifiers = "en-rUS-w1280dp-h800dp-notnight-xhdpi")
    fun `a wide week`() = draw(WeekWidget(), DpSize(800.dp, 400.dp), full)
        .captureRoboImage("src/test/screenshots/widgets-week-wide.png")
}
