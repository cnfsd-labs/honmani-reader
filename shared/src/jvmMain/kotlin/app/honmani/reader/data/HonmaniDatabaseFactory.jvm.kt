package app.honmani.reader.data

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlinx.coroutines.Dispatchers

/** Creates a file-backed desktop [HonmaniDatabase] using Room's bundled SQLite driver. */
fun HonmaniDatabase.Companion.createDesktop(dbFile: File): HonmaniDatabase =
    Room.databaseBuilder<HonmaniDatabase>(name = dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(*MIGRATIONS)
        .build()

/** Creates an in-memory [HonmaniDatabase] using Room's bundled SQLite driver (for JVM tests). */
fun HonmaniDatabase.Companion.createInMemory(): HonmaniDatabase =
    Room.inMemoryDatabaseBuilder<HonmaniDatabase>()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
