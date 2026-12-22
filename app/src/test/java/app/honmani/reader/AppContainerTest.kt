package app.honmani.reader

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    /** The shared base class must not touch the phone's folders before this class is set up. */
    @Test
    fun theContainerStartsAndKeepsBooksInTheAppsFolder() {
        val app = ApplicationProvider.getApplicationContext<HonmaniApplication>()
        val container = AppContainer(app)
        assertEquals(File(app.filesDir, "books"), container.booksDir)
        assertEquals(File(app.filesDir, "fonts"), container.fontsDir)
        assertEquals(File(app.cacheDir, "downloads"), container.downloadsDir)
    }
}
