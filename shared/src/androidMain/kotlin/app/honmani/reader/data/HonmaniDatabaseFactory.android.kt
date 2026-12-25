package app.honmani.reader.data

import android.content.Context
import androidx.room.Room

/** Creates the Android [HonmaniDatabase] backed by the framework SQLite driver. */
fun HonmaniDatabase.Companion.create(context: Context): HonmaniDatabase =
    Room.databaseBuilder(context.applicationContext, HonmaniDatabase::class.java, NAME)
        .addMigrations(*MIGRATIONS)
        .build()
