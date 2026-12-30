package app.honmani.reader.desktop.smoke

import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.desktop.DesktopContainer
import app.honmani.reader.desktop.DesktopWindowState
import app.honmani.reader.desktop.FileList
import app.honmani.reader.desktop.SavedWindowBounds
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.dnd.DnDConstants
import java.awt.dnd.DragSource
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.JWindow
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Drives the built app on a real Windows desktop as a reader would: opens a book from the library,
 * looks a word up, turns pages, closes the window, starts again. Not a unit test: `:desktop:smokeTest`
 * runs it against `createDistributable`'s output, only in CI.
 *
 * The app itself is the shipped one without any hook. Its data folder follows `LOCALAPPDATA`, and
 * WebView2 reads its debugging port from Microsoft's own policy key: the environment variable for it is
 * ignored in a program that runs as administrator, as everything does on the build machine.
 */
fun main(args: Array<String>) {
    val smoke = WindowsSmokeTest(exe = File(args[0]), out = File(args[1]))
    val passed = smoke.run()
    // Not returning: AWT and the HTTP client keep threads.
    exitProcess(if (passed) 0 else 1)
}

private class WindowsSmokeTest(private val exe: File, private val out: File) {
    private val localAppData = File(out, "localappdata")
    private val dataDir = File(localAppData, "Honmani")
    private val robot = Robot().apply { autoDelay = 40 }
    private var app: Process? = null
    private var shots = 0

    fun run(): Boolean {
        out.deleteRecursively()
        out.mkdirs()
        return try {
            step("prepare a library") { seed() }
            step("open the page's debugging port") { allowDebugging() }
            firstStart()
            step("check what was saved") { checkSaved() }
            secondStart()
            println("SMOKE TEST PASSED")
            true
        } catch (e: Throwable) {
            screenshot("failure")
            println("open pages: ${ReaderPage.openPages(DEBUG_PORT)}")
            saveThreads()
            println("SMOKE TEST FAILED: ${e.message}")
            e.printStackTrace(System.out)
            false
        } finally {
            app?.let { process ->
                process.descendants().forEach { it.destroyForcibly() }
                process.destroyForcibly()
            }
            File(out, "app.log").takeIf { it.isFile }?.let { println("--- app.log\n${it.readText().takeLast(20_000)}") }
        }
    }

    private fun firstStart() {
        val page = start("1")
        openBook(page)
        step("look a word up") {
            page.click(waitFor("the text of the book", 30) { page.rectOf("猫") })
            // The answer comes from the app: only a word its dictionary knows is marked.
            waitFor("the word marked in the page", 20) { page.isMarked().takeIf { it } }
            Thread.sleep(500)
            screenshot("lookup")
        }
        step("close the lookup with the Escape key") {
            press(KeyEvent.VK_ESCAPE)
            waitFor("the mark gone", 10) { (!page.isMarked()).takeIf { it } }
            check(page.path().startsWith("/b")) { "Escape closed the book, not only the lookup" }
        }
        step("turn pages by key and wheel after a lookup, without a click first") {
            Thread.sleep(1_500)
            val first = page.position()
            press(KeyEvent.VK_PAGE_DOWN)
            val second = waitFor("the next page", 5) { page.position().takeIf { it != first } }
            press(KeyEvent.VK_PAGE_UP)
            waitFor("the page before", 5) { page.position().takeIf { it == first } }
            robot.mouseMove(PAGE_X, PAGE_Y)
            for ((notch, there) in listOf(1 to second, -1 to first)) {
                robot.mouseWheel(notch)
                Thread.sleep(1_500)
                check(page.position() == there) { "One notch of the wheel led to ${page.position()}, not to $there" }
            }
        }
        step("highlight text selected with the mouse") {
            // A slow machine may lose the drag: nothing is selected then, and Escape would rightly close the book.
            waitFor("the text highlighted", 45) {
                page.rectOf("名前")?.let { from -> page.rectOf("無い")?.let { to -> page.drag(from, to) } }
                Thread.sleep(1_500)
                screenshot("selection")
                click(COLOUR_X, COLOUR_Y)
                Thread.sleep(2_000)
                page.isHighlighted().takeIf { it }
            }
            screenshot("highlighted")
            press(KeyEvent.VK_ESCAPE)
            Thread.sleep(700)
            check(page.path().startsWith("/b")) { "Escape closed the book, not only the lookup" }
        }
        step("enlarge a picture") {
            page.click(waitFor("the picture", 10) { page.picture() })
            Thread.sleep(1_500)
            screenshot("picture")
            press(KeyEvent.VK_ESCAPE)
            Thread.sleep(700)
            screenshot("picture-closed")
            check(page.path().startsWith("/b")) { "Escape closed the book, not only the picture" }
        }
        step("turn pages") {
            val before = page.position()
            repeat(3) {
                press(KeyEvent.VK_PAGE_DOWN)
                Thread.sleep(700)
            }
            waitFor("another page", 10) { page.position().takeIf { it != before } }
            Thread.sleep(1_500)
            screenshot("turned")
        }
        step("add a bookmark and jump to it") {
            val here = page.position()
            click(BOOKMARKS_X, BAR_Y)
            Thread.sleep(2_000)
            screenshot("bookmarks")
            click(ADD_BOOKMARK_X, BAR_Y)
            Thread.sleep(1_000)
            screenshot("bookmark-added")
            click(BOOK_X, FIRST_BOOKMARK_Y)
            Thread.sleep(3_000)
            waitFor("the text of the book", 30) { page.rectOf("猫") }
            screenshot("jumped")
            check(page.position() == here) { "The bookmark of this page led from $here to ${page.position()}" }
        }
        close(page)
    }

    private fun checkSaved() = withData { container ->
        val words = container.database.wordDao().observeAll().first()
        check(words.any { it.expression == "猫" }) { "The looked-up word was not saved: ${words.map(WordEntity::expression)}" }
        val book = container.bookDao.observeAll().first().single()
        check(book.ttuId != null) { "The book has no id in the reader" }
        val highlights = container.highlightDao.observe(book.contentHash).first()
        check(highlights.size == 1) { "The highlight was not saved: $highlights" }
        val bookmarks = container.bookmarkDao.observe(book.contentHash).first()
        check(bookmarks.size == 1 && bookmarks[0].characters > 0) { "The bookmark was not saved: $bookmarks" }
        check(book.characters > 0) { "The reading position was not saved: $book" }
    }

    private fun secondStart() {
        val page = start("2")
        step("show the reader's settings") {
            click(RAIL_X, SETTINGS_Y)
            Thread.sleep(1_000)
            screenshot("settings")
            click(BOOK_X, READING_Y)
            Thread.sleep(1_000)
            click(BOOK_X, READER_SETTINGS_Y)
            Thread.sleep(3_000)
            screenshot("reader-settings")
            repeat(3) {
                press(KeyEvent.VK_ESCAPE)
                Thread.sleep(500)
            }
            click(RAIL_X, LIBRARY_Y)
            Thread.sleep(1_000)
        }
        openBook(page)
        step("continue where the book was closed") {
            val position = waitFor("a later page than the first", 30) { page.position().takeIf { it > 0 } }
            println("position $position")
            screenshot("reopened")
        }
        step("drop a file on the library") {
            press(KeyEvent.VK_ESCAPE)
            Thread.sleep(2_000)
            dropOnWindow(File(out, "dropped.txt").apply { writeText("吾輩は猫である。名前はまだ無い。") })
            Thread.sleep(5_000)
            screenshot("dropped")
        }
        close(page)
        withData { container ->
            val titles = container.bookDao.observeAll().first().map { it.title }
            check(titles.size == 2) { "The dropped file was not added: $titles" }
        }
    }

    /** Drags [file] from a small window of its own, as the Explorer would. */
    private fun dropOnWindow(file: File) {
        val y = Toolkit.getDefaultToolkit().screenSize.height - 90
        val source = JWindow().apply {
            isAlwaysOnTop = true
            setBounds(DROP_X, y, 60, 40)
            DragSource.getDefaultDragSource().createDefaultDragGestureRecognizer(contentPane, DnDConstants.ACTION_COPY) { gesture ->
                gesture.startDrag(null, FileList(listOf(file)))
            }
        }
        SwingUtilities.invokeAndWait { source.isVisible = true }
        try {
            Thread.sleep(500)
            robot.mouseMove(DROP_X + 30, y + 20)
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
            for (i in 1..20) robot.mouseMove(DROP_X + 30, y + 20 - (y + 20 - PAGE_Y) * i / 20)
            Thread.sleep(500)
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
            Thread.sleep(500)
        } finally {
            SwingUtilities.invokeAndWait { source.dispose() }
        }
    }

    // --- the app

    private fun start(name: String): ReaderPage {
        step("start $name") {
            // The packaged launcher has no console; the log goes to a file through java.util.logging.
            val logging = File(out, "logging.properties").apply {
                writeText(
                    """
                    handlers=java.util.logging.FileHandler
                    java.util.logging.FileHandler.pattern=${File(out, "app.log").path.replace('\\', '/')}
                    java.util.logging.FileHandler.append=true
                    java.util.logging.FileHandler.formatter=java.util.logging.SimpleFormatter
                    """.trimIndent(),
                )
            }
            app = ProcessBuilder(exe.path).directory(exe.parentFile).redirectErrorStream(true)
                .redirectOutput(File(out, "output-$name.txt"))
                .apply {
                    environment()["LOCALAPPDATA"] = localAppData.path
                    environment()["JAVA_TOOL_OPTIONS"] = "-Djava.util.logging.config.file=${logging.path}"
                }.start()
        }
        return step("wait for the reader page") {
            Thread.sleep(8_000)
            // The build machine's own console may lie over the app; the window's title bar stays free.
            click(TITLE_X, TITLE_Y)
            screenshot("started")
            val page = waitFor("the reader's page", 90) {
                check(app?.isAlive == true) { "The app ended by itself with ${app?.exitValue()}" }
                ReaderPage.find(DEBUG_PORT)
            }
            waitFor("the reader's book list", 30) { page.path().takeIf { it == "/manage" } }
            // Again: on a slow machine the window was not there yet the first time.
            // Beside the first click, or Windows may take the two for a double click.
            click(TITLE_X + 40, TITLE_Y)
            Thread.sleep(1_000)
            screenshot("library")
            page
        }
    }

    private fun openBook(page: ReaderPage) = step("open the book") {
        waitFor("the book open", 60) {
            if (page.path().startsWith("/b")) return@waitFor true
            click(TITLE_X, TITLE_Y)
            Thread.sleep(500)
            click(BOOK_X, BOOK_Y)
            // Opening takes a moment; a second click would land in the book.
            repeat(40) {
                if (page.path().startsWith("/b")) return@waitFor true
                Thread.sleep(250)
            }
            null
        }
        waitFor("the text of the book", 30) { page.rectOf("猫") }
        Thread.sleep(1_000)
        screenshot("book")
    }

    private fun close(page: ReaderPage) = step("close the window") {
        page.close()
        val process = app ?: return@step
        click(CLOSE_X, TITLE_Y)
        check(process.waitFor(20, TimeUnit.SECONDS)) { "The app was still running 20 s after closing its window" }
        check(process.exitValue() == 0) { "The app ended with ${process.exitValue()}" }
        app = null
    }

    // --- its data

    private fun seed() = withData { container ->
        val epub = SmokeBook.epub()
        val added = container.bookImporter.import(epub.inputStream(), "smoke.epub")
        check(added is BookImporter.Result.Added) { "Importing the sample book: $added" }
        val dictionary = File(out, "dictionary.zip").apply { writeBytes(SmokeBook.dictionary()) }
        container.dictionaryImporter.import(dictionary)
        DesktopWindowState(container.deviceStore).save(SavedWindowBounds(width = 1000, height = 700, x = 0, y = 0, maximized = false))
    }

    private fun <T> withData(block: suspend (DesktopContainer) -> T): T {
        val container = DesktopContainer(dataDir)
        return try {
            runBlocking { block(container) }
        } finally {
            container.close()
        }
    }

    // --- tools

    private fun click(x: Int, y: Int) {
        robot.mouseMove(x, y)
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
    }

    private fun press(key: Int) {
        robot.keyPress(key)
        robot.keyRelease(key)
    }

    private fun screenshot(name: String) {
        runCatching {
            val image = robot.createScreenCapture(Rectangle(Toolkit.getDefaultToolkit().screenSize))
            ImageIO.write(image, "png", File(out, "%02d-%s.png".format(++shots, name)))
        }.onFailure { println("No screenshot: $it") }
    }

    private fun allowDebugging() {
        check(System.getenv("CI") != null) { "Changes the registry: only for the build machine" }
        val key = """HKLM\Software\Policies\Microsoft\Edge\WebView2\AdditionalBrowserArguments"""
        val done = ProcessBuilder("reg", "add", key, "/v", exe.name, "/t", "REG_SZ", "/d", "--remote-debugging-port=$DEBUG_PORT", "/f")
            .inheritIO().start().waitFor()
        check(done == 0) { "reg add ended with $done" }
    }

    /** What the app is doing, for the case that it hangs. */
    private fun saveThreads() {
        val process = app?.takeIf { it.isAlive } ?: return
        val jcmd = File(System.getProperty("java.home"), "bin/jcmd.exe").path
        val pids = listOf(process.pid()) + process.descendants().map { it.pid() }.toList()
        val out = File(out, "threads.txt")
        for (pid in pids) {
            runCatching {
                ProcessBuilder(jcmd, "$pid", "Thread.print").redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(out)).start().waitFor(15, TimeUnit.SECONDS)
            }.onFailure { println("No threads of $pid: $it") }
        }
        val list = "Get-CimInstance Win32_Process | Where-Object Name -match 'Honmani|webview' | Format-List Name,ProcessId,CommandLine"
        ProcessBuilder("powershell", "-NoProfile", "-Command", list).redirectOutput(File(this.out, "processes.txt")).start().waitFor(20, TimeUnit.SECONDS)
    }

    private fun <T> step(name: String, block: () -> T): T {
        val started = System.nanoTime()
        println("- $name")
        return block().also { println("  done in ${(System.nanoTime() - started) / 1_000_000} ms") }
    }

    private fun <T : Any> waitFor(what: String, seconds: Int, poll: () -> T?): T {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds.toLong())
        while (System.nanoTime() < end) {
            poll()?.let { return it }
            Thread.sleep(250)
        }
        error("Waited $seconds s for $what")
    }

    private companion object {
        const val DEBUG_PORT = 9333

        const val TITLE_X = 300
        const val TITLE_Y = 15

        /** The window's X. */
        const val CLOSE_X = 968

        /** On the first book's cover in a window of 1000 x 700 at the screen's corner. */
        const val BOOK_X = 140
        const val BOOK_Y = 180

        /** In the middle of the window: on the book's page, or below the covers of the library. */
        const val PAGE_X = 450
        const val PAGE_Y = 420
        const val DROP_X = 450

        /** The first highlight colour in the lookup panel. */
        const val COLOUR_X = 729
        const val COLOUR_Y = 247

        /** The bar above an open book, and the page its bookmark button opens. */
        const val BAR_Y = 63
        const val BOOKMARKS_X = 916
        const val ADD_BOOKMARK_X = 910
        const val FIRST_BOOKMARK_Y = 180

        const val RAIL_X = 40
        const val LIBRARY_Y = 66
        const val SETTINGS_Y = 246
        const val READING_Y = 135
        const val READER_SETTINGS_Y = 125
    }
}
