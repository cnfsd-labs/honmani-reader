package app.honmani.reader.lookup

import org.junit.Assert.assertEquals
import org.junit.Test

class NumberWordsTest {
    @Test
    fun digitsAreWrittenAsDictionariesHaveThem() {
        val expected = mapOf(
            "20歳" to "二十歳", "２人" to "二人", "2つ" to "二つ", "1か月" to "一か月", "30分" to "三十分", "115番" to "百十五番", "1000円" to "千円",
            "3D" to "３D", "12月25日" to "十二月25日", "0時" to null, "12" to null, "12345人" to null, "歳" to null,
        )
        for ((text, written) in expected) assertEquals(text, written, NumberWords.written(text))
    }
}
