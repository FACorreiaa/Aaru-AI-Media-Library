package app.aaru.rules

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListDetail
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.ListRoadmap
import app.aaru.api.generated.models.ListRoadmapItem
import app.aaru.api.generated.models.ListRoadmapStep
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListsTest {
    private fun id(name: String) = UUID.nameUUIDFromBytes(name.toByteArray())

    private fun item(name: String, ids: ExternalIds = ExternalIds()) =
        ListItem(TitleSummary(id(name), MediaType.book, name, isAnime = false, ids = ids))

    private fun step(
        heading: String,
        vararg items: ListRoadmapItem,
        note: String? = null,
        missing: List<String>? = null
    ) = ListRoadmapStep(heading, items.toList(), note, missing)

    private fun names(items: List<ListItem>) = items.joinToString("") { it.title.title }

    private val all = listOf("A", "B", "C", "D").map { item(it) }

    /** The case of the web's `roadmap.test.ts`, so the clients read a roadmap the same. */
    @Test
    fun `steps hold their titles in the list's order, keep what is missing, and put what was added by hand last`() {
        val roadmap = ListRoadmap(
            listOf(
                step(
                    "Hickman FF",
                    ListRoadmapItem(id("A"), note = "FF #570-588", pair = 1),
                    ListRoadmapItem(id("B"), pair = 1),
                    note = "Start here."
                ),
                step(
                    "Extras",
                    ListRoadmapItem(id("C"), optional = true),
                    ListRoadmapItem(id("GONE")),
                    missing = listOf("Ultimates (#1-12)")
                ),
                step("Empty")
            )
        )
        val sections = roadmap.sections(listOf("B", "A", "C", "HAND").map { item(it) })
        assertEquals(listOf("Hickman FF", "Extras", null), sections.map { it.heading })
        val (first, second, byHand) = sections
        assertEquals("Start here.", first.note)
        assertEquals("BA", names(first.entries.map { it.item }))
        assertEquals("FF #570-588", first.entries[1].note)
        assertEquals("said once, on the first", listOf(true, false), first.entries.map { it.startsPair })
        assertEquals(listOf(RoadmapEntry(item("C"), optional = true)), second.entries)
        assertEquals(listOf("Ultimates (#1-12)"), second.missing)
        assertEquals("HAND", names(byHand.entries.map { it.item }))
    }

    @Test
    fun `a title whose pair has left the list is read alone, and one in two steps is shown once`() {
        val twice = ListRoadmapItem(id("A"), pair = 1)
        val sections = ListRoadmap(listOf(step("One", twice), step("Two", twice))).sections(listOf(item("A")))
        assertEquals(listOf("One"), sections.map { it.heading })
        assertFalse(sections.single().entries.single().startsPair)
    }

    @Test
    fun `start here is the first title not finished or dropped, and never an optional one`() {
        val sections = ListRoadmap(
            listOf(
                step("One", ListRoadmapItem(id("A")), ListRoadmapItem(id("B"), optional = true)),
                step("Two", ListRoadmapItem(id("C")), ListRoadmapItem(id("D")))
            )
        ).sections(all)
        val status = mutableMapOf(id("A") to LibraryStatus.finished, id("C") to LibraryStatus.dropped)
        assertEquals(id("D"), sections.startHere { status[it.title.id] })
        status[id("C")] = LibraryStatus.onHold
        assertEquals(id("C"), sections.startHere { status[it.title.id] })
        assertNull(sections.startHere { LibraryStatus.finished })
    }

    @Test
    fun `a title moves to right before another, or to the end`() {
        assertEquals("CABD", names(all.moved(id("C"), before = id("A"))))
        assertEquals("BCAD", names(all.moved(id("A"), before = id("D"))))
        assertEquals("ACDB", names(all.moved(id("B"), before = null)))
        assertEquals("ABCD", names(all.moved(id("B"), before = id("B"))))
        assertEquals("ABCD", names(all.moved(id("GONE"), before = id("A"))))
    }

    @Test
    fun `a list holds a title by its own id, or by a provider's for the same type`() {
        val dune = item("Dune", ExternalIds(isbn = "9780441172719"))
        val list = ListDetail(id("list"), "Sand", emptyList(), listOf(dune), epoch, epoch)
        assertTrue(list.holds(MediaRef(MediaType.book, titleId = id("Dune"))))
        assertTrue(list.holds(MediaRef(MediaType.book, ids = ExternalIds(isbn = "9780441172719", tmdb = "1"))))
        assertFalse(list.holds(MediaRef(MediaType.movie, ids = ExternalIds(isbn = "9780441172719"))))
        assertFalse("never by name", list.holds(MediaRef(MediaType.book, title = "Dune")))
        assertEquals(dune.title.ids, dune.title.hit.ids)
        assertEquals("Dune", dune.title.hit.title)
    }
}
