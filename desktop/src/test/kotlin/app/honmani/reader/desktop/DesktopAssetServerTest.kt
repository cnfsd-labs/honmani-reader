package app.honmani.reader.desktop

import app.honmani.reader.data.fonts.FontCatalog
import app.honmani.reader.ui.reader.READER_ORIGIN
import app.honmani.reader.ui.reader.ReaderPolicy
import app.honmani.reader.ui.reader.TtuLibrary
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopAssetServerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val sampleHtml = """
        <!doctype html>
        <html>
          <head><script>console.log('boot');</script></head>
          <body><div class="book-content">日本語</div></body>
        </html>
    """.trimIndent()

    private val sampleJs = "export const ok = true;"

    private fun createServer(
        booksDir: File = tempFolder.newFolder("books"),
        fontsDir: File = tempFolder.newFolder("fonts"),
    ): DesktopAssetServer {
        val assets = mapOf(
            "assets/ttu/index.html" to sampleHtml.toByteArray(Charsets.UTF_8),
            "assets/ttu/manage.html" to sampleHtml.toByteArray(Charsets.UTF_8),
            "assets/ttu/app.js" to sampleJs.toByteArray(Charsets.UTF_8),
        )
        return DesktopAssetServer(
            booksDir = booksDir,
            fontsDir = fontsDir,
            resourceLoader = { path -> assets[path] },
        )
    }

    @Test
    fun servesHtmlWithReaderPolicyCsp() {
        val server = createServer()

        val response = server.handleRequest("$READER_ORIGIN/manage")

        assertEquals(200, response.status)
        assertTrue(response.mimeType.startsWith("text/html"))
        assertEquals(ReaderPolicy.contentSecurityPolicy(sampleHtml), response.cspHeader)
        assertEquals(sampleHtml, response.body.decodeToString())
    }

    @Test
    fun servesBundledScriptsWithoutCsp() {
        val server = createServer()

        val response = server.handleRequest("$READER_ORIGIN/app.js")

        assertEquals(200, response.status)
        assertEquals("text/javascript", response.mimeType)
        assertNull(response.cspHeader)
        assertEquals(sampleJs, response.body.decodeToString())
    }

    @Test
    fun servesCatalogFontFromFontsDir() {
        val fontsDir = tempFolder.newFolder("fonts-serve")
        val font = FontCatalog.fonts.first()
        val fontBytes = byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x42)
        File(fontsDir, font.fileName).writeBytes(fontBytes)
        val server = createServer(fontsDir = fontsDir)

        val response = server.handleRequest("$READER_ORIGIN${TtuLibrary.FONT_FILES_PATH}${font.fileName}")

        assertEquals(200, response.status)
        assertEquals("font/ttf", response.mimeType)
        assertNull(response.cspHeader)
        assertArrayEquals(fontBytes, response.body)
    }

    @Test
    fun rejectsUnknownFontName() {
        val fontsDir = tempFolder.newFolder("fonts-unknown")
        File(fontsDir, "evil.ttf").writeBytes(byteArrayOf(1, 2, 3))
        val server = createServer(fontsDir = fontsDir)

        val response = server.handleRequest("$READER_ORIGIN${TtuLibrary.FONT_FILES_PATH}evil.ttf")

        assertEquals(404, response.status)
        assertEquals(0, response.body.size)
    }

    @Test
    fun servesHashedBookAndBlocksNonHashedNames() {
        val booksDir = tempFolder.newFolder("books-serve")
        val validName = "a".repeat(64) + ".epub"
        val bookBytes = "PK\u0003\u0004book".toByteArray()
        File(booksDir, validName).writeBytes(bookBytes)
        File(booksDir, "secret.epub").writeBytes("nope".toByteArray())
        val server = createServer(booksDir = booksDir)

        val ok = server.handleRequest("$READER_ORIGIN${TtuLibrary.BOOK_FILES_PATH}$validName")
        assertEquals(200, ok.status)
        assertEquals("application/octet-stream", ok.mimeType)
        assertArrayEquals(bookBytes, ok.body)

        val blocked = server.handleRequest("$READER_ORIGIN${TtuLibrary.BOOK_FILES_PATH}secret.epub")
        assertEquals(404, blocked.status)
    }

    @Test
    fun blocksPathTraversalAndUnknownPaths() {
        val server = createServer()

        val traversalUrls = listOf(
            "$READER_ORIGIN/../secret.txt",
            "$READER_ORIGIN/..%2fsecret.txt",
            "$READER_ORIGIN/%2e%2e/manage",
            "$READER_ORIGIN/honmani-fonts/..%5csecret.ttf",
            "$READER_ORIGIN/honmani-books/..%2f..%2fpasswd",
            "$READER_ORIGIN/app.js%00.html",
            "$READER_ORIGIN/does-not-exist",
        )
        for (url in traversalUrls) {
            val response = server.handleRequest(url)
            assertTrue("Expected 403 or 404 for $url, got ${response.status}", response.status == 403 || response.status == 404)
            assertEquals("Body should be empty for $url", 0, response.body.size)
        }
    }

    @Test
    fun blocksExternalOriginsWith403() {
        val server = createServer()

        val externalUrls = listOf(
            "https://example.com/manage",
            "http://appassets.androidplatform.net/manage",
            "https://appassets.androidplatform.net.evil.com/manage",
            "https://user@appassets.androidplatform.net/manage",
            "https://appassets.androidplatform.net:8443/manage",
            "file:///etc/passwd",
            "javascript:alert(1)",
        )
        for (url in externalUrls) {
            val response = server.handleRequest(url)
            assertEquals("Expected 403 for $url", 403, response.status)
            assertEquals(0, response.body.size)
        }
    }
}
