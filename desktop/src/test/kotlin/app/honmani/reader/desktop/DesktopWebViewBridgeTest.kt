package app.honmani.reader.desktop

import app.honmani.reader.ui.reader.BridgeMessage
import app.honmani.reader.ui.reader.READER_ORIGIN
import app.honmani.reader.ui.reader.TtuLibrary
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopWebViewBridgeTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun dispatchesBridgeMessagesAndRoutesLibraryEventsToTtuLibrary() = runTest {
        val booksDir = tempFolder.newFolder("books")
        val fontsDir = tempFolder.newFolder("fonts")
        val server = DesktopAssetServer(
            booksDir = booksDir,
            fontsDir = fontsDir,
            resourceLoader = { path ->
                if (path == "assets/ttu/index.html") "<html></html>".toByteArray() else null
            },
        )
        val ttuLibrary = TtuLibrary()
        val received = mutableListOf<BridgeMessage>()
        val externalOpened = mutableListOf<String>()
        val bridge = DesktopWebViewBridge(
            assetServer = server,
            ttuLibrary = ttuLibrary,
            onBridgeMessage = { received += it },
            onOpenExternalUrl = { externalOpened += it },
        )

        // Asset request delegates cleanly
        assertEquals(200, bridge.onAssetRequest("$READER_ORIGIN/").status)
        assertEquals(403, bridge.onAssetRequest("https://tracker.example/x.js").status)

        // Tap lookup round-trip
        val lookupJson = """{"type":"lookup","text":"食べる","sentence":"リンゴを食べる。","sentenceOffset":4,"tap":1}"""
        val parsedLookup = bridge.onWebMessage(lookupJson)
        assertTrue(parsedLookup is BridgeMessage.Lookup)
        assertEquals("食べる", (parsedLookup as BridgeMessage.Lookup).tap.text)

        // Desktop keyboard shortcuts & dismiss
        assertEquals(BridgeMessage.Dismiss, bridge.onWebMessage("""{"type":"dismiss"}"""))
        assertEquals(BridgeMessage.Escape, bridge.onWebMessage("""{"type":"reader.escape"}"""))
        assertEquals(BridgeMessage.Search, bridge.onWebMessage("""{"type":"reader.search"}"""))

        // Malformed JSON ignored safely
        assertNull(bridge.onWebMessage("{not-json"))
        assertNull(bridge.onWebMessage("""{"type":"unknown.message"}"""))

        // Library finished event flows into TtuLibrary
        val finishedDeferred = async(start = CoroutineStart.UNDISPATCHED) { ttuLibrary.finished.first() }
        val libMsg = bridge.onWebMessage("""{"type":"library.finished","id":42}""")
        assertNotNull(libMsg)
        assertEquals(42L, finishedDeferred.await())
        assertEquals(5, received.size)
        assertTrue(externalOpened.isEmpty())
    }

    @Test
    fun navigationPolicyAllowsOriginOpensUserHttpExternallyAndBlocksDangerousSchemes() {
        val server = DesktopAssetServer(
            booksDir = tempFolder.newFolder("nav-books"),
            fontsDir = tempFolder.newFolder("nav-fonts"),
            resourceLoader = { null },
        )
        val externalOpened = mutableListOf<String>()
        val bridge = DesktopWebViewBridge(
            assetServer = server,
            ttuLibrary = TtuLibrary(),
            onBridgeMessage = {},
            onOpenExternalUrl = { externalOpened += it },
        )

        // Reader origin loads in WebView
        assertTrue(bridge.shouldLoadNavigation("$READER_ORIGIN/b?id=7", isUserInitiated = false))
        assertTrue(bridge.shouldLoadNavigation("$READER_ORIGIN/manage", isUserInitiated = true))
        assertTrue(externalOpened.isEmpty())

        // User-initiated http/https opens externally
        assertFalse(bridge.shouldLoadNavigation("https://jisho.org/search/猫", isUserInitiated = true))
        assertFalse(bridge.shouldLoadNavigation("http://example.com/page", isUserInitiated = true))
        assertEquals(
            listOf("https://jisho.org/search/猫", "http://example.com/page"),
            externalOpened,
        )

        // Non-user-initiated external redirect is blocked without opening browser
        externalOpened.clear()
        assertFalse(bridge.shouldLoadNavigation("https://evil.example/exfil", isUserInitiated = false))
        assertTrue(externalOpened.isEmpty())

        // Dangerous schemes are always blocked, even when user-initiated
        val blocked = listOf(
            "javascript:alert(1)",
            "file:///C:/Windows/win.ini",
            "data:text/html,<script>alert(1)</script>",
            "ms-edge:https://example.com",
            "vbscript:msgbox(1)",
        )
        for (url in blocked) {
            assertFalse("Should block $url", bridge.shouldLoadNavigation(url, isUserInitiated = true))
        }
        assertTrue("No dangerous scheme should open externally", externalOpened.isEmpty())
    }
}
