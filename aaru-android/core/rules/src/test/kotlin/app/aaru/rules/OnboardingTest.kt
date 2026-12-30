package app.aaru.rules

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Path
import app.aaru.rules.Onboarding.Pick
import app.aaru.rules.Onboarding.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/** The cases of `OnboardingTests` in aaru-core, with the same inputs. */
class OnboardingTest {
    /** Taps from off until the cycle comes back to off. */
    private fun cycle(kind: Kind) =
        generateSequence(Onboarding.nextStatus(null, kind)) { Onboarding.nextStatus(it, kind) }.take(10).toList()

    private fun steps(
        kinds: List<Kind> = emptyList(),
        picks: List<Pick> = emptyList(),
        hasRelated: Boolean = false,
        pushSupported: Boolean = true,
        path: Path = Path.Picks
    ) = Onboarding.steps(kinds, picks, hasRelated, pushSupported, path)

    @Test
    fun `its kinds are the library's, in the library's order`() {
        assertEquals(MediaKind.entries, Kind.entries.map { it.media })
        assertEquals(Kind.entries, MediaKind.entries.map(Kind::of))
    }

    @Test
    fun `kinds you can be in the middle of cycle through in progress`() {
        for (kind in listOf(Kind.Show, Kind.Anime, Kind.Book, Kind.Manga)) {
            assertEquals(
                listOf(LibraryStatus.finished, LibraryStatus.inProgress, LibraryStatus.wishlist),
                cycle(kind)
            )
        }
    }

    @Test
    fun `films and albums skip in progress`() {
        for (kind in listOf(Kind.Film, Kind.Album)) {
            assertEquals(listOf(LibraryStatus.finished, LibraryStatus.wishlist), cycle(kind))
        }
    }

    @Test
    fun `a status from the menu starts the cycle over`() {
        assertEquals(LibraryStatus.finished, Onboarding.nextStatus(LibraryStatus.onHold, Kind.Show))
        assertEquals(LibraryStatus.finished, Onboarding.nextStatus(LibraryStatus.dropped, Kind.Film))
        assertEquals(LibraryStatus.finished, Onboarding.nextStatus(LibraryStatus.inProgress, Kind.Film))
    }

    @Test
    fun `no kinds is just the first screen`() = assertEquals(listOf(Step.Kinds), steps())

    @Test
    fun `pickers follow Library's order, not the order of taps`() = assertEquals(
        listOf(Step.Kinds, Step.Pick(Kind.Film), Step.Pick(Kind.Anime), Step.Pick(Kind.Book), Step.Pick(Kind.Album)),
        steps(kinds = listOf(Kind.Album, Kind.Book, Kind.Film, Kind.Anime))
    )

    @Test
    fun `favorites need a finished pick`() {
        val planned = listOf(Pick(Kind.Film, LibraryStatus.wishlist))
        val film = listOf(Kind.Film)
        assertEquals(listOf(Step.Kinds, Step.Pick(Kind.Film)), steps(film, planned))
        assertEquals(
            listOf(Step.Kinds, Step.Pick(Kind.Film), Step.Favorites),
            steps(film, planned + Pick(Kind.Film, LibraryStatus.finished))
        )
    }

    @Test
    fun `alerts need a show or anime in progress, and push`() {
        val watching = listOf(Pick(Kind.Anime, LibraryStatus.inProgress))
        val anime = listOf(Kind.Anime)
        assertEquals(listOf(Step.Kinds, Step.Pick(Kind.Anime), Step.Notifications), steps(anime, watching))
        assertEquals(listOf(Step.Kinds, Step.Pick(Kind.Anime)), steps(anime, watching, pushSupported = false))
        // A book in progress airs nothing; a show only planned neither.
        val other = listOf(Pick(Kind.Book, LibraryStatus.inProgress), Pick(Kind.Show, LibraryStatus.wishlist))
        assertEquals(listOf(Step.Kinds, Step.Pick(Kind.Show)), steps(listOf(Kind.Show), other))
    }

    @Test
    fun `every step in its place`() = assertEquals(
        listOf(
            Step.Kinds,
            Step.Pick(Kind.Film),
            Step.Pick(Kind.Show),
            Step.Favorites,
            Step.Related,
            Step.Notifications
        ),
        steps(
            kinds = listOf(Kind.Show, Kind.Film),
            picks = listOf(Pick(Kind.Show, LibraryStatus.inProgress), Pick(Kind.Film, LibraryStatus.finished)),
            hasRelated = true
        )
    )

    @Test
    fun `history takes the pickers' place and has no related titles`() {
        // Nothing is written before the plan is approved: no finished title, no favorites.
        assertEquals(
            listOf(Step.Kinds, Step.History),
            steps(kinds = listOf(Kind.Film, Kind.Book), path = Path.History)
        )
        val library = listOf(Pick(Kind.Film, LibraryStatus.finished), Pick(Kind.Show, LibraryStatus.inProgress))
        assertEquals(
            listOf(Step.Kinds, Step.History, Step.Favorites, Step.Notifications),
            steps(picks = library, hasRelated = true, path = Path.History)
        )
    }
}
