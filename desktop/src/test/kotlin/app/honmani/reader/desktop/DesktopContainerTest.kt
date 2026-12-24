package app.honmani.reader.desktop

import app.honmani.reader.data.backup.BackupCodec
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.ui.settings.BackupViewModel
import app.honmani.reader.ui.settings.LicenceText
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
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

    /** An open manga chapter holds its last minutes itself; the window goes after the database. */
    @Test
    fun whatAScreenStillHoldsIsSavedBeforeTheBackupOnExit() {
        val container = DesktopContainer(tempFolder.root)
        try {
            var saved = false
            container.unsavedReading += { saved = !container.autoBackup.file.isFile }
            container.autoBackup.answered()
            runBlocking { container.finishBeforeExit() }
            assertTrue(saved)
            assertTrue(container.autoBackup.file.isFile)
        } finally {
            container.close()
        }
    }

    /** What Settings → Backup does on the desktop: write where the reader picked, read it back, restore. */
    @Test
    fun aBackupSavedToAChosenFileCanBeRestoredInAnotherInstallation() = runBlocking {
        val chosen = File(tempFolder.newFolder("chosen"), "honmani-backup.zip")
        val old = DesktopContainer(tempFolder.newFolder("old"))
        try {
            old.wordRepository.record(LookedUpWord("猫", "ねこ", "cat", "猫", "吾輩は猫である。", 3))
            BackupViewModel.writeViaTemporaryFile(
                temporary = File(old.cacheDir, "backup-export.zip"),
                write = { BackupCodec.write(runBlocking { old.backup.export(null) }, it) },
                open = { old.openOutput(chosen.path)!! },
            )
        } finally {
            old.close()
        }

        val new = DesktopContainer(tempFolder.newFolder("new"))
        try {
            val backup = new.openPicked(chosen.path)!!.input.use { BackupCodec.read(it.buffered()) }
            assertEquals(1, new.backup.restore(backup).wordsAdded)
            assertNotNull(new.wordRepository.find("猫", "ねこ"))
        } finally {
            new.close()
        }
    }

    /** About Honmani reads the licences from the program itself. */
    @Test
    fun everyLicenceTextIsInTheProgram() {
        val container = DesktopContainer(tempFolder.root)
        try {
            for (licence in LicenceText.entries - LicenceText.TTU_LIBRARIES) {
                val text = container.openAsset(licence.asset)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                assertTrue("$licence", LicenceText.paragraphs(text).isNotEmpty())
            }
        } finally {
            container.close()
        }
    }
}
