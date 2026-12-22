package app.honmani.reader.ui.review

import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewKeysTest {
    @Test
    fun aKeyNeverGradesACardWhoseAnswerIsHidden() {
        assertNull(reviewKey(Key.One, revealed = false))
        assertNull(reviewKey(Key.NumPad2, revealed = false))
        assertEquals(ReviewKey.SHOW, reviewKey(Key.Spacebar, revealed = false))
        assertEquals(ReviewKey.SPEAK, reviewKey(Key.R, revealed = false))
    }

    @Test
    fun onceShownOneIsForgotAndTwoIsGotIt() {
        assertEquals(ReviewKey.FORGOT, reviewKey(Key.One, revealed = true))
        assertEquals(ReviewKey.GOT_IT, reviewKey(Key.Two, revealed = true))
        // Left to the button that has the focus.
        assertNull(reviewKey(Key.Enter, revealed = true))
        assertNull(reviewKey(Key.A, revealed = true))
    }
}
