package app.aaru.feature.firstrun

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Path
import app.aaru.rules.Onboarding.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class FirstRunScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(FirstRunState())
    private val did = mutableListOf<String>()

    private fun open(start: FirstRunState, found: Found = Found.Nothing) {
        state = start
        val on = FirstRunCallbacks(
            onChange = { state = it(state) },
            moves = Moves({ did += "next" }, { did += "back" }, { did += "skip" }),
            onRows = { did += "rows $it" },
            onAnswer = { did += "answer $it" },
            onBring = { did += "bring ${it?.stands}" }
        )
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                did += uri
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                AaruTheme {
                    FirstRunScreen(state, on, history = { place ->
                        Column {
                            Text("Sources")
                            place.skip()
                        }
                    }) { kind, wide ->
                        PickerScreen(kind, state, TextFieldState(), found, wide, on)
                    }
                }
            }
        }
    }

    private fun picking(vararg picks: Pick, rows: Rows = Rows.Loaded(listOf(row("Popular", dune, arrival)))) =
        FirstRunState(
            screen = Screen.Of(Step.Pick(Kind.Film)),
            kinds = setOf(Kind.Film),
            picks = picks.toList(),
            rows = mapOf(Kind.Film to rows)
        )

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun `without a kind there is no way on but Skip`() {
        open(FirstRunState())
        compose.onNodeWithText("Continue").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        tap("Films")
        compose.onNode(hasText("Films") and isToggleable()).assertIsOn()
        compose.onNodeWithText("Continue").assertIsEnabled()
        tap("Continue")
        tap("Skip")
        assertEquals(listOf("next", "skip"), did)
    }

    @Test
    fun `a tap marks a poster, and the button counts`() {
        open(picking())
        compose.onNodeWithText("Skip films").assertExists()
        compose.onNodeWithContentDescription("Dune, 2021").performClick()
        compose.onNode(hasStateDescription("Watched")).assertExists()
        compose.onNodeWithText("Continue (1)").assertExists()
    }

    @Test
    fun `holding a poster lists the statuses, and takes it off`() {
        open(picking())
        val poster = compose.onNodeWithContentDescription("Dune, 2021")
        poster.performTouchInput { longClick() }
        tap("On hold")
        assertEquals(LibraryStatus.onHold, state.pick(dune)?.status)
        poster.performTouchInput { longClick() }
        tap("Remove")
        assertNull(state.pick(dune))
    }

    @Test
    fun `a saved poster takes no tap`() {
        open(picking(Pick(dune, Kind.Film, LibraryStatus.finished, dune.serverId)))
        compose.onNodeWithContentDescription("Dune, 2021").assertIsNotEnabled()
        compose.onNode(hasStateDescription("Watched, saved")).assertExists()
    }

    @Test
    fun `picks that were not saved say why, and can be tried again`() {
        val pick = Pick(dune, Kind.Film, LibraryStatus.finished)
        open(picking(pick).copy(problem = Problem.PicksNotSaved(CallResult.Offline)))
        compose.onNodeWithText("Your picks weren't saved. Aaru could not reach the server.").assertExists()
        tap("Try again")
        assertEquals(listOf("next"), did)
    }

    @Test
    fun `rows that did not load are asked for again, and search is still there`() {
        open(picking(rows = Rows.Failed(CallResult.Refused("The catalog is resting."))))
        compose.onNodeWithText("The catalog is resting. Search still works.").assertExists()
        compose.onNodeWithText("Search for a title").assertExists()
        tap("Try again")
        assertEquals(listOf("rows Film"), did)
    }

    @Test
    fun `what is searched for takes the place of the rows`() {
        open(picking(), Found.Titles("dune", listOf(partTwo)))
        compose.onNodeWithText("Popular").assertDoesNotExist()
        compose.onNodeWithContentDescription("Dune: Part Two, 2024").performClick()
        assertEquals(LibraryStatus.finished, state.pick(partTwo)?.status)
    }

    @Test
    fun `while a screen saves, the ways off it wait`() {
        open(picking().copy(busy = true))
        compose.onNodeWithText("Skip").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Back").assertIsNotEnabled()
    }

    @Test
    fun `a favorite says its place`() {
        val saved = listOf(dune, arrival).map { Pick(it, Kind.Film, LibraryStatus.finished, it.serverId) }
        open(FirstRunState(Screen.Of(Step.Favorites), kinds = setOf(Kind.Film), picks = saved))
        compose.onNodeWithText("Skip favorites").assertExists()
        tap("Arrival")
        tap("Dune")
        compose.onNode(hasText("Arrival") and hasStateDescription("Favorite 1")).assertExists()
        compose.onNode(hasText("Dune") and hasStateDescription("Favorite 2")).assertExists()
        compose.onNodeWithText("2 of 10").assertExists()
        compose.onNodeWithText("Continue (2)").assertExists()
    }

    @Test
    fun `a related title is planned, and only that`() {
        open(
            FirstRunState(
                Screen.Of(Step.Related),
                kinds = setOf(Kind.Film),
                picks = listOf(Pick(dune, Kind.Film, LibraryStatus.finished, dune.serverId)),
                related = listOf(related(partTwo, dune))
            )
        )
        compose.onNodeWithText("More from Dune").assertExists()
        compose.onNodeWithText("Skip these").assertExists()
        compose.onNodeWithContentDescription("Dune: Part Two, 2024").performClick()
        compose.onNode(hasStateDescription("Plan to watch")).assertExists()
        compose.onNodeWithText("Continue (1)").assertExists()
    }

    @Test
    fun `both answers about AI sharing can be given, and the policy read`() {
        open(FirstRunState(Screen.AiSharing, asksSharing = true))
        compose.onNodeWithText("Let Aaru use AI with your data?").assertExists()
        tap("Don't allow")
        tap("Allow")
        compose.onNodeWithText("Privacy policy").performScrollTo().performClick()
        assertEquals(listOf("answer false", "answer true", "https://aaruapp.com/privacy"), did)
    }

    @Test
    fun `a history can be brought in place of picking`() {
        open(FirstRunState())
        tap("Bring your history instead")
        assertEquals(listOf("bring null"), did)
    }

    @Test
    fun `an import begun before is named, with the way back to it`() {
        open(FirstRunState(imports = listOf(job(State.planned))))
        compose.onNodeWithText("Your Trakt import is ready to review").assertExists()
        compose.onNodeWithText("Nothing is in your library until you approve it.").assertExists()
        tap("Review import")
        assertEquals(listOf("bring Waiting"), did)
    }

    @Test
    fun `the import's pages have the flow's own way on, and say what a plan waits for`() {
        val history = FirstRunState(screen = Screen.Of(Step.History), path = Path.History)
        open(history)
        compose.onNodeWithText("Sources").assertExists()
        tap("Skip import")
        tap("Skip")
        assertEquals(listOf("next", "skip"), did)
        state = history.copy(imports = listOf(job(State.planned)))
        compose.onNodeWithText("Your plan waits on Tonight. Nothing is added until you approve it.").assertExists()
        compose.onNodeWithText("Continue").assertIsEnabled()
    }
}
