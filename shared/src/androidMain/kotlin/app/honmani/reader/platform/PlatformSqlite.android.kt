package app.honmani.reader.platform

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver

actual fun openSqliteConnection(path: String, readOnly: Boolean): SQLiteConnection =
    if (readOnly) {
        AndroidSQLiteConnection(
            SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY),
        )
    } else {
        AndroidSQLiteDriver().open(path)
    }
