package app.honmani.reader.platform

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY

actual fun openSqliteConnection(path: String, readOnly: Boolean): SQLiteConnection {
    val driver = BundledSQLiteDriver()
    return if (readOnly) {
        driver.open(path, SQLITE_OPEN_READONLY)
    } else {
        driver.open(path)
    }
}
