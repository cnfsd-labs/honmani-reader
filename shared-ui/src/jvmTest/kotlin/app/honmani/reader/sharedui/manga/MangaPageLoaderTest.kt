package app.honmani.reader.sharedui.manga

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Without the graphics library, which tests don't load. */
private class FakePicture : ImageBitmap {
    override val width = 10
    override val height = 10
    override val colorSpace: ColorSpace = ColorSpaces.Srgb
    override val hasAlpha = false
    override val config = ImageBitmapConfig.Argb8888
    override fun prepareToDraw() = Unit
    override fun readPixels(buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int) = Unit
}

class MangaPageLoaderTest {
    private val decoded = Collections.synchronizedList(mutableListOf<Int>())

    private fun loader(maxPixels: Long = 1_000_000) =
        MangaPageLoader(MangaBitmapCache(maxEntries = 10, maxPixels = maxPixels)) { page ->
            decoded += page
            if (page == 9) throw IOException("damaged")
            FakePicture()
        }

    @Test
    fun theNextPageAndTheOneBeforeAreReady() = runBlocking {
        val loader = loader()
        loader.loadAround(listOf(4), pageCount = 20)
        assertEquals(listOf(4, 5, 3), decoded.toList())
        assertNotNull(loader.loaded(5))
        loader.loadAround(listOf(5), pageCount = 20)
        assertEquals("only what is new", listOf(4, 5, 3, 6), decoded.toList())
    }

    @Test
    fun aSpreadLoadsTheNextTwoAndNothingBeyondTheChapter() = runBlocking {
        loader().loadAround(listOf(1, 2), pageCount = 4)
        assertEquals(listOf(1, 2, 3, 0), decoded.toList())
    }

    @Test
    fun aPageTurnedToWhileItLoadsIsNotLoadedTwice() = runBlocking {
        val started = CountDownLatch(1)
        val go = CountDownLatch(1)
        var times = 0
        val loader = MangaPageLoader(MangaBitmapCache()) {
            times++
            started.countDown()
            go.await()
            FakePicture()
        }
        val ahead = async(Dispatchers.IO) { loader.load(3) }
        started.await()
        val turnedTo = async(Dispatchers.IO) { loader.load(3) }
        go.countDown()
        assertSame(ahead.await(), turnedTo.await())
        assertEquals(1, times)
    }

    @Test
    fun aDamagedPageIsNullAndTheOthersGoOn() = runBlocking {
        val loader = loader()
        loader.loadAround(listOf(8), pageCount = 20)
        assertNull(loader.load(9))
        assertNotNull(loader.loaded(7))
    }
}
