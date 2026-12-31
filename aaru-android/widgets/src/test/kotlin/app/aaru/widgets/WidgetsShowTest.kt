package app.aaru.widgets

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.assertHasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.data.widgets.WidgetSnapshot
import java.time.ZonedDateTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What each widget says, at the sizes a launcher gives it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp")
class WidgetsShowTest {
    private val context: Context = RuntimeEnvironment.getApplication().withLauncher()

    private val small = DpSize(150.dp, 150.dp)
    private val medium = DpSize(330.dp, 150.dp)
    private val large = DpSize(330.dp, 340.dp)

    private fun shows(
        widget: AaruWidget,
        size: DpSize,
        snapshot: WidgetSnapshot? = full,
        at: ZonedDateTime = now,
        check: GlanceAppWidgetUnitTest.() -> Unit
    ) = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(size)
        provideComposable { widget.Drawn(snapshot, at) }
        check()
    }

    private fun GlanceAppWidgetUnitTest.says(vararg words: String) =
        words.forEach { onNode(hasTextEqualTo(it)).assertExists() }

    private fun GlanceAppWidgetUnitTest.never(vararg words: String) =
        words.forEach { onNode(hasText(it)).assertDoesNotExist() }

    @Test
    fun `Up Next, small, is one show with its check`() = shows(UpNextWidget(), small) {
        says("Severance", "S2 · E8", "3 left")
        never("The Last of Us", "Up Next")
        onNode(hasContentDescription("Mark Severance S2 · E8 watched"))
            .assertHasRunCallbackClickAction<MarkWatched>(MarkWatched.of(severance))
    }

    @Test
    fun `Up Next, medium, is as many shows as fit`() = shows(UpNextWidget(), medium) {
        says("Up Next", "Severance", "S2 · E8 · 3 left", "The Last of Us", "S2 · E7 · Finale")
        never("Slow Horses")
    }

    @Test
    fun `Up Next, large, has five shows with the episode's name and the time left`() = shows(UpNextWidget(), large) {
        says("S2 · E8 · Sweet Vitriol", "3 left · 2h 20m", "S2 · E7 · Convergence", "Finale · 1 left · 50m")
        says("The Bear")
        never("Andor")
        onNode(hasContentDescription("Mark The Bear S3 · E2 watched")).assertExists()
    }

    @Test
    fun `nothing left to watch`() = shows(UpNextWidget(), medium, empty) { says("Up Next", "You are all caught up.") }

    @Test
    fun `nobody signed in is asked to open the app, by every widget`() =
        listOf(UpNextWidget(), CountdownWidget(), WeekWidget(), ListeningWidget(), StreakWidget()).forEach {
            shows(it, medium, null) { says("Open Aaru to set up", "Your shows appear here after you sign in.") }
            shows(it, small, null) {
                says("Open Aaru to set up")
                never("Your shows")
            }
        }

    @Test
    fun `the countdown says what is next, then that it is out, then nothing`() {
        fun at(time: String, check: GlanceAppWidgetUnitTest.() -> Unit) = shows(
            CountdownWidget(),
            small,
            full.copy(airings = listOf(tonight)),
            ZonedDateTime.parse("$time+01:00[Europe/Lisbon]"),
            check
        )
        at("2026-10-19T15:00:00") {
            says("Next episode", "Frieren: Beyond Journey’s End", "S2 · E8 · Sweet Vitriol", "HBO")
        }
        at("2026-10-21T15:00:00") { never("Out now") }
        at("2026-10-21T21:30:00") { says("Out now") }
        at("2026-10-21T22:00:00") { says("Nothing airing soon") }
    }

    @Test
    fun `the week has seven days, three episodes each at most, and how many more`() = shows(WeekWidget(), large) {
        says("This week", "19", "20", "21", "22", "23", "24", "25", "+1")
        onNode(hasContentDescription("Severance · S2E1, watched")).assertExists()
        onNode(hasContentDescription("The Last of Us · S2E2")).assertExists()
        never("S2E5", "HBO")
    }

    @Test
    fun `a wide week says where and when`() = shows(WeekWidget(), DpSize(800.dp, 400.dp)) {
        onNode(hasContentDescription("The Last of Us · S2E2 · HBO · 9:00")).assertExists()
    }

    @Test
    fun `Listening, small, is the last album touched`() = shows(ListeningWidget(), small) {
        says("Blue Rev", "Alvvays")
        never("In Rainbows")
    }

    @Test
    fun `Listening, medium, is four albums and how many there are`() = shows(ListeningWidget(), medium) {
        says("Listening", "5 albums", "Blue Rev", "Promises", "In Rainbows", "Vespertine")
        never("Blackstar")
    }

    @Test
    fun `no album in progress`() =
        shows(ListeningWidget(), medium, empty) { says("Listening", "Albums you mark Listening show here.") }

    @Test
    fun `the streak asks for today, until it is in, and ends when a day was missed`() {
        shows(StreakWidget(), small) {
            says("5", "day streak", "Tick something today")
            onNode(
                hasContentDescription("Streak, 5 days. Active on 5 of the last 7 days. · Tick something today")
            ).assertExists()
        }
        val kept = streak.copy(
            current = 6,
            today = true,
            days = streak.days.map {
                it.copy(
                    active =
                        it.date.dayOfMonth > 15
                )
            }
        )
        shows(StreakWidget(), small, full.copy(streak = kept)) {
            says("6")
            never("Tick something")
        }
        shows(StreakWidget(), small, at = now.plusDays(1)) {
            says("0")
            never("Tick something")
        }
    }

    @Test
    fun `a check names its episode, whatever is shown by the time it is tapped`() =
        shows(UpNextWidget(), small, full.copy(upNext = listOf(severance.copy(next = EpisodeRef(3, 1))))) {
            onNode(
                hasContentDescription("Mark Severance S3 · E1 watched")
            ).assertHasRunCallbackClickAction<MarkWatched>(
                MarkWatched.of(severance.copy(next = EpisodeRef(3, 1)))
            )
        }
}
