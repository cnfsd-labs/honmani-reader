package app.honmani.reader.lookup

import java.io.IOException

/** Loads the radical index from bundled JVM classpath resources (`assets/radicals.txt`). */
fun RadicalIndex.Companion.loadFromResources(): RadicalIndex = loadCached {
    val path = "assets/${RadicalIndex.ASSET}"
    val stream = RadicalIndex::class.java.classLoader?.getResourceAsStream(path)
        ?: throw IOException("Missing bundled resource: $path")
    stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
}
