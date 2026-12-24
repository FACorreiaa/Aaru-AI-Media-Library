package app.aaru.rules

import java.text.Normalizer

/**
 * The filter over a long screen (LIB-005), by the web's rule (`aaru-client/src/lib/paging.ts`):
 * every word typed starts a word of one of the fields. "fri" finds "Frieren", "pokemon" finds
 * "Pokémon", and nothing typed matches everything.
 */
public class WordFilter(query: String) {
    private val wanted = words(query)

    public fun matches(vararg fields: String?): Boolean {
        if (wanted.isEmpty()) return true
        val found = fields.filterNotNull().flatMap(::words)
        return wanted.all { word -> found.any { it.startsWith(word) } }
    }

    private companion object {
        val accents = Regex("\\p{Mn}+")
        val between = Regex("[^\\p{L}\\p{N}]+")

        /** Lowercased, with accents and full-width forms folded away. */
        fun words(text: String): List<String> = Normalizer
            .normalize(text, Normalizer.Form.NFKD)
            .replace(accents, "")
            .lowercase()
            .split(between)
            .filter { it.isNotEmpty() }
    }
}
