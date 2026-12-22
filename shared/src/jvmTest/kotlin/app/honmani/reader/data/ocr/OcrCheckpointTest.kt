package app.honmani.reader.data.ocr

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OcrCheckpointTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun checkpointRoundTripAndAtomicUpdate() {
        val workDir = folder.newFolder("work")
        val page0 = OcrPageResult(
            pageIndex = 0,
            pageWidth = 1000,
            pageHeight = 1400,
            lines = listOf(
                OcrLine("第一章", NdlLayoutClass.LINE_TITLE.classIndex, 800, 100, 860, 400, 0.95f),
                OcrLine("吾輩は猫である。", NdlLayoutClass.LINE_MAIN.classIndex, 700, 100, 740, 800, 0.91f),
            ),
            rubyBoxes = listOf(
                OcrLine("わがはい", NdlLayoutClass.BLOCK_RUBI.classIndex, 745, 105, 760, 280, 0.88f),
            ),
            figures = listOf(
                OcrFigureRef("fig-p1-1.jpg", 100, 200, 400, 600, 300, 400),
            ),
        )
        val initial = OcrJobCheckpoint(
            sourceHash = "abc123",
            title = "吾輩は猫である",
            author = "夏目漱石",
            pageCount = 3,
            coverFileName = OcrCheckpointStore.COVER_FILE_NAME,
            completedPages = mapOf(0 to page0),
        )

        assertTrue(OcrCheckpointStore.save(workDir, initial))
        assertFalse(File(workDir, "${OcrCheckpointStore.CHECKPOINT_FILE_NAME}.tmp").exists())

        val loaded = OcrCheckpointStore.load(workDir)
        assertEquals(initial, loaded)
        assertEquals(1, loaded?.nextUncompletedPage())
        assertFalse(loaded!!.isAllPagesCompleted)

        val page1 = OcrPageResult(1, 1000, 1400, listOf(OcrLine("二ページ目。", 1, 700, 100, 740, 800)))
        val page2 = OcrPageResult(2, 1000, 1400, listOf(OcrLine("三ページ目。", 1, 700, 100, 740, 800)))
        val finished = initial.copy(completedPages = initial.completedPages + mapOf(1 to page1, 2 to page2))
        assertTrue(OcrCheckpointStore.save(workDir, finished))

        val loadedFinished = OcrCheckpointStore.load(workDir)
        assertEquals(finished, loadedFinished)
        assertNull(loadedFinished?.nextUncompletedPage())
        assertTrue(loadedFinished!!.isAllPagesCompleted)
    }

    @Test
    fun pipelineResumesAndSkipsAlreadyCheckpointedPages() = runBlocking {
        val baseDir = folder.newFolder("modelsBase")
        val workDir = folder.newFolder("ocrWork")
        val pdfFile = folder.newFile("dummy.pdf")
        val outputEpub = File(folder.root, "out.epub")

        // Create dummy model files with exact catalog sizes so OcrModelStore reports installed.
        val specs = OcrModelCatalog.models
        val store = OcrModelStore(baseDir, models = specs)
        store.modelsDir.mkdirs()
        // Use small test specs via pipeline? OcrPipeline opens OcrModelCatalog.*Model filenames;
        // instead verify with a custom OcrModelStore whose models match OcrModelCatalog filenames
        // by creating 1-byte test files? No: OcrModelStore.checkInstalled() checks exact sizeBytes.
        // Use a tiny subclass-free check: write a sparse file via RandomAccessFile.setLength()!
        for (spec in specs) {
            java.io.RandomAccessFile(store.modelFile(spec), "rw").use { raf ->
                raf.setLength(spec.sizeBytes)
            }
        }
        assertTrue(store.checkInstalled())

        // Pre-checkpoint pages 0 and 1 out of 3.
        val preCheckpoint = OcrJobCheckpoint(
            sourceHash = "hash-resume",
            title = "再開テスト",
            author = "著者",
            pageCount = 3,
            completedPages = mapOf(
                0 to OcrPageResult(0, 200, 300, listOf(OcrLine("ページ一", 1, 120, 40, 150, 240))),
                1 to OcrPageResult(1, 200, 300, listOf(OcrLine("ページ二", 1, 120, 40, 150, 240))),
            ),
        )
        assertTrue(OcrCheckpointStore.save(workDir, preCheckpoint))

        val renderedPages = mutableListOf<Int>()
        val closedSessions = mutableListOf<String>()
        val charset = OcrModelCatalog.charsetLoader()
        val charIdxThree = charset.indexOf("三") + 1
        assertTrue(charIdxThree > 0)

        val fakePdf = object : PdfPageSource {
            override val metadata = PdfMetadata(pageCount = 3, title = "再開テスト", author = "著者", outline = emptyList())
            override fun renderPage(pageIndex: Int, dpi: Int, maxDimension: Int): RgbImage {
                renderedPages.add(pageIndex)
                return RgbImage(200, 300, IntArray(200 * 300) { 0xFFFFFF })
            }
            override fun close() {}
        }

        val pipeline = PdfOcrPipeline(
            modelStore = store,
            openSession = { file, _ ->
                if (file.name == OcrModelCatalog.layoutModel.fileName) {
                    object : OnnxSession {
                        override val inputNames = listOf("images", "orig_target_sizes")
                        override val outputNames = listOf("labels", "boxes", "scores", "char_counts")
                        override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> = mapOf(
                            "labels" to OnnxTensorValue.LongTensor(longArrayOf(2L), longArrayOf(1L, 1L)), // classIndex 1 = LINE_MAIN
                            "boxes" to OnnxTensorValue.FloatTensor(floatArrayOf(400f, 100f, 500f, 800f), longArrayOf(1L, 1L, 4L)),
                            "scores" to OnnxTensorValue.FloatTensor(floatArrayOf(0.95f), longArrayOf(1L, 1L)),
                            "char_counts" to OnnxTensorValue.LongTensor(longArrayOf(3L), longArrayOf(1L, 1L)),
                        )
                        override fun close() { closedSessions.add(file.name) }
                    }
                } else {
                    object : OnnxSession {
                        override val inputNames = listOf("input")
                        override val outputNames = listOf("logits")
                        override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
                            val vocab = charIdxThree + 1
                            val logits = FloatArray(2 * vocab) { -10f }
                            logits[charIdxThree] = 10f // step 0 -> "三"
                            logits[vocab + 0] = 10f // step 1 -> EOS
                            return mapOf("logits" to OnnxTensorValue.FloatTensor(logits, longArrayOf(1L, 2L, vocab.toLong())))
                        }
                        override fun close() { closedSessions.add(file.name) }
                    }
                }
            },
            openPdf = { fakePdf },
        )

        val result = pipeline.processPdf(
            pdfFile = pdfFile,
            workDir = workDir,
            outputEpub = outputEpub,
            title = "再開テスト",
            author = "著者",
            sourceHash = "hash-resume",
        )

        // Only page 2 should have been rendered; pages 0 & 1 were resumed from checkpoint.
        assertEquals(listOf(2), renderedPages)
        assertEquals(4, closedSessions.size)
        assertTrue(result.isFile)

        val finalCheckpoint = OcrCheckpointStore.load(workDir)
        assertNotNull(finalCheckpoint)
        assertTrue(finalCheckpoint!!.isAllPagesCompleted)
        assertEquals("三", finalCheckpoint.completedPages[2]?.lines?.firstOrNull()?.text)

        assertTrue(PdfOcrPipeline.estimateMinutes(1) >= 1)
        assertEquals(1, PdfOcrPipeline.estimateMinutes(20))
        assertEquals(10, PdfOcrPipeline.estimateMinutes(200))
    }

    @Test
    fun textBeforeTheFirstHeadingStaysAndATwoLineHeadingIsNotRepeated() = runBlocking {
        val workDir = folder.newFolder("ocrHeading")
        val store = OcrModelStore(folder.newFolder("modelsHeading"))
        store.modelsDir.mkdirs()
        for (spec in OcrModelCatalog.models) {
            java.io.RandomAccessFile(store.modelFile(spec), "rw").use { it.setLength(spec.sizeBytes) }
        }
        // Vertical lines, from right to left.
        fun line(text: String, column: Int, kind: NdlLayoutClass = NdlLayoutClass.LINE_MAIN) =
            OcrLine(text, kind.classIndex, 900 - column * 50, 100, 930 - column * 50, 800)
        val page = OcrPageResult(
            pageIndex = 0,
            pageWidth = 1000,
            pageHeight = 1000,
            lines = listOf(
                line("昔の話をしよう。", 0),
                line("第一章", 2, NdlLayoutClass.LINE_TITLE),
                line("始まりの朝", 3, NdlLayoutClass.LINE_TITLE),
                line("翌朝、駅へ向かった。", 5),
            ),
        )
        OcrCheckpointStore.save(workDir, OcrJobCheckpoint(sourceHash = "hash-heading", title = "本", pageCount = 1, completedPages = mapOf(0 to page)))
        val pipeline = PdfOcrPipeline(
            modelStore = store,
            openSession = { _, _ -> error("Every page is done") },
            openPdf = {
                object : PdfPageSource {
                    override val metadata = PdfMetadata(pageCount = 1, title = null, author = null, outline = emptyList())
                    override fun renderPage(pageIndex: Int, dpi: Int, maxDimension: Int): RgbImage = error("Every page is done")
                    override fun close() {}
                }
            },
        )
        val epub = pipeline.processPdf(folder.newFile("heading.pdf"), workDir, File(folder.root, "heading.epub"), "本", sourceHash = "hash-heading")

        val texts = java.util.zip.ZipFile(epub).use { zip ->
            zip.entries().toList().filter { it.name.endsWith(".xhtml") }.map { zip.getInputStream(it).readBytes().decodeToString() }
        }
        assertEquals(1, texts.count { "昔の話をしよう。" in it })
        val chapter = texts.single { "翌朝" in it }.substringAfter("<body")
        assertEquals(1, chapter.split("始まりの朝").size - 1)
        assertEquals(1, chapter.split("第一章").size - 1)
    }
}
