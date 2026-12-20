package app.honmani.reader.data

import app.honmani.reader.data.backup.BackupCodec
import app.honmani.reader.data.backup.BackupFile
import app.honmani.reader.data.backup.BackupWord
import app.honmani.reader.data.backup.FileFolderTarget
import app.honmani.reader.data.backup.SyncFolder
import app.honmani.reader.data.backup.SyncFolderState
import app.honmani.reader.data.backup.SyncIdentity
import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.platform.FileKeyValueStore
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileFolderTargetSyncTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun syncFolderRoundTripsBetweenTwoDevicesAndReplacesAtomically() = runBlocking {
        val syncDir = temp.newFolder("sync")
        val target = FileFolderTarget(syncDir)
        var clock = 10_000L

        val deviceAStore = FileKeyValueStore(File(temp.root, "device-a.json"))
        val deviceBStore = FileKeyValueStore(File(temp.root, "device-b.json"))
        val mergedOnA = mutableListOf<BackupFile>()
        val mergedOnB = mutableListOf<BackupFile>()

        var wordsA = listOf(word("猫", "ねこ", "cat", at = 1_000L))
        var wordsB = listOf(word("犬", "いぬ", "dog", at = 2_000L))

        fun syncFile(identity: SyncIdentity, words: List<BackupWord>) = BackupFile(
            exportedAt = clock,
            words = words,
            syncFormat = SyncFolder.FORMAT,
            installationId = identity.deviceId,
            deviceId = identity.deviceId,
            deviceName = identity.deviceName,
        )

        val syncA = SyncFolder(
            device = deviceAStore,
            target = target,
            installationId = { "devA" },
            deviceName = "Desktop A",
            export = { syncFile(it, wordsA) },
            merge = { mergedOnA += it },
            pruneTombstones = {},
            now = { clock },
        )
        val syncB = SyncFolder(
            device = deviceBStore,
            target = target,
            installationId = { "devB" },
            deviceName = "Phone B",
            export = { syncFile(it, wordsB) },
            merge = { mergedOnB += it },
            pruneTombstones = {},
            now = { clock },
        )

        assertTrue(syncA.choose(syncDir.absolutePath))
        assertTrue(syncB.choose(syncDir.absolutePath))

        // Leave a stale .part.zip behind before A writes, verifying atomic replace cleans it up.
        val staleTemp = File(syncDir, SyncFolder.tempName("devA")).apply { writeText("stale") }
        assertTrue(staleTemp.isFile)

        syncA.write()
        val fileA = File(syncDir, SyncFolder.fileName("devA"))
        assertTrue(fileA.isFile)
        assertFalse("Leftover temp file should be cleaned up", staleTemp.exists())
        val readA = fileA.inputStream().use { BackupCodec.read(it) }
        assertEquals("devA", readA.deviceId)
        assertEquals(listOf("猫"), readA.words.map { it.expression })

        // Device B writes its sync zip and merges A's zip.
        clock += 5_000L
        syncB.sync()
        val fileB = File(syncDir, SyncFolder.fileName("devB"))
        assertTrue(fileB.isFile)
        assertEquals(1, mergedOnB.size)
        assertEquals(listOf("猫"), mergedOnB.single().words.map { it.expression })

        // Device A syncs and merges B's zip, then updates its own zip.
        clock += 5_000L
        wordsA = wordsA + word("鳥", "とり", "bird", at = 3_000L)
        syncA.sync()
        assertEquals(1, mergedOnA.size)
        assertEquals(listOf("犬"), mergedOnA.single().words.map { it.expression })
        val stateA = syncA.state.value
        assertTrue(stateA is SyncFolderState.On)
        assertEquals(listOf("Phone B"), (stateA as SyncFolderState.On).syncedWith)
        assertEquals(listOf("猫", "鳥"), fileA.inputStream().use { BackupCodec.read(it) }.words.map { it.expression })
    }

    @Test
    fun rejectsPathTraversalAndEscapingSymlinks() {
        val root = temp.newFolder("sandbox")
        val outside = File(temp.root, "outside.txt").apply { writeText("secret") }
        val target = FileFolderTarget(root)
        val folder = root.absolutePath

        assertThrowsIo { target.grant(temp.root.absolutePath) }
        assertThrowsIo { target.grant(File(root, "..").absolutePath) }
        assertThrowsIo { target.find(folder, "../outside.txt") }
        assertThrowsIo { target.find(folder, "sub/file.zip") }
        assertThrowsIo { target.create(folder, "../evil.zip") }
        assertThrowsIo { target.create(folder, "sub\\evil.zip") }
        assertThrowsIo { target.open(outside.absolutePath) }
        assertThrowsIo { target.read(outside.absolutePath) }
        assertThrowsIo { target.delete(outside.absolutePath) }
        assertThrowsIo { target.delete(folder) }

        val created = target.create(folder, "legit.zip")
        assertThrowsIo { target.rename(created, "../escaped.zip") }
        assertTrue(outside.isFile)

        // Symlink inside root pointing outside must be rejected on read/list.
        val link = File(root, "escape.zip").toPath()
        val symlinkCreated = runCatching { Files.createSymbolicLink(link, outside.toPath()) }.isSuccess
        if (symlinkCreated) {
            assertThrowsIo { target.read(link.toString()) }
            assertFalse(target.list(folder).any { it.name == "escape.zip" })
        }
    }

    @Test
    fun fileDocumentTreeListsReadsCreatesDeletesAndBlocksTraversal() {
        val root = temp.newFolder("library-tree")
        val sub = File(root, "sub").apply { mkdirs() }
        val book = File(sub, "book.epub").apply { writeText("epub-bytes") }
        val tree = FileDocumentTree(root)

        val rootEntries = tree.children(tree.rootId)
        assertNotNull(rootEntries)
        assertEquals(listOf("sub"), rootEntries!!.map { it.name })
        assertTrue(rootEntries.single().isFolder)

        val subEntries = tree.children("sub")
        assertNotNull(subEntries)
        assertEquals(listOf("book.epub"), subEntries!!.map { it.name })
        assertEquals("epub-bytes", tree.open("sub/book.epub")!!.use { it.readBytes().toString(Charsets.UTF_8) })
        assertEquals(book.absolutePath, tree.handleOf("sub/book.epub"))

        val created = tree.createFile(tree.rootId, "application/epub+zip", "exported.epub")
        assertNotNull(created)
        assertTrue(File(created!!).isFile)
        tree.delete(created)
        assertFalse(File(created).exists())

        // Traversal attempts return null or do nothing.
        assertNull(tree.children(".."))
        assertNull(tree.open("../outside.txt"))
        assertNull(tree.createFile(tree.rootId, "text/plain", "../escape.txt"))
        val outside = File(temp.root, "keep-me.txt").apply { writeText("keep") }
        tree.delete(outside.absolutePath)
        assertTrue(outside.isFile)
    }

    private fun word(expression: String, reading: String, gloss: String, at: Long) = BackupWord(
        expression = expression,
        reading = reading,
        gloss = gloss,
        status = "LEARNING",
        lookupCount = 1,
        firstLookedUpAt = at,
        lastLookedUpAt = at,
        rankKey = 1.0,
        lastSentence = "",
        lastSurfaceStart = 0,
        lastSurfaceEnd = 0,
        updatedAt = at,
    )

    private fun assertThrowsIo(block: () -> Unit) {
        try {
            block()
            fail("Expected IOException")
        } catch (_: IOException) {
            // Expected.
        }
    }
}
