package app.honmani.reader.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplainMarkdownTest {

    @Test
    fun parsesHeadingsBulletsAndParagraphs() {
        val md = """
            # Meaning
            It means "I am reading a book."

            ## Grammar
            - **読んでいます**: progressive form of 読む
            * `を` marks the direct object
            1. Keep context in mind.

            First line
            second line.
        """.trimIndent()

        val blocks = ExplainMarkdown.parse(md)
        assertEquals(7, blocks.size)

        val h1 = blocks[0] as ExplainBlock.Heading
        assertEquals(1, h1.level)
        assertEquals("Meaning", h1.inlines.joinToString("") { it.text })

        val p1 = blocks[1] as ExplainBlock.Paragraph
        assertEquals("It means \"I am reading a book.\"", p1.inlines.joinToString("") { it.text })

        val h2 = blocks[2] as ExplainBlock.Heading
        assertEquals(2, h2.level)
        assertEquals("Grammar", h2.inlines.joinToString("") { it.text })

        assertTrue(blocks[3] is ExplainBlock.Bullet)
        assertTrue(blocks[4] is ExplainBlock.Bullet)
        assertTrue(blocks[5] is ExplainBlock.Bullet)

        val p2 = blocks[6] as ExplainBlock.Paragraph
        assertEquals("First line second line.", p2.inlines.joinToString("") { it.text })
    }

    @Test
    fun splitsBoldCodeAndJapaneseRuns() {
        val md = "Use **食べる** (to eat) with `ている` and **コーヒー好き**!"
        val block = ExplainMarkdown.parse(md).single() as ExplainBlock.Paragraph

        assertEquals(
            listOf(
                ExplainInline("Use ", bold = false, code = false, isJapanese = false),
                ExplainInline("食べる", bold = true, code = false, isJapanese = true),
                ExplainInline(" (to eat) with ", bold = false, code = false, isJapanese = false),
                ExplainInline("ている", bold = false, code = true, isJapanese = true),
                ExplainInline(" and ", bold = false, code = false, isJapanese = false),
                ExplainInline("コーヒー好き", bold = true, code = false, isJapanese = true),
                ExplainInline("!", bold = false, code = false, isJapanese = false),
            ),
            block.inlines,
        )
    }

    @Test
    fun recognizesIterationAndLongVowelMarksAndExcludesCjkPunctuation() {
        val md = "「人々」とラーメン。"
        val block = ExplainMarkdown.parse(md).single() as ExplainBlock.Paragraph

        assertEquals(
            listOf(
                ExplainInline("「", isJapanese = false),
                ExplainInline("人々", isJapanese = true),
                ExplainInline("」", isJapanese = false),
                ExplainInline("とラーメン", isJapanese = true),
                ExplainInline("。", isJapanese = false),
            ),
            block.inlines,
        )
    }

    @Test
    fun handlesBoldContainingMixedJapaneseEnglishAndCode() {
        val md = "**Verb `読む` means read**"
        val block = ExplainMarkdown.parse(md).single() as ExplainBlock.Paragraph

        assertEquals(
            listOf(
                ExplainInline("Verb ", bold = true, code = false, isJapanese = false),
                ExplainInline("読む", bold = true, code = true, isJapanese = true),
                ExplainInline(" means read", bold = true, code = false, isJapanese = false),
            ),
            block.inlines,
        )
    }

    @Test
    fun treatsUnclosedDelimitersAsLiteralTextAndBlankAsEmpty() {
        assertTrue(ExplainMarkdown.parse("   \n\t\n").isEmpty())

        val block = ExplainMarkdown.parse("Use **unclosed and `code").single() as ExplainBlock.Paragraph
        assertEquals("Use **unclosed and `code", block.inlines.joinToString("") { it.text })
        assertTrue(block.inlines.none { it.bold || it.code })
    }
}
