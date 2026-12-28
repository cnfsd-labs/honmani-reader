package app.honmani.reader.data.manga

import app.honmani.reader.data.readStored
import app.honmani.reader.data.replaceFileAtomically
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.writeTextAtomically
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The pictures of words met in manga, for the cards: kept when a word is looked up, as Mihon may delete the chapter once
 * it is read. Words from the same panel share a file. Past [maxBytes] the longest unseen go, never one the reader chose.
 */
class MangaPictureStore(private val dir: File, private val maxBytes: Long = 200L * 1024 * 1024) {
    @Serializable
    data class Kept(
        /** The file's name; null: the reader wants none for this word. */
        val image: String?,
        /** Where the word stands, in shares of the picture. */
        val word: List<MangaBox> = emptyList(),
        /** The reader chose this part. */
        val chosen: Boolean = false,
    )

    /** What is kept for [sentence]; null if nothing is (any more). */
    @Synchronized
    fun find(sentence: ReviewSentence): Kept? {
        val note = noteOf(sentence) ?: return null
        val kept = readStored(note, null) { json.decodeFromString(Kept.serializer(), it.readText()) } ?: return null
        if (kept.image == null) return kept
        val image = File(dir, kept.image)
        if (!image.isFile) {
            note.delete()
            return null
        }
        val now = System.currentTimeMillis()
        image.setLastModified(now)
        note.setLastModified(now)
        return kept
    }

    fun file(kept: Kept): File? = kept.image?.let { File(dir, it) }?.takeIf { it.isFile }

    @Synchronized
    fun put(sentence: ReviewSentence, jpeg: ByteArray, word: List<MangaBox>, chosen: Boolean): Kept? {
        val note = noteOf(sentence) ?: return null
        dir.mkdirs()
        val image = File(dir, hash(jpeg) + ".jpg")
        if (!image.isFile) {
            val part = File(dir, image.name + ".part")
            part.writeBytes(jpeg)
            if (!replaceFileAtomically(part, image)) return null
        }
        val kept = Kept(image.name, word, chosen)
        if (!write(note, kept)) return null
        prune(keep = image)
        return kept
    }

    /** No picture for this word. */
    @Synchronized
    fun hide(sentence: ReviewSentence) {
        dir.mkdirs()
        noteOf(sentence)?.let { write(it, Kept(image = null, chosen = true)) }
    }

    @Synchronized
    fun forget(sentence: ReviewSentence) {
        noteOf(sentence)?.delete()
    }

    private fun write(note: File, kept: Kept) = writeTextAtomically(note, json.encodeToString(Kept.serializer(), kept))

    /** By the page and the word as written there: a sentence can be edited, and starts elsewhere then. */
    private fun noteOf(sentence: ReviewSentence): File? {
        val place = sentence.manga ?: return null
        if (sentence.start !in 0..sentence.end || sentence.end > sentence.text.length) return null
        val word = sentence.text.substring(sentence.start, sentence.end)
        return File(dir, hash(listOf(place.series, place.chapter, place.page, word).joinToString("\u0000").toByteArray()) + ".json")
    }

    private fun prune(keep: File) {
        val images = dir.listFiles { file -> file.extension == "jpg" }.orEmpty()
        var bytes = images.sumOf { it.length() }
        if (bytes <= maxBytes) return
        val notes = dir.listFiles { file -> file.extension == "json" }.orEmpty().mapNotNull { note ->
            readStored(note, null) { json.decodeFromString(Kept.serializer(), it.readText()) }?.let { note to it }
        }
        val chosen = notes.mapNotNullTo(HashSet()) { (_, kept) -> kept.image.takeIf { kept.chosen } }
        for (image in images.sortedBy { it.lastModified() }) {
            // A little further than needed, so that not every new one looks through all.
            if (bytes <= maxBytes * 9 / 10) break
            if (image == keep || image.name in chosen) continue
            bytes -= image.length()
            image.delete()
            notes.filter { (_, kept) -> kept.image == image.name }.forEach { (note, _) -> note.delete() }
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes).take(12).joinToString("") { "%02x".format(it) }
    }
}
