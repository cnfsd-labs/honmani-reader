package app.honmani.reader.desktop.smoke

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO

/** A small book of many pages and a dictionary with its one noun, both made here. */
internal object SmokeBook {
    private const val XHTML = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<html xmlns=\"http://www.w3.org/1999/xhtml\""

    fun epub(): ByteArray = zip(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to """<?xml version="1.0" encoding="UTF-8"?>
            <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>
            <rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""",
        "content.opf" to """<?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id" xml:lang="ja">
            <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">urn:uuid:3f1e1c4a-5c0e-4f6a-9d63-0a1b2c3d4e60</dc:identifier>
            <dc:title>ためしの本</dc:title><dc:language>ja</dc:language>
            <meta property="dcterms:modified">2026-01-01T00:00:00Z</meta></metadata>
            <manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
            <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
            <item id="picture" href="picture.png" media-type="image/png"/></manifest>
            <spine page-progression-direction="rtl"><itemref idref="ch1"/></spine></package>""",
        "nav.xhtml" to "$XHTML xmlns:epub=\"http://www.idpf.org/2007/ops\"><head><title>目次</title></head>" +
            "<body><nav epub:type=\"toc\"><ol><li><a href=\"ch1.xhtml\">一</a></li></ol></nav></body></html>",
        "ch1.xhtml" to "$XHTML xml:lang=\"ja\"><head><title>一</title></head><body>" +
            "<p>ここに犬がいる。</p><p><img src=\"picture.png\" alt=\"\"/></p>" +
            (1..200).joinToString("\n") { "<p>ここに猫がいる。名前はまだ無い。どこで生れたかとんと見当がつかぬ。これは第${it}段である。</p>" } +
            "</body></html>",
        "picture.png" to picture(),
    )

    private fun picture(): ByteArray {
        val image = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = Color(0x2E, 0x7D, 0x32)
            fillRect(0, 0, 120, 120)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    /** In Yomitan's format 3. */
    fun dictionary(): ByteArray = zip(
        "index.json" to """{"title":"Smoke test","revision":"1","format":3}""",
        "term_bank_1.json" to """[["猫","ねこ","n","",0,["cat"],1,""]]""",
    )

    private fun zip(vararg files: Pair<String, Any>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in files) {
                val bytes = content as? ByteArray ?: content.toString().toByteArray()
                val entry = ZipEntry(name)
                if (name == "mimetype") {
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.crc = CRC32().apply { update(bytes) }.value
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
