package app.honmani.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MihonSearchIntentTest {
    @Test
    fun asksTheInstalledMihonForTheTitleAndNothingElse() {
        val intent = mihonSearchIntent("app.mihon", " よつばと ")
        assertEquals("eu.kanade.tachiyomi.SEARCH", intent.action)
        assertEquals("app.mihon", intent.`package`)
        assertEquals("よつばと", intent.getStringExtra("query"))
        assertEquals(1, intent.extras!!.size())
    }
}
