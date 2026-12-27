package app.honmani.reader.data.examples

import app.honmani.reader.data.difficulty.BookWords
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.review.FoundSentence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadSentencesTest {
    private fun book(name: String, progress: Float, opened: Long, hidden: Boolean = false, finished: Long? = null) = BookEntity(
        contentHash = name, title = name, format = BookFormat.EPUB, fileName = name, addedAt = 0,
        lastOpenedAt = opened, progress = progress, hidden = hidden, finishedAt = finished,
    )

    private fun words(vararg places: Pair<String, List<Int>>) =
        BookWords(places.map { it.first }, IntArray(places.size) { 1 }, places.map { (_, at) -> ShortArray(at.size) { at[it].toShort() } })

    private val enabled = MutableStateFlow(true)
    private var library = listOf<BookEntity>()
    private var kept = mapOf<String, BookWords>()
    private var version = 1L
    private var loads = 0
    private var asked = 0
    private val sentences = ReadSentences(
        books = { library },
        words = { loads++; kept[it] },
        version = { version },
        enabled = enabled,
        find = { asked++; FoundSentence("猫がいる。", 0, 1) },
        dispatcher = Dispatchers.Unconfined,
    )

    private fun titles(word: String, reading: String = "", usuallyKana: Boolean = false) =
        runBlocking { sentences.booksWith(word, reading, usuallyKana).map { it.book.title } }

    @Test
    fun onlyWhatIsReadIsShown() {
        library = listOf(book("half", 0.5f, 3), book("new", 0f, 4), book("finished", 0.9f, 1, finished = 5), book("hidden", 1f, 9, hidden = true))
        val everywhere = words("猫" to listOf(1000, 9000), "犬" to listOf(9999), "鳥" to listOf(4990))
        kept = library.associate { it.contentHash to everywhere }
        // The book opened last comes first.
        assertEquals(listOf("half", "finished"), titles("猫"))
        // Still ahead in the half-read book: not given away.
        assertEquals(listOf("finished"), titles("犬"))
        // On the page just read: nothing met "before".
        assertEquals(listOf("finished"), titles("鳥"))
        assertEquals(emptyList<String>(), titles("馬"))
    }

    @Test
    fun aWordUsuallyInKanaIsFoundByItsReading() {
        library = listOf(book("a", 1f, 1))
        kept = mapOf("a" to words("こと" to listOf(5), "はし" to listOf(7)))
        assertEquals(listOf("a"), titles("事", "こと", usuallyKana = true))
        assertEquals(emptyList<String>(), titles("橋", "はし"))
    }

    @Test
    fun aWordOnEveryPageNeedsNoExample() {
        library = listOf(book("a", 1f, 1))
        kept = mapOf("a" to words("言う" to List(ReadSentences.EVERYWHERE + 1) { it }))
        assertEquals(emptyList<String>(), titles("言う"))
    }

    @Test
    fun newlyGradedBooksAreTakenIn() {
        library = listOf(book("a", 1f, 1))
        assertEquals(emptyList<String>(), titles("猫"))
        kept = mapOf("a" to words("猫" to listOf(5)))
        version++
        assertEquals(listOf("a"), titles("猫"))
        titles("犬")
        assertEquals("a book is read again only when its words changed", 2, loads)
        enabled.value = false
        assertEquals(emptyList<String>(), titles("猫"))
    }

    @Test
    fun aSentenceIsLookedUpOnce() {
        val word = BookWithWord(book("a", 1f, 1), "猫")
        val found = runBlocking { sentences.sentence(word) to sentences.sentence(word) }
        assertEquals("猫", found.second?.surface)
        assertEquals(1, asked)
    }
}
