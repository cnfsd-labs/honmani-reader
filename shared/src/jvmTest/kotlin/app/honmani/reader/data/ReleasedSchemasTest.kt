package app.honmani.reader.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The database versions people have (`app/schemas/released.txt`) stay as they are, and the desktop app
 * opens each of them with its data; `DatabaseMigrationTest` does the same for Android, whose SQLite is another one.
 */
class ReleasedSchemasTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val schemas = File("../app/schemas")
    private val exported = File(schemas, "app.honmani.reader.data.HonmaniDatabase").listFiles().orEmpty()
        .associate { it.nameWithoutExtension.toInt() to Json.parseToJsonElement(it.readText()).jsonObject.getValue("database").jsonObject }
    private val released = File(schemas, "released.txt").readLines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .associate { line -> line.split(' ').let { it[0].toInt() to it[1] } }

    @Test
    fun aReleasedVersionIsNeverEdited() {
        for ((version, hash) in released) {
            assertEquals(
                "Database version $version is on people's devices: undo the edit, raise the version and write a migration",
                hash, exported[version]?.text("identityHash"),
            )
        }
    }

    @Test
    fun everyReleasedVersionHasAWayToTheNewest() {
        val steps = HonmaniDatabase.MIGRATIONS.groupBy { it.startVersion }
        for (version in released.keys) {
            var at = version
            while (at < exported.keys.max()) {
                at = steps[at]?.maxOf { it.endVersion } ?: error("No migration from database version $at")
            }
        }
    }

    @Test
    fun theDesktopAppOpensEveryVersionWithItsWords() = runBlocking {
        assertTrue(exported.isNotEmpty())
        for ((version, schema) in exported) {
            val file = File(temp.root, "$version.db")
            create(file, version, schema)
            val database = HonmaniDatabase.createDesktop(file)
            try {
                val word = database.wordDao().find("猫", "ねこ")
                assertNotNull("version $version", word)
                assertEquals(3, word!!.lookupCount)
            } finally {
                database.close()
            }
        }
    }

    /** A database of [version] as Room makes it from the exported [schema], with one word. */
    private fun create(file: File, version: Int, schema: JsonObject) {
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.text("tableName")
                val statements = listOf(entity.text("createSql")) + entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject.text("createSql") }
                statements.forEach { connection.execSQL(it.replace("\${TABLE_NAME}", table)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
            connection.execSQL(
                "INSERT INTO word (expression, reading, gloss, status, starred, ignored, lookup_count, first_looked_up_at, " +
                    "last_looked_up_at, rank_key, last_sentence, last_surface_start, last_surface_end) " +
                    "VALUES ('猫', 'ねこ', 'cat', 'LEARNING', 1, 0, 3, 1000, 2000, 1.5, '猫がいる。', 0, 1)",
            )
        } finally {
            connection.close()
        }
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
}
