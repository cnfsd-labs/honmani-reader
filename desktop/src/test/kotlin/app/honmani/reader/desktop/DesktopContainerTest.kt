package app.honmani.reader.desktop

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopContainerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    /** The window waits five seconds at most; without WebView2 no reader page ever answers. */
    @Test
    fun theBackupOnExitIsWrittenWithoutAReaderPage() {
        val container = DesktopContainer(tempFolder.root)
        try {
            container.autoBackup.answered()
            val finished = runBlocking { withTimeoutOrNull(5_000) { container.finishBeforeExit() } }
            assertNotNull("took longer than the window waits", finished)
            assertTrue(container.autoBackup.file.isFile)
        } finally {
            container.close()
        }
    }
}
