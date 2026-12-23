package app.honmani.reader.data.manga

import app.honmani.reader.data.difficulty.BookDifficulty
import app.honmani.reader.data.difficulty.Difficulty
import app.honmani.reader.data.difficulty.DifficultyStore
import app.honmani.reader.data.difficulty.Lexicon
import app.honmani.reader.data.difficulty.LexiconSources
import app.honmani.reader.data.difficulty.Segmenter
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.sync.RubyText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Grades series on the books' scale, from the text recognised so far. A series is graded again once half as much
 * text again has been read, or when the dictionaries change.
 */
class MangaGrader(
    private val store: DifficultyStore,
    private val cache: MangaOcrCache,
    private val library: () -> MangaLibrarySnapshot,
    private val sources: suspend () -> LexiconSources?,
    private val lexicon: suspend (LexiconSources) -> Lexicon,
) {
    private val mutex = Mutex()

    /** Returns how many series were graded. */
    suspend fun gradeAll(): Int = mutex.withLock {
        if (store.grades.value.isEmpty()) store.load()
        val snapshot = library()
        val pages = HashMap<String, Int>()
        for (chapter in snapshot.chapters) {
            if (chapter.isDownloaded) pages.merge(chapter.seriesId, cache.cachedPageCount(chapter.seriesId, chapter.canonicalChapterKey), Int::plus)
        }
        val read = pages.filterValues { it > 0 }
        if (read.isEmpty()) return 0
        val signature = (sources() ?: return 0).signature
        val due = read.filter { (series, count) -> isDue(store.grades.value[series]?.signature, signature, count) }
        if (due.isEmpty()) return 0
        val segmenter = Segmenter(lexicon(sources() ?: return 0))
        val chapters = snapshot.chapters.filter { it.isDownloaded }.groupBy { it.seriesId }
        for ((series, count) in due) {
            val texts = chapters.getValue(series).sortedBy { it.chapterNumber ?: Float.MAX_VALUE }.asSequence().map { chapter ->
                // Speech bubbles rarely end in a full stop: each is a sentence of its own.
                RubyText(cache.pages(series, chapter.canonicalChapterKey).flatMap { it.bubbles }.joinToString("\n") { it.text })
            }
            val grade = Difficulty.of(texts, segmenter)
                ?: BookDifficulty(Difficulty.VERSION, score = 0, r95 = 0, kanjiShare = 0f, sentenceLength = 0f, words = 0, distinctWords = 0, unknownShare = 0f)
            store.save(series, StoredDifficulty(grade, "$signature#$count"))
        }
        due.size
    }

    companion object {
        internal fun isDue(stored: String?, signature: String, pages: Int): Boolean {
            if (stored == null || stored.substringBeforeLast('#') != signature) return true
            val then = stored.substringAfterLast('#').toIntOrNull() ?: return true
            return pages >= then + maxOf(1, then / 2)
        }

        /** How many pages a grade was made from. */
        fun pagesOf(grade: StoredDifficulty): Int = grade.signature.substringAfterLast('#').toIntOrNull() ?: 0
    }
}
