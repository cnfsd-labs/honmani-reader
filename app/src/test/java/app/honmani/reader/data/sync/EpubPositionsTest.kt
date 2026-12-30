package app.honmani.reader.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubPositionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var positions: EpubPositions

    @Before
    fun setUp() {
        positions = EpubPositions.read(testEpub(folder.newFile("book.epub")))!!
    }

    @Test
    fun countsAsTtuDoes() {
        // 吾輩は猫である (7) + 名前は未だ無い (7, not the reading ま) + 二 (1) + どこで生れたかとんと見当がつかぬ (16).
        assertEquals(31, positions.total)
        assertEquals(7, EpubPositions.count("吾輩は猫である。"))
        assertEquals(4, EpubPositions.count("ABC 1、。・"))
    }

    @Test
    fun countsTheSameCharactersAsTtusRegexAtTheEdges() {
        // Same table as web-tests/tests/highlights.spec.js (ttu's /i/u regex, run in Chromium).
        assertEquals(5, EpubPositions.count("\u017F\u212A\uFA0E\uFF66\u3007"))
        assertEquals(0, EpubPositions.count("\uF900\uFAD9\u3021\u3038\u303A\u303C\u30FB\uD87E\uDC00"))
    }

    @Test
    fun readsKoreaderPositions() {
        assertEquals(18, positions.charactersAt("/body/DocFragment[2]/body/p/text().3"))
        assertEquals(12, positions.charactersAt("/body/DocFragment[1]/body/div/p[2]/text()[2].1"))
        assertEquals(7, positions.charactersAt("/body/DocFragment[1]/body/div/p[2]"))
        assertEquals(10, positions.charactersAt("/body/DocFragment[1]/body/div[1]/p[2]/ruby/text().0"))
        // Explicit first indexes, as newer KOReader writes them.
        assertEquals(18, positions.charactersAt("/body/DocFragment[2]/body[1]/p[1]/text()[1].3"))
    }

    @Test
    fun aPathThatNoLongerFits_givesNullOrTheParagraph() {
        assertNull(positions.charactersAt("/body/DocFragment[2]/body/p[9]/text().3"))
        assertNull(positions.charactersAt("/body/DocFragment[2]/body/section/p/text().3"))
        // Only the text node is off: the paragraph's start.
        assertEquals(7, positions.charactersAt("/body/DocFragment[1]/body/div/p[2]/text()[7].1"))
    }

    @Test
    fun positionsOutsideTheBookAreNull() {
        assertNull(positions.charactersAt("/body/DocFragment[3]/body/p/text().0"))
        assertNull(positions.charactersAt("/body/DocFragment[99999999999]/body/p/text().0"))
        assertNull(positions.charactersAt("42"))
        assertNull(positions.charactersAt(""))
    }

    @Test
    fun writesPositionsKoreaderReads() {
        assertEquals("/body/DocFragment[1]/body/div[1]/p[1]/text()[1].0", positions.xpointerAt(0))
        assertEquals("/body/DocFragment[1]/body/div[1]/p[2]/text()[2].1", positions.xpointerAt(12))
        assertEquals("/body/DocFragment[1]/body/div[1]/p[2]/ruby[1]/text()[1].0", positions.xpointerAt(10))
        assertEquals("/body/DocFragment[2]/body/h1[1]/text()[1].0", positions.xpointerAt(14))
        assertEquals("/body/DocFragment[2]/body/p[1]/text()[1].17", positions.xpointerAt(31))
    }

    @Test
    fun everyPositionSurvivesTheRoundTrip() {
        for (n in 0..positions.total) {
            assertEquals("position $n", n, positions.charactersAt(positions.xpointerAt(n)!!))
        }
    }

    @Test
    fun textsComeByDocument_withoutRubyReadings_markingFurigana() {
        val texts = EpubPositions.texts(folder.root.resolve("book.epub"))!!

        assertEquals(2, texts.size)
        // The word under furigana stays whole: 未だ, not 未まだ.
        assertEquals("吾輩は猫である。名前は未だ無い。", texts[0].text.filterNot { it.isWhitespace() || it == '\u00A0' })
        assertEquals("二どこで生れたかとんと見当がつかぬ。", texts[1].text.filterNot { it.isWhitespace() })
        // Each paragraph ends a line, so sentences without 。 still end there.
        assertTrue("吾輩は猫である。\n" in texts[0].text)
        // Only 未 has furigana.
        val first = texts[0]
        assertEquals(listOf("未"), first.text.indices.filter { first.ruby[it] }.map { first.text[it].toString() })
    }

    @Test
    fun sectionsBeginWhereTtuCountsThem() {
        val sections = EpubPositions.sectionStarts(testEpub(folder.newFile("sections.epub")))!!
        // c1 holds 14 characters (the reading ま and the entity space are not counted), c2 the other 17.
        assertEquals(mapOf("ttu-c1" to 0, "ttu-c2" to 14), sections.starts)
        assertEquals(31, sections.total)
    }

    @Test
    fun aPlainTextIsCutIntoTtusSections() {
        val line = "あ".repeat(99) + "。"
        // 100 lines are 10,000 characters: the next one takes the section over that.
        val sections = EpubPositions.plainTextSections((1..150).joinToString("\r\n\r\n") { "　$line" })
        assertEquals(mapOf("section-1" to 0, "section-2" to 101 * 99), sections.starts)
        assertEquals(150 * 99, sections.total)
        // One line for the whole book: cut after its punctuation, runs of it staying together.
        val long = EpubPositions.plainTextSections((1..150).joinToString("") { "あ".repeat(98) + "！？" })
        assertEquals(mapOf("section-1" to 0, "section-2" to 101 * 98), long.starts)
        assertEquals("a line without an end", 400, EpubPositions.plainTextSections("い".repeat(400)).total)
    }

    @Test
    fun aGaijiPictureIsOneCharacterInASectionStart_andHiddenTextIsNone() {
        val file = folder.newFile("gaiji.epub")
        java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
            val entries = mapOf(
                "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""",
                "content.opf" to """<package><manifest><item id="a" href="a.xhtml"/><item id="b" href="b.xhtml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""",
                "a.xhtml" to """<html><body><p>東<img class="gaiji" src="g.png"/>京<span hidden="">隠れ</span><span aria-hidden="true">隠</span><img src="cover.png"/></p></body></html>""",
                "b.xhtml" to """<html><body><p>本</p></body></html>""",
            )
            for ((name, text) in entries) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }

        val sections = EpubPositions.sectionStarts(file)!!

        assertEquals(mapOf("ttu-a" to 0, "ttu-b" to 3), sections.starts)
        assertEquals(4, sections.total)
        assertNull(EpubPositions.sectionStarts(folder.newFile("not.epub")))
    }

    @Test
    fun gaijiPicturesCountAsOneCharacter_andSurviveTheRoundTrip() {
        val file = folder.newFile("gaiji-positions.epub")
        java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
            val entries = mapOf(
                "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""",
                "content.opf" to """<package><manifest><item id="a" href="a.xhtml"/><item id="b" href="b.xhtml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>""",
                "a.xhtml" to """<html><body><p>東<img class="gaiji" src="g.png"/>京<img class="x-gaiji-wide" src="h.png"/></p><p>都<img src="cover.png"/></p></body></html>""",
                "b.xhtml" to """<html><body><p>本</p></body></html>""",
            )
            for ((name, text) in entries) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }

        val gaiji = EpubPositions.read(file)!!

        // 東 + gaiji + 京 + gaiji + 都 (a picture without the class counts nothing), then 本: as sectionStarts counts.
        assertEquals(6, gaiji.total)
        assertEquals(EpubPositions.sectionStarts(file)!!.total, gaiji.total)
        assertEquals("/body/DocFragment[1]/body/p[1]/img[1]", gaiji.xpointerAt(1))
        assertEquals("/body/DocFragment[1]/body/p[2]/text()[1].0", gaiji.xpointerAt(4))
        assertEquals(4, gaiji.charactersAt("/body/DocFragment[1]/body/p[2]/text()[1].0"))
        assertEquals(5, gaiji.charactersAt("/body/DocFragment[2]/body/p[1]/text()[1].0"))
        for (n in 0..gaiji.total) {
            assertEquals("position $n", n, gaiji.charactersAt(gaiji.xpointerAt(n)!!))
        }
    }

    @Test
    fun notAnEpubGivesNull() {
        assertNull(EpubPositions.read(folder.newFile("empty.epub").apply { writeText("not a zip") }))
        assertNull(EpubPositions.texts(folder.root.resolve("empty.epub")))
    }

    private fun epubWithChapter(name: String, chapter: String): java.io.File = epubWithChapter(name, chapter.toByteArray())

    private fun epubWithChapter(name: String, chapter: ByteArray): java.io.File {
        val file = folder.newFile(name)
        java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
            fun putBytes(path: String, bytes: ByteArray) {
                zip.putNextEntry(java.util.zip.ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
            fun put(path: String, text: String) = putBytes(path, text.toByteArray())
            put("META-INF/container.xml", """<container><rootfiles><rootfile full-path="content.opf"/></rootfiles></container>""")
            put("content.opf", """<package><manifest><item id="c" href="c.xhtml"/></manifest><spine><itemref idref="c"/></spine></package>""")
            putBytes("c.xhtml", chapter)
        }
        return file
    }

    @Test
    fun utf16PagesAreDecoded_withAndWithoutByteOrderMark() {
        val page = """<?xml version="1.0" encoding="UTF-16"?><html><body><p>吾輩は猫である。</p></body></html>"""
        val withoutDeclaration = "<html><body><p>吾輩は猫である。</p></body></html>"
        val bom = { first: Int, second: Int -> byteArrayOf(first.toByte(), second.toByte()) }
        val samples = mapOf(
            "le-bom" to bom(0xFF, 0xFE) + page.toByteArray(Charsets.UTF_16LE),
            "be-bom" to bom(0xFE, 0xFF) + page.toByteArray(Charsets.UTF_16BE),
            "le" to page.toByteArray(Charsets.UTF_16LE),
            "be" to page.toByteArray(Charsets.UTF_16BE),
            "le-plain" to withoutDeclaration.toByteArray(Charsets.UTF_16LE),
            "be-plain" to withoutDeclaration.toByteArray(Charsets.UTF_16BE),
            "utf8-bom" to byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + page.toByteArray(),
            // Declared UTF-16 but really UTF-8: the declaration must not garble it.
            "utf8-liar" to page.toByteArray(),
        )
        for ((name, bytes) in samples) {
            val file = epubWithChapter("$name.epub", bytes)
            assertEquals(name, 7, EpubPositions.read(file)!!.total)
            assertEquals(name, "吾輩は猫である。", EpubPositions.texts(file)!!.single().text.trim())
        }
    }

    @Test
    fun shiftJisDeclarationStillWorks() {
        val page = """<?xml version="1.0" encoding="Shift_JIS"?><html><body><p>吾輩は猫である。</p></body></html>"""
        val file = epubWithChapter("sjis.epub", page.toByteArray(charset("Shift_JIS")))
        assertEquals(7, EpubPositions.read(file)!!.total)
    }

    @Test
    fun shiftJisIsReadAsWindowsWritesIt() {
        val page = """<?xml version="1.0" encoding="Shift_JIS"?><html><body><p>①吾輩～</p></body></html>"""
        assertEquals(page, EpubPositions.decodeText(page.toByteArray(charset("windows-31j"))))
    }

    @Test
    fun aChapterThatInflatesBeyondTheLimitIsNotRead() {
        // Compresses to a few KB, inflates past the cap: must not be held in memory.
        val size = EpubPositions.MAX_DOCUMENT_BYTES + 1
        val file = epubWithChapter("bomb.epub", "<html><body><p>" + "あ".repeat(size / 3 + 1))

        assertNull(EpubPositions.read(file))
        assertNull(EpubPositions.texts(file))
    }

    @Test
    fun deeplyNestedMarkupDoesNotOverflowTheStack() {
        val depth = 30_000 // 20,000 already overflows an uncapped recursive walk
        val file = epubWithChapter(
            "deep.epub",
            "<html><body>" + "<div>".repeat(depth) + "<p>吾輩は猫である。</p>" + "</div>".repeat(depth) + "</body></html>",
        )

        val deep = EpubPositions.read(file)!!
        assertEquals(7, deep.total)
        // Every position still maps back, however the tree was cut.
        for (n in 0..deep.total) assertEquals(n, deep.charactersAt(deep.xpointerAt(n)!!))
        assertEquals("吾輩は猫である。", EpubPositions.texts(file)!!.single().text.trim())
    }

    @Test
    fun nestingIsCutOffAtAFixedDepth() {
        val document = Xhtml.parse("<div>".repeat(Xhtml.MAX_DEPTH * 3) + "x")
        var node = document
        var levels = 0
        while (true) {
            node = node.children.firstOrNull { !it.isText } ?: break
            levels++
        }
        assertEquals(Xhtml.MAX_DEPTH, levels)
        assertEquals("div", document.find("div")?.name)
        assertEquals(Xhtml.MAX_DEPTH * 3, document.findAll("div").size)
    }
}
