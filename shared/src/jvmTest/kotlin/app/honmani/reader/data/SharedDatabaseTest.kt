package app.honmani.reader.data

import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.GlossIndex
import app.honmani.reader.data.dictionary.Glossary
import app.honmani.reader.data.dictionary.TermEntity
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.FolderResult
import app.honmani.reader.data.library.Folders
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SharedDatabaseTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var database: HonmaniDatabase

    @Before
    fun setUp() {
        database = HonmaniDatabase.createInMemory()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun findsLookupsThatShareASentence() = runBlocking {
        val dao = database.wordDao()
        suspend fun word(expression: String, ignored: Boolean = false) = dao.insert(
            WordEntity(
                expression = expression, reading = "", gloss = "", ignored = ignored, lookupCount = 1, firstLookedUpAt = 1, lastLookedUpAt = 1,
                rankKey = 1.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
            ),
        )
        suspend fun lookup(word: Long, sentence: String, book: Long? = null) =
            dao.insertLookup(WordLookupEntity(wordId = word, surface = "", sentence = sentence, surfaceStart = 0, surfaceEnd = 1, bookId = book, lookedUpAt = 1))
        val cat = word("猫")
        val dog = word("犬")
        val name = word("太郎", ignored = true)
        lookup(cat, "猫と犬。")
        lookup(dog, "猫と犬。")
        lookup(name, "猫と犬。")
        lookup(word("は"), "猫と犬。")
        lookup(cat, "猫だけ。")
        lookup(cat, "猫だけ。")
        // From a book that is not here (any more): it may have been hidden.
        lookup(cat, "猫と犬の本。", book = 99)
        lookup(dog, "猫と犬の本。", book = 99)
        assertEquals(setOf(cat to "猫と犬。", dog to "猫と犬。"), dao.lookupsSharingASentence().map { it.wordId to it.sentence }.toSet())
    }

    @Test
    fun insertsAndQueriesBooksWordsDictionariesAndTerms() = runBlocking {
        val bookId = database.bookDao().insert(
            BookEntity(
                contentHash = "a".repeat(64),
                title = "吾輩は猫である",
                author = "夏目漱石",
                format = BookFormat.EPUB,
                fileName = "${"a".repeat(64)}.epub",
                addedAt = 1_000L,
            ),
        )
        val foundBook = database.bookDao().find(bookId)
        assertNotNull(foundBook)
        assertEquals("吾輩は猫である", foundBook!!.title)
        assertEquals(1, database.bookDao().observeAll().first().size)

        val wordId = database.wordDao().insert(
            WordEntity(
                expression = "猫",
                reading = "ねこ",
                gloss = "cat",
                lookupCount = 1,
                firstLookedUpAt = 2_000L,
                lastLookedUpAt = 2_000L,
                rankKey = 1.0,
                lastSentence = "吾輩は猫である。",
                lastSurfaceStart = 3,
                lastSurfaceEnd = 4,
            ),
        )
        val foundWord = database.wordDao().find("猫", "ねこ")
        assertNotNull(foundWord)
        assertEquals(wordId, foundWord!!.id)
        assertEquals("cat", foundWord.gloss)

        val dictId = database.dictionaryDao().insert(
            DictionaryEntity(
                title = "JMdict",
                revision = "1",
                formatVersion = 3,
                importedAt = 3_000L,
                status = DictionaryEntity.Status.READY,
                termCount = 1,
            ),
        )
        database.termDao().insertAll(
            listOf(
                TermEntity(
                    dictionaryId = dictId,
                    expression = "食べる",
                    reading = "たべる",
                    definitionTags = "v1",
                    rules = "v1",
                    score = 10.0,
                    glossary = Glossary.plain("""["to eat"]"""),
                    sequence = 1L,
                    termTags = null,
                ),
            ),
        )
        val terms = database.termDao().findByExpressionOrReading(listOf("食べる"))
        assertEquals(1, terms.size)
        assertEquals("たべる", terms.single().reading)
    }

    @Test
    fun glossIndexBuildsSearchesAndDropsStaleFts4Tables() = runBlocking {
        val dictId = database.dictionaryDao().insert(
            DictionaryEntity(
                title = "TestDict",
                revision = "1",
                formatVersion = 3,
                importedAt = 1_000L,
                status = DictionaryEntity.Status.READY,
                termCount = 2,
            ),
        )
        database.termDao().insertAll(
            listOf(
                TermEntity(
                    dictionaryId = dictId,
                    expression = "食べる",
                    reading = "たべる",
                    definitionTags = null,
                    rules = "v1",
                    score = 10.0,
                    glossary = Glossary.plain("""["to eat","to consume"]"""),
                    sequence = 1L,
                    termTags = null,
                ),
                TermEntity(
                    dictionaryId = dictId,
                    expression = "飲む",
                    reading = "のむ",
                    definitionTags = null,
                    rules = "v5",
                    score = 9.0,
                    glossary = Glossary.plain("""["to drink"]"""),
                    sequence = 2L,
                    termTags = null,
                ),
            ),
        )
        val eatTerm = database.termDao().allForDictionary(dictId).first { it.expression == "食べる" }

        val glossIndex = GlossIndex(database)
        assertTrue(glossIndex.indexed(listOf(dictId)).isEmpty())

        glossIndex.sync()
        assertEquals(listOf(dictId), glossIndex.indexed(listOf(dictId)))
        assertEquals(listOf(eatTerm.id), glossIndex.search("eat", listOf(dictId), 10))
        assertTrue(glossIndex.search("sleep", listOf(dictId), 10).isEmpty())

        database.dictionaryDao().delete(dictId)
        glossIndex.sync()
        assertTrue(glossIndex.indexed(listOf(dictId)).isEmpty())
    }

    @Test
    fun importGeneratedEpubPreservesSourceHashAndDeduplicates() = runBlocking {
        val booksDir = temp.newFolder("books")
        val coversDir = temp.newFolder("covers")
        val importer = BookImporter(database.bookDao(), booksDir, coversDir, now = { 42_000L })
        val generatedEpub = createTestEpub(
            File(temp.root, "ocr-output.epub"),
            title = "走れメロス",
            author = "太宰治",
            coverBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
        )
        val pdfSourceHash = "b".repeat(64)

        val first = importer.importGeneratedEpub(generatedEpub, pdfSourceHash, "scan.pdf")
        assertTrue("Expected Added, got $first", first is BookImporter.Result.Added)
        val added = (first as BookImporter.Result.Added).book
        assertEquals(pdfSourceHash, added.contentHash)
        assertEquals("走れメロス", added.title)
        assertEquals("太宰治", added.author)
        assertEquals(BookFormat.EPUB, added.format)
        assertEquals("$pdfSourceHash.epub", added.fileName)
        assertTrue(File(booksDir, "$pdfSourceHash.epub").isFile)
        assertNotNull(added.coverFileName)
        assertTrue(File(coversDir, added.coverFileName!!).isFile)

        // Re-importing a different generated EPUB with the same sourceHash deduplicates immediately.
        val secondEpub = createTestEpub(
            File(temp.root, "ocr-output-2.epub"),
            title = "別のタイトル",
            author = null,
            coverBytes = null,
        )
        val second = importer.importGeneratedEpub(secondEpub, pdfSourceHash, "scan.pdf")
        assertTrue("Expected AlreadyInLibrary, got $second", second is BookImporter.Result.AlreadyInLibrary)
        assertEquals(added.id, (second as BookImporter.Result.AlreadyInLibrary).book.id)
        assertEquals("走れメロス", database.bookDao().findByHash(pdfSourceHash)!!.title)
    }

    @Test
    fun duplicateFolderDetectsConstraintViolationCrossPlatform() = runBlocking {
        val folders = Folders(database.folderDao(), now = { 1_000L })
        val created = folders.create("Novels")
        assertTrue(created is FolderResult.Done)
        assertEquals(FolderResult.Duplicate, folders.create("novels"))
    }

    private fun createTestEpub(
        target: File,
        title: String,
        author: String?,
        coverBytes: ByteArray?,
    ): File {
        val coverManifest = if (coverBytes != null) {
            """<item id="cover" href="cover.png" media-type="image/png" properties="cover-image"/>"""
        } else {
            ""
        }
        val creator = if (author != null) "<dc:creator>$author</dc:creator>" else ""
        val opf = """
            <?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                <dc:title>$title</dc:title>
                $creator
              </metadata>
              <manifest>
                <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                $coverManifest
              </manifest>
              <spine><itemref idref="ch1"/></spine>
            </package>
        """.trimIndent()
        val container = """
            <?xml version="1.0" encoding="UTF-8"?>
            <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
              <rootfiles>
                <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
              </rootfiles>
            </container>
        """.trimIndent()
        val chapter = """<html xmlns="http://www.w3.org/1999/xhtml"><body><p>本文</p></body></html>"""

        ZipOutputStream(target.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(container.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zip.write(opf.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zip.write(chapter.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            if (coverBytes != null) {
                zip.putNextEntry(ZipEntry("OEBPS/cover.png"))
                zip.write(coverBytes)
                zip.closeEntry()
            }
        }
        return target
    }
}
