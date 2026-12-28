package app.honmani.reader.data.manga

import app.honmani.reader.data.manga.MangaTextColumns.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaTextColumnsTest {
    /** Columns of characters 20 wide: the text, the left edge and the top of each. */
    private fun columns(vararg columns: Triple<String, Int, Int>) = MangaTextColumns(
        columns.joinToString("") { it.first },
        columns.flatMap { (text, x, top) -> text.indices.map { Place(x.toFloat(), top + it * 22f, x + 20f, top + it * 22f + 20) } },
    )

    private fun parts(text: MangaTextColumns) = text.bubbles().map { text.text.substring(it) }

    @Test
    fun columnsOfOneBubble_stayTogether() {
        val text = columns(Triple("今夜は", 200, 100), Triple("僕と牛田さんの", 168, 98), Triple("二人きり", 136, 108))
        assertEquals(listOf("今夜は僕と牛田さんの二人きり"), parts(text))
        assertEquals(true, text.vertical)
    }

    @Test
    fun aColumnBeginningLower_belongsToTheNextBubble() {
        val text = columns(Triple("勤務医は", 200, 100), Triple("三人…", 168, 100), Triple("最初の人が", 110, 188), Triple("院長で", 80, 188))
        assertEquals(listOf("勤務医は三人…", "最初の人が院長で"), parts(text))
    }

    @Test
    fun aColumnFarAway_belongsToTheNextBubble() =
        assertEquals(listOf("遅いぞ", "終わったら"), parts(columns(Triple("遅いぞ", 300, 100), Triple("終わったら", 196, 110))))

    @Test
    fun textAcrossOrAllOverThePlace_isLeftAlone() {
        val across = MangaTextColumns("あいうえお", (0..4).map { Place(it * 20f, 0f, it * 20f + 18, 20f) })
        assertEquals(false, across.vertical)
        assertEquals(listOf("あいうえお"), parts(across))
        assertEquals(listOf("ドンッバキ"), parts(columns(Triple("ドン", 100, 0), Triple("ッ", 60, 200), Triple("バキ", 200, 120))))
        assertEquals("places not known", listOf("あい"), parts(MangaTextColumns("あい", emptyList())))
        assertNull(MangaTextColumns("あ", listOf(Place(0f, 0f, 1f, 1f))).vertical)
    }

    /** ベッド数, then "10" side by side in one cell, then the rest. */
    private val beds = MangaTextColumns(
        "ベッド数10床",
        (0..3).map { Place(100f, it * 22f, 120f, it * 22f + 20) } +
            listOf(Place(98f, 88f, 104f, 108f), Place(114f, 88f, 122f, 108f), Place(100f, 110f, 120f, 130f)),
    )

    @Test
    fun aNumberInAColumn_isReadOnceMore() {
        val looked = ArrayList<Place>()
        val text = beds.withNumbers { looked += it; "120" }
        assertEquals("ベッド数120床", text.text)
        assertEquals(text.text.length, text.places.size)
        assertEquals(listOf("ベッド数120床"), parts(text))
        assertTrue(text.places[5].left > text.places[4].left && text.places[6].right == 122f)
        val look = looked.single()
        assertTrue(look.left < 98f && look.right > 122f && look.top < 88f && look.bottom > 108f)
    }

    @Test
    fun anotherLookThatShowsNoMoreDigits_changesNothing() {
        for (again in listOf("10", "1", "", "10・", "IOO")) assertEquals("ベッド数10床", beds.withNumbers { again }.text)
        columns(Triple("三人で8時間", 100, 0)).withNumbers { error("a single digit is read well enough") }
    }
}
