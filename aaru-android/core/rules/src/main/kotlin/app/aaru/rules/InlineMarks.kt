package app.aaru.rules

/** A stretch of a reply's words that looks the same throughout. */
public data class Marked(val text: String, val look: Look = Look.Plain) {
    public enum class Look { Plain, Bold, Italic, Code }
}

/**
 * The bold, italic and code of a reply's Markdown. Line breaks stay, and so does every mark that has no second
 * half, as the last one of a reply still being written. One mark inside another is left as it is.
 */
public object InlineMarks {
    // Spelled out, not `\\w`: that is ASCII only on the JVM and all of Unicode on Android.
    private const val WORD = "\\p{L}\\p{N}_*"
    private const val BOLD = """\*\*(?=\S)(.+?)(?<=\S)\*\*"""
    private const val ITALIC = """(?<![$WORD])\*(?=[^\s*])([^*\n]+?)(?<=\S)\*(?![$WORD])"""
    private const val CODE = "`([^`\\n]+)`"
    private val marks = Regex("$BOLD|$ITALIC|$CODE")

    public fun read(markdown: String): List<Marked> = buildList {
        var at = 0
        for (found in marks.findAll(markdown)) {
            if (found.range.first > at) add(Marked(markdown.substring(at, found.range.first)))
            val (bold, italic) = found.destructured
            add(
                when {
                    bold.isNotEmpty() -> Marked(bold, Marked.Look.Bold)
                    italic.isNotEmpty() -> Marked(italic, Marked.Look.Italic)
                    else -> Marked(found.groupValues.last(), Marked.Look.Code)
                }
            )
            at = found.range.last + 1
        }
        if (at < markdown.length) add(Marked(markdown.substring(at)))
    }
}
