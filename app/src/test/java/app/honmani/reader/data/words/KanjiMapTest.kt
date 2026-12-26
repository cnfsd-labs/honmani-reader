package app.honmani.reader.data.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KanjiMapTest {
    private val grades = listOf("人" to 1, "日" to 1, "食" to 2, "鬱" to 8)

    private fun knowledge(
        read: Map<String, Int> = emptyMap(),
        learning: Set<String> = emptySet(),
        known: Set<String> = emptySet(),
        ignored: Set<String> = emptySet(),
    ) = WordKnowledge(read.mapValues { ReadWord(1_000, it.value) }, emptyMap(), learning, known = known, ignored = ignored)

    private fun KanjiMap.state(character: String) = groups.flatMap { it.kanji }.single { it.character == character }.state

    @Test
    fun aKanjiIsAsFarAsTheBestKnownWordWithIt() {
        val map = KanjiMap.of(
            grades,
            knowledge(read = mapOf("食べる" to 20, "人日" to 1), learning = setOf("人食い"), known = setOf("日")),
        )
        assertEquals(KanjiState.KNOWN, map.state("食"))
        assertEquals(KanjiState.LEARNING, map.state("人"))
        assertEquals(KanjiState.KNOWN, map.state("日"))
        assertEquals(KanjiState.UNSEEN, map.state("鬱"))
        assertEquals(listOf(4, 3, 2), listOf(map.total, map.met, map.known))
    }

    @Test
    fun aWordReadOftenButLookedUpAgainIsBeingLearned() {
        val map = KanjiMap.of(grades, knowledge(read = mapOf("食べる" to 50), learning = setOf("食べる")))
        assertEquals(KanjiState.LEARNING, map.state("食"))
    }

    @Test
    fun ignoredWordsSayNothing() {
        val map = KanjiMap.of(grades, knowledge(read = mapOf("人日" to 3), ignored = setOf("人日")))
        assertEquals(0, map.met)
    }

    @Test
    fun theWordsOfAKanjiComeBestKnownFirst() {
        val map = KanjiMap.of(grades, knowledge(read = mapOf("食事" to 2, "食べる" to 30, "食器" to 4), learning = setOf("夕食")))
        assertEquals(listOf("食べる", "夕食", "食器", "食事"), map.groups.flatMap { it.kanji }.single { it.character == "食" }.words)
    }

    @Test
    fun kanjiOutsideTheListGetAGroupOnlyOnceMetAndDontCount() {
        assertEquals(listOf(1, 2, 8), KanjiMap.of(grades, knowledge()).groups.map { it.grade })
        val map = KanjiMap.of(grades, knowledge(known = setOf("嘘")))
        assertNull(map.groups.last().grade)
        assertEquals(listOf("嘘"), map.groups.last().kanji.map { it.character })
        assertEquals(0, map.known)
    }
}
