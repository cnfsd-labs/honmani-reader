package app.honmani.reader.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiContextBuilderTest {

    @Test
    fun trimsBlankEntriesAndKeepsNearestThreeBeforeAndAfter() {
        val ctx = AiContextBuilder.build(
            selectedSentence = "  本を読んでいます。  ",
            beforeSentences = listOf("b0", "  ", "b1", "b2", "b3", "b4"),
            afterSentences = listOf("", "a1", "a2", "a3", "a4", "a5"),
            targetWord = "  読む  ",
        )

        assertEquals("本を読んでいます。", ctx.selectedSentence)
        assertEquals(listOf("b2", "b3", "b4"), ctx.beforeSentences)
        assertEquals(listOf("a1", "a2", "a3"), ctx.afterSentences)
        assertEquals("読む", ctx.targetWord)
    }

    @Test
    fun blankTargetWordBecomesNull() {
        val ctx = AiContextBuilder.build(
            selectedSentence = "テスト。",
            targetWord = "   ",
        )
        assertNull(ctx.targetWord)
        assertTrue(ctx.beforeSentences.isEmpty())
        assertTrue(ctx.afterSentences.isEmpty())
    }

    @Test
    fun enforcesPerSentenceAndTotalCharCapsPrioritizingSelectedSentence() {
        val selected = "選".repeat(400)
        val before = listOf(
            "前".repeat(350),
            "近".repeat(300),
            "最".repeat(300),
        )
        val after = listOf(
            "後".repeat(300),
            "次".repeat(300),
            "遠".repeat(300),
        )

        val ctx = AiContextBuilder.build(
            selectedSentence = selected,
            beforeSentences = before,
            afterSentences = after,
        )

        assertEquals(AiContextBuilder.MAX_SENTENCE_CHARS, ctx.selectedSentence.length)
        assertTrue(ctx.beforeSentences.all { it.length <= AiContextBuilder.MAX_SENTENCE_CHARS })
        assertTrue(ctx.afterSentences.all { it.length <= AiContextBuilder.MAX_SENTENCE_CHARS })

        val total = ctx.selectedSentence.length +
            ctx.beforeSentences.sumOf { it.length } +
            ctx.afterSentences.sumOf { it.length }
        assertTrue("Total $total exceeded ${AiContextBuilder.MAX_TOTAL_CHARS}", total <= AiContextBuilder.MAX_TOTAL_CHARS)
        assertEquals(AiContextBuilder.MAX_TOTAL_CHARS, total)

        // Selected (300) + nearest before (300) + nearest after (300) + second-nearest before (300) = 1200.
        assertEquals(listOf("近".repeat(300), "最".repeat(300)), ctx.beforeSentences)
        assertEquals(listOf("後".repeat(300)), ctx.afterSentences)
    }

    @Test
    fun doesNotSplitSurrogatePairsWhenClamping() {
        // U+20BB7 (𠮷) is a 2-char UTF-16 surrogate pair.
        val pair = "\uD842\uDFB7"
        val text = "あ".repeat(AiContextBuilder.MAX_SENTENCE_CHARS - 1) + pair

        val ctx = AiContextBuilder.build(selectedSentence = text)

        assertEquals(AiContextBuilder.MAX_SENTENCE_CHARS - 1, ctx.selectedSentence.length)
        assertTrue(!ctx.selectedSentence.last().isHighSurrogate())
    }
}
