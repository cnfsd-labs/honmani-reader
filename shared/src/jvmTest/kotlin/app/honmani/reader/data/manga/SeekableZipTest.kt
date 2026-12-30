package app.honmani.reader.data.manga

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SeekableZipTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val packed = ByteArray(50_000) { (it / 7).toByte() }
    private val stored = ByteArray(3_000) { (it * 31).toByte() }

    private fun archive(comment: String = ""): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.setComment(comment)
            zip.putNextEntry(ZipEntry("第1話/"))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("第1話/10.png"))
            zip.write(packed)
            zip.closeEntry()
            zip.putNextEntry(
                ZipEntry("第1話/2.png").apply {
                    method = ZipEntry.STORED
                    size = stored.size.toLong()
                    crc = CRC32().apply { update(stored) }.value
                },
            )
            zip.write(stored)
            zip.closeEntry()
        }
    }

    private fun channel(file: File) = FileChannel.open(file.toPath(), StandardOpenOption.READ)

    @Test
    fun readsPackedAndStoredFilesInAnyOrder() {
        SeekableZip(channel(archive("a comment after the table")), maxEntries = 10).use { zip ->
            assertEquals(listOf("第1話/10.png", "第1話/2.png"), zip.names.toList())
            assertArrayEquals(stored, zip.open("第1話/2.png")!!.use { it.readBytes() })
            assertArrayEquals(packed, zip.open("第1話/10.png")!!.use { it.readBytes() })
            assertNull(zip.open("missing.png"))
        }
    }

    /** As Japanese Windows packs them: Shift_JIS, without a word about it. */
    @Test
    fun namesInShiftJisAreRead_eachForItself() {
        val file = File(folder.root, "sjis.cbz")
        ZipOutputStream(file.outputStream(), charset("windows-31j")).use { zip ->
            listOf("表紙あ.png" to packed, "表紙い.png" to stored).forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        SeekableZip(channel(file), maxEntries = 10).use { zip ->
            assertEquals(2, zip.names.size)
            assertArrayEquals(stored, zip.open(zip.names.last())!!.use { it.readBytes() })
        }
        MangaArchive.openArchive(file).use { archive ->
            assertEquals(2, archive.pageCount)
            assertArrayEquals(packed, archive.readPageBytes(0))
            assertArrayEquals(stored, archive.readPageBytes(1))
        }
        MangaArchive.openArchive(openStream = { file.inputStream() }).use { archive ->
            assertEquals(2, archive.pageCount)
            assertArrayEquals(stored, archive.readPageBytes(1))
        }
    }

    @Test
    fun refusesWhatIsNotAZipFile() {
        val file = folder.newFile().apply { writeBytes(ByteArray(500)) }
        assertThrows(IOException::class.java) { SeekableZip(channel(file), maxEntries = 10) }
        assertThrows(IllegalArgumentException::class.java) { SeekableZip(channel(archive()), maxEntries = 1) }
    }

    @Test
    fun aChapterIsReadWithoutStreamingItAndStreamsWhenItCannotSeek() {
        val file = archive()
        MangaArchive.openArchive(openStream = { error("streamed") }, openChannel = { channel(file) }).use { chapter ->
            assertEquals(listOf("第1話/2.png", "第1話/10.png"), chapter.pages.map { it.name })
            assertArrayEquals(packed, chapter.readPageBytes(1))
        }
        val broken = folder.newFile().apply { writeBytes(ByteArray(500)) }
        MangaArchive.openArchive(
            openStream = { ByteArrayInputStream(file.readBytes()) },
            openChannel = { channel(broken) },
        ).use { chapter -> assertArrayEquals(stored, chapter.readPageBytes(0)) }
    }
}
