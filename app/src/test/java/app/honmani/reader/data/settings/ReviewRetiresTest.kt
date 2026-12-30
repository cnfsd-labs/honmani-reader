package app.honmani.reader.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.platform.AndroidKeyValueStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReviewRetiresTest {
    private fun preferences() = AndroidKeyValueStore(
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("review-retires-test", Context.MODE_PRIVATE),
    )

    @Before
    fun clear() {
        preferences().edit { clear() }
    }

    @Test
    fun anAnkiDeckWithProgressKeepsItsWordsComing_unlessTheReaderChose() {
        val untouched = ReviewSettings(preferences())
        assertTrue(untouched.retires.value)
        untouched.retireLikeAnki()
        assertFalse(untouched.retires.value)
        assertFalse(ReviewSettings(preferences()).retires.value)

        untouched.setRetires(true)
        untouched.retireLikeAnki()
        assertTrue(untouched.retires.value)
    }
}
