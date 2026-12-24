package app.aaru

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app merges every module's resources by name, so of two with one name only one is left, without a word:
 * each module's own tests still see theirs. Read from the source itself.
 */
class ResourceNamesTest {
    private val project = File("..").canonicalFile
    private val value = Regex("""<(string|plurals|color|dimen|style)\s+name="([^"]+)"""")

    /** What the file defines: its values, or itself. */
    private fun names(file: File): List<String> {
        val folder = file.toPath().parent.fileName.toString()
        if (!folder.startsWith("values")) return listOf("$folder/${file.nameWithoutExtension}")
        return value.findAll(file.readText()).map { "$folder/${it.groupValues[1]}/${it.groupValues[2]}" }.toList()
    }

    @Test
    fun `no two modules name a resource the same`() {
        val modules = project
            .walkTopDown()
            .onEnter { it.name != "build" }
            .filter { it.isFile && "/src/main/res/" in it.path }
            .flatMap { file -> names(file).map { it to file.relativeTo(project).path.substringBefore("/src/") } }
            .groupBy({ it.first }, { it.second })
        assertTrue("found no resources under $project", modules.size > 1)
        assertEquals(emptyMap<String, List<String>>(), modules.filterValues { it.distinct().size > 1 })
    }
}
