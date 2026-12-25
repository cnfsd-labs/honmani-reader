package app.honmani.reader.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/** Creates the Android [HonmaniDatabase] backed by the framework SQLite driver. */
fun HonmaniDatabase.Companion.create(context: Context): HonmaniDatabase =
    Room.databaseBuilder(context.applicationContext, HonmaniDatabase::class.java, NAME)
        .addMigrations(*MIGRATIONS)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                // Keep more dictionary B-tree pages hot than SQLite's 2 MB default without changing schema.
                db.execSQL("PRAGMA cache_size = -12288")
                db.execSQL("PRAGMA temp_store = MEMORY")
            }
        })
        .build()
