package app.honmani.reader.data

import androidx.sqlite.SQLiteException

/**
 * Whether [this] or one of its causes is a SQLite constraint violation (UNIQUE, PRIMARY KEY,
 * FOREIGN KEY, CHECK, NOT NULL), across Android's framework SQLite driver
 * (`android.database.sqlite.SQLiteConstraintException`) and Room KMP's bundled driver
 * (`androidx.sqlite.SQLiteException` with SQLite constraint codes 19, 1555, or 2067).
 */
fun Throwable.isConstraintViolation(): Boolean {
    var current: Throwable? = this
    var depth = 0
    while (current != null && depth++ < 5) {
        if (current.javaClass.name.contains("SQLiteConstraintException")) return true
        val message = current.message.orEmpty()
        if (current is SQLiteException || current.javaClass.name.contains("SQLite")) {
            if (message.contains("UNIQUE constraint", ignoreCase = true) ||
                message.contains("constraint failed", ignoreCase = true) ||
                CONSTRAINT_CODE.containsMatchIn(message)
            ) {
                return true
            }
        }
        current = current.cause
    }
    return false
}

private val CONSTRAINT_CODE = Regex("""\b(?:code|error)\s*[:=]?\s*(?:19|1555|2067)\b""", RegexOption.IGNORE_CASE)
