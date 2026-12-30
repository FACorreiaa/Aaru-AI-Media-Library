import org.gradle.api.Transformer
import java.io.Serializable

/**
 * Mends slips of the Kotlin OpenAPI generator, line by line and the same way on every run: an
 * import of a body type it never writes (the capture upload's multipart form is sent by hand),
 * HTML-escaped backticks around names made from keywords, and the reaction emoji, which it cannot
 * turn into names.
 *
 * It also gives each enum an `unknown` case, so a value the server adds later does not fail the
 * whole reply on an app already installed (the generator's own option does nothing for this
 * serializer). An enum in [fixed] stays closed. And it has a query's enum written as the server
 * names it: Retrofit sends `toString()`, which the generator gives only to a model's enums.
 */
class MendGeneratedApi : Transformer<String?, String>, Serializable {
    /** An annotation held back until the next line says whether it is an enum's. */
    private var annotation: String? = null
    private var openEnum: String? = null
    private var inQueryEnum = false

    override fun transform(line: String): String? {
        if (line.trim() == "@Serializable") {
            annotation = line
            return null
        }
        val held = annotation.also { annotation = null }
        if (held == null) {
            if (textEnum.containsMatchIn(line)) inQueryEnum = true
            return mend(line)
        }
        val name = textEnum.find(line)?.groupValues?.get(1)?.takeIf { it !in fixed }
        openEnum = name
        val shown = if (name == null) held else "$held(with = $name.Serializer::class)"
        return "$shown\n${mend(line)}"
    }

    private fun mend(line: String): String {
        if (line.endsWith(".CreateCaptureImportRequest1")) return ""
        val emoji = reactionNames.entries.firstOrNull { line.contains("@SerialName(value = \"${it.key}\")") }
        val mended = if (emoji != null) {
            val end = line.trimEnd().takeLast(1)
            "        @SerialName(value = \"${emoji.key}\") ${emoji.value}(\"${emoji.key}\")$end"
        } else {
            line.replace(escapedName, "$1").replace("&#x60;", "`")
        }
        if (inQueryEnum && mended.endsWith("\")")) {
            inQueryEnum = false
            val indent = mended.takeWhile { it == ' ' }
            return "$mended;\n\n${indent}override fun toString(): kotlin.String = value"
        }
        val name = openEnum
        if (name == null || !mended.endsWith("\");")) return mended
        openEnum = null
        val indent = mended.takeWhile { it == ' ' }
        return listOf(
            "${mended.dropLast(1)},",
            "",
            "$indent/** A value this version of the app does not know. Never sent. */",
            "${indent}unknown(\"unknown\");",
            "",
            "${indent}internal object Serializer :",
            "$indent    app.aaru.api.LenientEnumSerializer<$name>(\"$name\", entries, unknown, $name::value)"
        ).joinToString("\n")
    }

    private companion object {
        private const val serialVersionUID = 3L
        val textEnum = Regex("^\\s*public enum class (\\w+)\\(public val value: kotlin\\.String\\)")

        /** Its five values never change (CLAUDE.md, Domain language). */
        val fixed = setOf("LibraryStatus")
        val escapedName = Regex("&#x60;(\\w+)&#x60;(?=\\w)")
        val reactionNames = mapOf(
            "❤️" to "heart",
            "😂" to "laugh",
            "😮" to "wow",
            "😭" to "cry",
            "🔥" to "fire",
            "👏" to "clap",
        )
    }
}
