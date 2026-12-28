package app.honmani.reader.data.library

import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleBookTest {
    private val dir = File("../shared/assets/samples")

    @Test
    fun everySampleIsInTheAssetsAndEveryAssetIsOffered() {
        assertEquals(SampleBook.entries.map { it.fileName }.toSet(), dir.list().orEmpty().toSet())
    }

    /**
     * A book is known by its file's hash: another file of a released sample, even with only a new cover, is another
     * book, and the reader's place, highlights and backup no longer find it. A new edition needs a new file name.
     */
    @Test
    fun releasedSamplesNeverChange() {
        val released = mapOf(
            "bocchan.epub" to "8912844e23dd5c2998a39b93d76d372b76b8e74d14dca6e89ca83dd2cb981943",
            "ginga.epub" to "e382cd9966365340c2cbbd184df5fb224b68a34eb7afbaa5aa27a141ec5e0250",
            "gon.epub" to "77e8f47be27060a82dd65c85659e2bc1198e6970292f2f11cdd8cbdc438003ec",
            "kokoro.epub" to "6402a3a86abb3c8bfe788d6bac263dfbdd2621ac354e1c3a37594c4b4bd8b7e6",
            "kumo.epub" to "6a6b43ed233fe9f84c79eb8f6b6c60b4e2d5a1f3240edd9cea2aec012246399c",
            "kyonen.epub" to "5f3ff8297be1fde4249440f3c7ed73372701eab0b5e35d663fac6e52761ee91a",
            "neko.epub" to "550d9b1414d861040a8c1745813f1411c107658f564d0663505945f240502d74",
            "rasho.epub" to "955c76ac4e674127698be888ce552de891f8f0cb304e99f9ae8044e343d69e18",
            "ryori.epub" to "e8f949e241a90579f04b6770699efee05932ab4bdf25a5d442c6773f7e6210c2",
            "tebukuro.epub" to "3539f45cb979c3f604ac89becd2a1533d77b00df504be6babe831e8587b326c2",
        )
        for ((name, hash) in released) {
            val digest = MessageDigest.getInstance("SHA-256").digest(File(dir, name).readBytes())
            assertEquals(name, hash, digest.joinToString("") { "%02x".format(it) })
        }
    }

    @Test
    fun everySampleKeepsAozoraBunkosCredits() {
        for (sample in SampleBook.entries) {
            val text = ZipFile(File(dir, sample.fileName)).use { zip ->
                zip.entries().asSequence().filter { it.name.endsWith(".xhtml") }
                    .joinToString("") { zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) }
            }
            // The source edition and the volunteers who typed and proofread it, as Aozora asks.
            for (credit in listOf("底本：", "入力：", "校正：", "青空文庫")) {
                assertTrue("${sample.fileName} lacks $credit", credit in text)
            }
            assertTrue("${sample.fileName} has an unknown character", "〓" !in text)
            assertTrue("${sample.fileName} is not ${sample.title}", "<dc:title>${sample.title}</dc:title>" in
                ZipFile(File(dir, sample.fileName)).use { it.getInputStream(it.getEntry("OEBPS/content.opf")).readBytes().toString(Charsets.UTF_8) })
        }
    }
}
