package app.aaru

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a module may reach (PLAN.md §6): a feature knows `core` only, and `core` knows neither a
 * feature nor the app. Threads are injected, so a test controls time. Read from the source itself.
 */
class ModuleBoundaryTest {
    private data class Source(val path: String, val lines: List<String>) {
        val imports get() = lines.filter { it.startsWith("import ") }.map { it.removePrefix("import ") }
    }

    private val project = File("..").canonicalFile
    private val sources =
        project
            .walkTopDown()
            .onEnter { it.name != "build" && it.name != "build-logic" && it.name != "generated" }
            .filter { it.extension == "kt" && "/src/main/kotlin/" in it.path }
            .map { Source(it.relativeTo(project).path, it.readLines()) }
            .toList()

    private fun problems(source: Source): List<String> {
        val area = Regex("^feature/([^/]+)/").find(source.path)?.groupValues?.get(1)
        val outside = source.imports.filter { import ->
            when {
                source.path.startsWith("app/") -> false

                import.startsWith("app.aaru.feature.") ->
                    area == null || !import.startsWith("app.aaru.feature.$area.")

                // `app.aaru.Something` and `app.aaru.navigation` are the app module's own.
                else -> Regex("""^app\.aaru\.([A-Z]|navigation\.)""").containsMatchIn(import)
            }
        }
        val threads = source.lines.filter { "Dispatchers.IO" in it || "Dispatchers.Default" in it }
        val provides = source.path.endsWith("/di/DispatcherModule.kt")
        return (outside + if (provides) emptyList() else threads).map { "${source.path}: ${it.trim()}" }
    }

    @Test
    fun `every module stays inside its boundary`() {
        assertTrue("found no sources under $project", sources.any { it.path.startsWith("core/api/") })
        assertEquals(emptyList<String>(), sources.flatMap(::problems))
    }

    @Test
    fun `the check catches what it is for`() {
        fun found(path: String, line: String) = problems(Source(path, listOf(line))).size
        assertEquals(1, found("feature/books/src/main/kotlin/A.kt", "import app.aaru.feature.music.Player"))
        assertEquals(0, found("feature/books/src/main/kotlin/A.kt", "import app.aaru.feature.books.Shelf"))
        assertEquals(1, found("core/data/src/main/kotlin/A.kt", "import app.aaru.feature.books.Shelf"))
        assertEquals(1, found("feature/books/src/main/kotlin/A.kt", "import app.aaru.navigation.AppTab"))
        assertEquals(1, found("feature/books/src/main/kotlin/A.kt", "    withContext(Dispatchers.IO) {"))
        assertEquals(0, found("app/src/main/kotlin/A.kt", "import app.aaru.feature.books.Shelf"))
    }
}
