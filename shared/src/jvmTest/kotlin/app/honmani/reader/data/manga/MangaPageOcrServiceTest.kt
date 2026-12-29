package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OcrThreads
import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.OnnxTensorValue
import app.honmani.reader.data.ocr.RgbImage
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaPageOcrServiceTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Bubbles are read side by side, slow ones too, and each keeps its own text and place. */
    @Test
    fun bubblesReadAtTheSameTimeKeepTheirOwnText() {
        // Three bubbles, told apart by their colour: 1, 2 and 3 from right to left.
        val page = RgbImage(1024, 1024, IntArray(1024 * 1024) { i -> listOf(3, 2, 1, 0)[i % 1024 / 300] * 0x010101 })
        val running = AtomicInteger()
        val most = AtomicInteger()
        val finder = session("images", "blk") {
            val boxes = FloatArray(3 * 7)
            listOf(100f, 400f, 700f).forEachIndexed { i, x ->
                floatArrayOf(x + 50f, 200f, 100f, 300f, 0.9f, 0.9f, 0.1f).copyInto(boxes, i * 7)
            }
            mapOf("blk" to OnnxTensorValue.FloatTensor(boxes, longArrayOf(1L, 3L, 7L)))
        }
        val reader = session("img", "ids", "order", "boxes") { inputs ->
            most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            val colour = (inputs.getValue("img") as OnnxTensorValue.FloatTensor).data[0].toLong()
            Thread.sleep(150 - colour * 40)
            running.decrementAndGet()
            mapOf(
                "ids" to OnnxTensorValue.LongTensor(longArrayOf(colour), longArrayOf(1L)),
                "order" to OnnxTensorValue.LongTensor(longArrayOf(0L), longArrayOf(1L)),
                // The left upper corner of the crop.
                "boxes" to OnnxTensorValue.FloatTensor(floatArrayOf(0f, 0f, 8f, 8f), longArrayOf(1L, 4L)),
            )
        }
        val opened = CopyOnWriteArraySet<Pair<String, Int>>()
        val threads = OcrThreads(cores = 8)
        val service = MangaPageOcrService(
            modelStore = MangaOcrModelStore(folder.root, specs = emptyList()),
            cache = MangaOcrCache(folder.root),
            sessionFactory = { file, count ->
                opened += file.name to count
                if (file.name == MangaOcrModelCatalog.DETECTOR.fileName) finder else reader
            },
            vocabProvider = { listOf("零", "一", "二", "三") },
            threads = threads,
        )

        val result = runBlocking { service.ocrPage("series", "1", 0, page) }

        assertEquals(listOf("一", "二", "三"), result.bubbles.map { it.text })
        assertTrue(result.bubbles.zipWithNext().all { (a, b) -> a.box.x > b.box.x })
        // Each character is where its bubble is on the page; the crop begins a little before the bubble.
        result.bubbles.forEach { bubble ->
            val place = bubble.boxesOf(0..0).single()
            assertTrue(place.x in bubble.box.x - 0.05f..bubble.box.x && place.y in bubble.box.y - 0.05f..bubble.box.y)
        }
        assertEquals(threads.bubblesAtOnce, most.get())
        assertEquals(
            setOf(MangaOcrModelCatalog.DETECTOR.fileName to 4, MangaOcrModelCatalog.RECOGNIZER.fileName to 2),
            opened,
        )
        service.close()
    }

    /** The finder is as unsure of a slanted sign as of nothing: only a tap on it is enough. */
    @Test
    fun aSignThePageWasReadWithout_isFoundByATapOnIt() {
        val page = RgbImage(1024, 1024, IntArray(1024 * 1024) { 0x010101 })
        val finder = session("images", "blk") {
            mapOf("blk" to OnnxTensorValue.FloatTensor(floatArrayOf(300f, 300f, 100f, 200f, 0.4f, 0.4f, 0.1f), longArrayOf(1L, 1L, 7L)))
        }
        val reader = session("img", "ids", "order", "boxes") {
            mapOf(
                "ids" to OnnxTensorValue.LongTensor(longArrayOf(1L), longArrayOf(1L)),
                "order" to OnnxTensorValue.LongTensor(longArrayOf(0L), longArrayOf(1L)),
                "boxes" to OnnxTensorValue.FloatTensor(floatArrayOf(0f, 0f, 8f, 8f), longArrayOf(1L, 4L)),
            )
        }
        val service = MangaPageOcrService(
            modelStore = MangaOcrModelStore(folder.root, specs = emptyList()),
            cache = MangaOcrCache(folder.root),
            sessionFactory = { file, _ -> if (file.name == MangaOcrModelCatalog.DETECTOR.fileName) finder else reader },
            vocabProvider = { listOf("零", "一") },
        )
        runBlocking {
            assertEquals(0, service.ocrPage("series", "1", 0, page).bubbles.size)
            assertEquals("一", service.readSpot(page, 0.3f, 0.3f)?.text)
            assertEquals(null, service.readSpot(page, 0.9f, 0.9f))
        }
        service.close()
    }

    /** Where the characters are is kept only since a later version: without it a tap means the first word. */
    @Test
    fun aPageReadByAnOlderVersionIsReadAgain() {
        val page = RgbImage(1024, 1024, IntArray(1024 * 1024))
        val cache = MangaOcrCache(folder.root)
        val nothing = session("images", "blk") {
            mapOf("blk" to OnnxTensorValue.FloatTensor(floatArrayOf(300f, 300f, 100f, 200f, 0.1f, 0.1f, 0.1f), longArrayOf(1L, 1L, 7L)))
        }
        val service = MangaPageOcrService(
            modelStore = MangaOcrModelStore(folder.root, specs = emptyList()),
            cache = cache,
            sessionFactory = { _, _ -> nothing },
            vocabProvider = { listOf("零", "一") },
        )
        fun kept(bubble: MangaBubble) = MangaPageOcr(0, 1024, 1024, listOf(bubble), MangaOcrSource.LOCAL_MANGA_OCR)
        val old = MangaBubble("a", MangaBox(0.1f, 0.1f, 0.2f, 0.2f), "一")
        fun read(bubble: MangaBubble): Int = runBlocking {
            cache.put("series", "1", kept(bubble))
            service.ocrPage("series", "1", 0, page).bubbles.size
        }
        assertEquals(0, read(old))
        assertEquals(1, read(old.copy(characters = listOf(1, 2, 3, 4))))
        assertEquals(1, read(old.copy(engine = MangaOcrSource.AI_VISION)))
        service.close()
    }

    @Test
    fun aCropHasAMarginButStaysOnThePage() {
        val page = RgbImage(100, 200, IntArray(20_000))
        val inside = page.cropAround(MangaBox(0.5f, 0.25f, 0.25f, 0.5f), 0.1f)
        assertEquals(31 to 106, inside.width to inside.height)
        val corner = page.cropAround(MangaBox(0f, 0.75f, 0.25f, 0.25f), 0.1f)
        assertEquals(28 to 53, corner.width to corner.height)
    }

    private fun session(
        input: String,
        vararg outputs: String,
        answer: (Map<String, OnnxTensorValue>) -> Map<String, OnnxTensorValue>,
    ) = object : OnnxSession {
        override val inputNames = listOf(input)
        override val outputNames = outputs.toList()
        override fun run(inputs: Map<String, OnnxTensorValue>) = answer(inputs)
        override fun close() = Unit
    }
}
