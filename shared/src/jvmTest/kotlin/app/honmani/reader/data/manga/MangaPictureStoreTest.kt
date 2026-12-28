package app.honmani.reader.data.manga

import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.words.MangaPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaPictureStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun sentence(text: String, word: String, page: Int = 1) =
        ReviewSentence(text, text.indexOf(word), text.indexOf(word) + word.length, null, "Yotsuba", manga = MangaPlace("yotsuba", "ch:1", page))

    private val box = listOf(MangaBox(0.1f, 0.2f, 0.1f, 0.3f))

    @Test
    fun aPictureIsFoundAgain_alsoOnceTheSentenceWasShortened() {
        val store = MangaPictureStore(folder.root)
        store.put(sentence("今夜は僕と二人だ", "二人"), byteArrayOf(1, 2, 3), box, chosen = false)
        val kept = MangaPictureStore(folder.root).find(sentence("僕と二人だ", "二人"))!!
        assertEquals(box, kept.word)
        assertEquals(listOf<Byte>(1, 2, 3), store.file(kept)!!.readBytes().toList())
        assertNull("another word", store.find(sentence("今夜は僕と二人だ", "今夜")))
        assertNull("another page", store.find(sentence("今夜は僕と二人だ", "二人", page = 2)))
        assertNull("not from a manga", store.find(sentence("二人", "二人").copy(manga = null)))
    }

    @Test
    fun wordsOfOnePanel_shareTheFile() {
        val store = MangaPictureStore(folder.root)
        for (word in listOf("今夜", "二人")) store.put(sentence("今夜は二人", word), byteArrayOf(5), box, chosen = false)
        assertEquals(1, folder.root.listFiles()!!.count { it.extension == "jpg" })
    }

    @Test
    fun thePictureCanBeTakenAway_andComesBack() {
        val store = MangaPictureStore(folder.root)
        val sentence = sentence("二人", "二人")
        store.hide(sentence)
        val none = store.find(sentence)!!
        assertNull(none.image)
        assertNull(store.file(none))
        store.forget(sentence)
        assertNull(store.find(sentence))
    }

    @Test
    fun withoutRoom_theLongestUnseenGoes_butNotOneTheReaderChose() {
        val store = MangaPictureStore(folder.root, maxBytes = 300)
        val words = listOf("一", "二", "三", "四")
        words.forEachIndexed { i, word ->
            val kept = store.put(sentence(word, word), ByteArray(100) { i.toByte() }, box, chosen = i == 0)!!
            store.file(kept)!!.setLastModified(1_000L + i)
        }
        assertNotNull("chosen", store.find(sentence("一", "一")))
        assertNull(store.find(sentence("二", "二")))
        assertNotNull("the newest", store.find(sentence("四", "四")))
        assertTrue(folder.root.listFiles()!!.filter { it.extension == "jpg" }.sumOf { it.length() } <= 300)
    }
}
