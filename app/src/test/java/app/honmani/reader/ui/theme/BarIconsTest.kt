package app.honmani.reader.ui.theme

import android.content.res.Configuration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarIconsTest {
    @Test
    fun iconsAreDarkOverALightApp_whichEInkModeAlwaysIs() {
        assertTrue(darkBarIcons(Configuration.UI_MODE_NIGHT_NO, eInk = false))
        assertFalse(darkBarIcons(Configuration.UI_MODE_NIGHT_YES, eInk = false))
        assertTrue(darkBarIcons(Configuration.UI_MODE_NIGHT_YES, eInk = true))
    }
}
