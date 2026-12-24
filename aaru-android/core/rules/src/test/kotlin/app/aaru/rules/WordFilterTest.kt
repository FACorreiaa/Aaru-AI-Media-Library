package app.aaru.rules

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cases of `paging.test.ts` on the web. */
class WordFilterTest {
    private fun matches(query: String, vararg fields: String?) = WordFilter(query).matches(*fields)

    @Test
    fun `every word typed starts a word of a field`() {
        assertTrue(matches("fri", "Frieren: Beyond Journey's End"))
        assertTrue(matches("journey fri", "Frieren: Beyond Journey's End"))
        assertTrue(matches("ok radio", "OK Computer", null, "Radiohead"))
        assertFalse(matches("ieren", "Frieren"))
        assertFalse(matches("frieren season", "Frieren"))
    }

    @Test
    fun `accents, case, width and punctuation do not matter`() {
        assertTrue(matches("pokemon", "Pokémon"))
        assertTrue(matches("POKÉMON", "pokemon"))
        assertTrue(matches("ＤＵＮＥ", "Dune"))
        assertTrue(matches("spider man", "Spider-Man"))
        assertTrue(matches("進撃", null, "進撃の巨人"))
    }

    @Test
    fun `nothing typed matches everything`() {
        assertTrue(matches("", "Dune"))
        assertTrue(matches("  - ", null))
    }
}
