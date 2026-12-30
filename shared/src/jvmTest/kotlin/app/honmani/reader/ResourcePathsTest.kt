package app.honmani.reader

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A class's getResourceAsStream looks for a name without a leading slash beside the class, whose package the release
 * build renames: such a file is found in every test and in the debug build, and missing in the app people install.
 */
class ResourcePathsTest {
    private val relative = Regex("""::class\.java\.getResource(AsStream)?\("(?!/)""")

    @Test
    fun `resources are read by absolute path`() {
        val sources = listOf("src/commonMain", "src/androidMain", "../shared-ui/src/commonMain", "../shared-ui/src/androidMain", "../app/src/main")
            .flatMap { File(it).walk().filter { file -> file.extension == "kt" } }
        assertTrue("sources found", sources.size > 100)
        assertEquals(emptyList<String>(), sources.filter { relative.containsMatchIn(it.readText()) }.map { it.name })
    }
}
