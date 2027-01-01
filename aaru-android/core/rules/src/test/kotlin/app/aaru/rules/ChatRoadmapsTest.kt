package app.aaru.rules

import app.aaru.api.generated.models.ChatRoadmap
import app.aaru.api.generated.models.ChatRoadmapItem
import app.aaru.api.generated.models.ChatRoadmapItem.Type
import app.aaru.api.generated.models.ChatRoadmapStep
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatRoadmapsTest {
    private fun item(pair: Int? = null, type: Type = Type.book) = ChatRoadmapItem("A title", type, pair = pair)

    @Test
    fun `titles are counted over the steps, and only a step with a name is one`() {
        val plain = ChatRoadmap(listOf(ChatRoadmapStep(listOf(item(), item()))))
        assertEquals(2 to 0, plain.titles to plain.stages)
        val staged = ChatRoadmap(plain.steps + ChatRoadmapStep(listOf(item()), "Incursions"))
        assertEquals(3 to 1, staged.titles to staged.stages)
    }

    @Test
    fun `a pair is said once, on the first of two that stand together`() {
        val items = listOf(item(1), item(1), item(), item(2), item(3), item(3))
        assertEquals(listOf(true, false, false, false, true, false), items.indices.map(items::startsPair))
        assertEquals(false, items.startsPair(items.size))
    }

    @Test
    fun `each type is a kind, but for one this app does not know`() {
        val kinds = listOf(MediaKind.Film, MediaKind.Show, MediaKind.Book, MediaKind.Manga)
        assertEquals(kinds, listOf(Type.movie, Type.show, Type.book, Type.manga).map { item(type = it).kind })
        Type.entries.find { it.name == "unknown" }?.let { assertEquals(null, item(type = it).kind) }
    }
}
