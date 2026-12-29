package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.BookWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookCoverageTest {
    /** 猫 (rank 900) used 6 times, 行く (rank 50) 3 times, 鼬 (rank 40,000) once. */
    private val book = BookWords(
        keys = listOf("猫", "行く", "鼬"),
        ranks = intArrayOf(900, 50, 40_000),
        positions = listOf(ShortArray(6) { (it * 100).toShort() }, ShortArray(3), ShortArray(1)),
    )

    private fun knowledge(known: Set<String> = emptySet(), learning: Set<String> = emptySet(), read: Map<String, ReadWord> = emptyMap()) =
        WordKnowledge(read = read, progress = emptyMap(), learning = learning, known = known)

    @Test
    fun onlyWordsOfTheBookLearnedAfterItCount() {
        fun word(text: String, learnedAt: Long?, ignored: Boolean = false) = WordEntity(
            expression = text, reading = "", gloss = "", status = WordStatus.LEARNED, ignored = ignored, lookupCount = 1, firstLookedUpAt = 1, lastLookedUpAt = 1,
            rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0, learnedAt = learnedAt,
        )
        val saved = listOf(word("猫", 200), word("行く", 50), word("犬", 300), word("鼬", 300, ignored = true))

        assertEquals(1, BookCoverage.learnedSince(book, saved, since = 100))
        assertEquals(0, BookCoverage.learnedSince(book, saved, since = 250))
    }

    @Test
    fun aNewReaderKnowsNothing_howeverCommonTheWords() {
        assertEquals(BookCoverage(0f, newWords = 3), BookCoverage.of(book, WordKnowledge.EMPTY))
    }

    @Test
    fun onlyWordsMarkedKnownCount_byTheirUses() {
        // 猫 is Known (6 of 10 uses); 行く is only learning; 鼬 was read once, which is not known.
        val state = knowledge(known = setOf("猫"), learning = setOf("行く"), read = mapOf("鼬" to ReadWord(40_000, 1)))

        assertEquals(BookCoverage(0.6f, newWords = 1), BookCoverage.of(book, state))
    }

    @Test
    fun aWordReadOftenEnoughIsKnown_butNotWhileLearning() {
        val read = mapOf("行く" to ReadWord(50, WordProgress.KNOWN), "猫" to ReadWord(900, WordProgress.KNOWN))

        // 行く counts (3 of 10 uses); 猫 is read as often but is being learned; 鼬 is new.
        assertEquals(BookCoverage(0.3f, newWords = 1), BookCoverage.of(book, knowledge(read = read, learning = setOf("猫"))))
    }

    @Test
    fun theWordsUsedMostRaiseWhatIsKnown() {
        // Thirty words, the first twenty used nine times each, the rest once: 190 uses.
        val long = BookWords(
            keys = List(30) { "語$it" },
            ranks = IntArray(30) { 1_000 + it },
            positions = List(30) { ShortArray(if (it < 20) 9 else 1) },
        )
        assertEquals(180f / 190, BookCoverage.of(long, WordKnowledge.EMPTY)!!.withTop!!, 0.001f)
        // A handful of new words needs no first list.
        assertNull(BookCoverage.of(book, WordKnowledge.EMPTY)!!.withTop)
    }

    @Test
    fun everyWordKnownOrLearningLeavesNothingNew() {
        val state = knowledge(known = setOf("猫", "鼬"), learning = setOf("行く"))

        assertEquals(BookCoverage(0.7f, newWords = 0), BookCoverage.of(book, state))
    }

    @Test
    fun aBookWithoutWordsHasNoCoverage() {
        assertNull(BookCoverage.of(BookWords(emptyList(), IntArray(0), emptyList()), WordKnowledge.EMPTY))
    }

    @Test
    fun unknownWordsComeMostUsedFirst_cappedWithTheirTotal() {
        val all = UnknownWords.of(book, WordKnowledge.EMPTY)
        assertEquals(listOf("猫", "行く", "鼬"), all.words.map { it.key })
        assertEquals(3, all.total)
        // A cap keeps the most used and still counts the rest.
        assertEquals(UnknownWords(listOf(UnknownWord("猫", 6), UnknownWord("行く", 3)), 3), UnknownWords.of(book, WordKnowledge.EMPTY, limit = 2))
    }

    @Test
    fun particlesAreCountedButNotListed() {
        val words = BookWords(keys = listOf("が\u0000が", "先生\u0000せんせい"), ranks = intArrayOf(1, 2), positions = listOf(shortArrayOf(1, 2, 3), shortArrayOf(1)))
        assertEquals(UnknownWords(listOf(UnknownWord("先生\u0000せんせい", 1)), 2), UnknownWords.of(words, WordKnowledge.EMPTY))
    }

    @Test
    fun unknownWordsLeaveOutKnownAndLearningWords_asTheCoverageCountsThem() {
        val state = knowledge(known = setOf("猫"), learning = setOf("行く"))

        assertEquals(UnknownWords(listOf(UnknownWord("鼬", 1)), 1), UnknownWords.of(book, state))
        assertEquals(BookCoverage.of(book, state)!!.newWords, UnknownWords.of(book, state).total)
        assertEquals(emptyList<UnknownWord>(), UnknownWords.of(book, knowledge(known = setOf("猫", "鼬"), learning = setOf("行く"))).words)
    }

    @Test
    fun ignoredWordsLeaveBothSidesOfTheCoverage_andTheNewWords() {
        // 猫 ignored (6 uses): of the other 4 uses only 行く (3) is known; 鼬 is the one new word.
        val state = WordKnowledge(
            read = emptyMap(),
            progress = emptyMap(),
            learning = emptySet(),
            known = setOf("行く"),
            ignored = setOf("猫"),
        )

        assertEquals(BookCoverage(0.75f, newWords = 1), BookCoverage.of(book, state))
        assertEquals(UnknownWords(listOf(UnknownWord("鼬", 1)), 1), UnknownWords.of(book, state))
    }

    @Test
    fun aRangeListsOnlyTheWordsUsedThere_byTheirUsesThere() {
        // 猫 is used at steps 0, 100, ... 500; 行く and 鼬 only at 0.
        assertEquals(UnknownWords(listOf(UnknownWord("猫", 3)), 1), UnknownWords.of(book, WordKnowledge.EMPTY, range = 100..300))
        assertEquals(
            UnknownWords(listOf(UnknownWord("行く", 3), UnknownWord("猫", 1), UnknownWord("鼬", 1)), 3),
            UnknownWords.of(book, WordKnowledge.EMPTY, range = 0..50),
        )
        assertEquals(UnknownWords(emptyList(), 0), UnknownWords.of(book, WordKnowledge.EMPTY, range = 600..BookWords.POSITIONS))
    }
}
