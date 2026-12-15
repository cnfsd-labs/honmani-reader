package app.honmani.reader.lookup

import org.junit.Assert.assertEquals
import org.junit.Test

class JapaneseTextTest {
    @Test
    fun isKanjiAgreesWithUnicodesScriptForEveryCodePoint() {
        // The fast paths for Latin, kana and the common kanji must answer as the script table does.
        var differences = 0
        var first = -1
        for (codePoint in 0..Character.MAX_CODE_POINT) {
            val expected = Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN && codePoint != '々'.code
            if (JapaneseText.isKanji(codePoint) != expected) {
                if (first < 0) first = codePoint
                differences++
            }
        }
        assertEquals("first difference at U+%04X".format(first), 0, differences)
    }
}
