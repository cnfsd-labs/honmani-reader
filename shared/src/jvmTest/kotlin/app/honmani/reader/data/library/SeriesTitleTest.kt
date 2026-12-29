package app.honmani.reader.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesTitleTest {
    private fun series(vararg titles: String, author: String? = "作者") =
        SeriesTitle.seriesOf(titles.mapIndexed { i, title -> SeriesTitle.Title(i.toLong(), title, author) })

    private fun volumes(vararg titles: String) = series(*titles).let { found -> titles.indices.map { found[it.toLong()]?.number } }

    @Test
    fun numbersAtTheEndMakeASeries() {
        assertEquals(listOf(1, 2, 10), volumes("無職転生 01 (MFブックス)", "無職転生 02 (MFブックス)", "無職転生 10 (MFブックス)"))
        assertEquals(listOf(1, 12), volumes("薬屋のひとりごと 第1巻", "薬屋のひとりごと　第１２巻"))
        assertEquals(listOf(1, 2), volumes("キノの旅1", "キノの旅２"))
        assertEquals("キノの旅", series("キノの旅1", "キノの旅２")[0]?.name)
    }

    @Test
    fun numbersInBracketsKanjiRomanAndParts() {
        assertEquals(listOf(1, 2, 11), volumes("吾輩は猫である（一）", "吾輩は猫である（二）", "吾輩は猫である（十一）"))
        assertEquals(listOf(1, 3), volumes("1Q84 上", "1Q84 下"))
        assertEquals(listOf(1, 3), volumes("海辺のカフカ（上）", "海辺のカフカ（下）"))
        assertEquals(listOf(1, 3), volumes("戦争と平和 前編", "戦争と平和 後編"))
        assertEquals(listOf(2, 4), volumes("OVERLORD II", "OVERLORD IV"))
        assertEquals("下", series("1Q84 上", "1Q84 下")[1]?.volume)
    }

    @Test
    fun aSubtitleMayFollowTheNumber() {
        assertEquals(listOf(1, 2), volumes("ソードアート・オンライン1 アインクラッド", "ソードアート・オンライン2 アインクラッド"))
        assertEquals("ソードアート・オンライン", series("ソードアート・オンライン1 アインクラッド", "ソードアート・オンライン2 アインクラッド")[0]?.name)
        assertEquals(listOf(null, 3, 4), volumes("ソードアート・オンライン プログレッシブ1", "ソードアート・オンライン3 フェアリィ・ダンス", "ソードアート・オンライン4 フェアリィ・ダンス"))
    }

    @Test
    fun aFirstVolumeWithoutANumberJoins() {
        assertEquals(listOf(1, 2, 3), volumes("本好きの下剋上", "本好きの下剋上 2", "本好きの下剋上 3"))
        // There is a first volume already.
        assertEquals(listOf(null, 1, 2), volumes("本好きの下剋上", "本好きの下剋上 1", "本好きの下剋上 2"))
        assertEquals(listOf(1, 2), volumes("三体", "三体 2"))
    }

    private fun byAuthors(vararg books: Pair<String, String?>) =
        SeriesTitle.seriesOf(books.mapIndexed { i, (title, author) -> SeriesTitle.Title(i.toLong(), title, author) }).let { found -> books.indices.map { found[it.toLong()] } }

    @Test
    fun aVolumeWithAnotherAuthorInItsFileStaysInItsSeries() {
        val name = "無職転生 〜異世界行ったら本気だす〜"
        val volumes = byAuthors("$name 6" to "理不尽な孫の手", "無職転生~異世界行ったら本気だす~ 13" to "フジカワ ユカ", "$name 15" to "理不尽な孫の手")
        assertEquals(listOf(6, 13, 15), volumes.map { it?.number })
        assertEquals(1, volumes.map { it?.key }.toSet().size)
        // The key is the one the series has without that volume: a series shown as single books stays so.
        assertEquals(byAuthors("$name 6" to "理不尽な孫の手", "$name 15" to "理不尽な孫の手")[0]?.key, volumes[1]?.key)
        assertEquals(listOf(1, 2), byAuthors("三体 1" to "劉慈欣", "三体 2" to null).map { it?.number })
        assertEquals(listOf(1, 2), byAuthors("三体 1" to "劉慈欣", "三体 2" to "劉慈欣、立原透耶").map { it?.number })
    }

    @Test
    fun aNovelAndItsMangaAreTwoSeries() {
        val both = byAuthors("薬屋のひとりごと 1" to "日向夏", "薬屋のひとりごと 2" to "日向夏", "薬屋のひとりごと 1" to "ねこクラゲ", "薬屋のひとりごと 2" to "ねこクラゲ")
        assertEquals(2, both.map { it?.key }.toSet().size)
        assertEquals(both[0]?.key, both[1]?.key)
    }

    @Test
    fun whatIsNoSeriesStaysApart() {
        assertEquals(listOf(null), volumes("ナンバー23"))
        assertEquals(listOf(null, null), volumes("こころ", "坊っちゃん"))
        assertEquals(listOf(null, null), volumes("1984", "2001"))
        // The same volume twice is no series.
        assertEquals(listOf(null, null), volumes("容疑者 1", "容疑者 1"))
        val twoAuthors = SeriesTitle.seriesOf(listOf(SeriesTitle.Title(1, "短編集 1", "甲"), SeriesTitle.Title(2, "短編集 2", "乙")))
        assertNull(twoAuthors[1])
    }
}
