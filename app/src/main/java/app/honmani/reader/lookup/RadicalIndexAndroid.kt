package app.honmani.reader.lookup

import android.content.Context

/** The index from the Android APK's assets, read once; reads the file, so not for the main thread. */
fun RadicalIndex.Companion.load(context: Context): RadicalIndex = loadCached {
    context.applicationContext.assets.open(RadicalIndex.ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
