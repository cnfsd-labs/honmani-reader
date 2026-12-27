package app.honmani.reader.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.platform.AndroidKeyValueStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderMenuHintTest {
    private fun preferences() = AndroidKeyValueStore(
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("reader-menu-hint-test", Context.MODE_PRIVATE),
    )

    @Test
    fun shownOnce_thenNeverAgain_evenAfterARestart() {
        assertTrue(ReaderMenuHint(preferences()).take())
        assertFalse(ReaderMenuHint(preferences()).take())
        assertFalse(ReaderMenuHint(preferences()).take())
    }

    @Test
    fun theHintAboutSavedWordsIsItsOwn() {
        ReaderMenuHint(preferences()).take()
        assertTrue(ReaderMenuHint(preferences(), ReaderMenuHint.SAVED_WORDS).take())
        assertFalse(ReaderMenuHint(preferences(), ReaderMenuHint.SAVED_WORDS).take())
    }
}
