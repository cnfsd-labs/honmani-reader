package app.honmani.reader.platform

import androidx.room.RoomDatabase
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection

/** Opens a standalone SQLite database file using the platform's SQLite driver. */
expect fun openSqliteConnection(path: String, readOnly: Boolean): SQLiteConnection

/** Runs [block] inside an immediate write transaction on this Room database. */
suspend fun <R> RoomDatabase.inWriteTransaction(block: suspend () -> R): R =
    useWriterConnection { transactor ->
        transactor.immediateTransaction { block() }
    }
