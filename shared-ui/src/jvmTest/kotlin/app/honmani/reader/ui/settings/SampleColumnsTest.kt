package app.honmani.reader.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SampleColumnsTest {
    @Test
    fun noColumnBeginsWithAFullStopOrComma() {
        assertEquals(listOf("吾輩は猫で", "ある。名前", "はまだ無い。", "どこで"), sampleColumns("吾輩は猫である。名前はまだ無い。どこで", 5))
        assertEquals(listOf("猫、", "犬。"), sampleColumns("猫、犬。", 1))
    }
}
