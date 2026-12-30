package app.honmani.reader.data.decks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeckTextTest {
    private fun marked(html: String, vararg words: String) = DeckText.sentence(html, words.toList()).let { it.text to it.text.substring(it.start, it.end) }

    @Test
    fun theBoldPartOfASentenceIsItsWord() {
        assertEquals("私はアンです。" to "私", marked("<b>私</b>はアンです。", "僕"))
        assertEquals("朝ご飯を食べます。" to "食べます", marked(" 朝[あさ]ご 飯[はん]を<b> 食[た]べます</b>。", "食べる"))
    }

    @Test
    fun withoutBoldTheWordIsFoundByItselfOrItsBeginning() {
        assertEquals("雨が降っています。" to "雨", marked("雨が降っています。", "雨"))
        assertEquals("雨が降っています。" to "降", marked("<div>雨が降っています。</div>", "降る"))
        assertEquals("何もない。" to "", marked("<b>何もない。</b>", "猫"))
        assertEquals("I amトムです" to "トム", marked("I am トム です", "トム"))
    }

    @Test
    fun markupEntitiesAndClozesGoAndLinesStay() {
        assertEquals("to eat & drink\n\"live\"", DeckText.plain("<style>.x{}</style>to&nbsp;eat &amp; drink<br>&quot;{{c1::live::hint}}&quot;[sound:a.mp3]"))
    }

    @Test
    fun readingsComePlainOrInBrackets() {
        assertEquals("たべる", DeckText.reading(" 食[た]べる"))
        assertEquals("わたし", DeckText.reading("わたし"))
        assertNull(DeckText.reading("食べる"))
    }

    @Test
    fun soundsAndPicturesAreFoundByName() {
        assertEquals("私_ワタシ━.mp3", DeckText.sound("[sound:私_ワタシ━.mp3]"))
        assertEquals(listOf("a b.webp"), DeckText.image("<img alt=\"x > y\" src=\"a b.webp\">"))
        assertEquals(listOf("a%20b.jpg", "a b.jpg"), DeckText.image("<img src='a%20b.jpg'>"))
        assertEquals(emptyList<String>(), DeckText.image("<img src=\"https://example.com/a.jpg\">"))
    }

    @Test
    fun aKaishiDecksFieldsAreFound() {
        val names = listOf("Word", "Word Reading", "Word Meaning", "Word Furigana", "Word Audio", "Sentence", "Sentence Meaning", "Sentence Furigana", "Sentence Audio", "Notes", "Pitch Accent", "Frequency", "Picture")
        val note = listOf("食べる", "たべる", "to eat", "食[た]べる", "[sound:a.mp3]", "朝ご飯を<b>食べます</b>。", "I eat breakfast.", "朝[あさ]ご飯[はん]を食[た]べます。", "[sound:b.mp3]", "", "タベ", "19", "<img src=\"a.webp\">")
        val roles = DeckFields.guess(names, listOf(note, note))
        assertEquals(
            mapOf(
                DeckRole.WORD to 0, DeckRole.READING to 1, DeckRole.MEANING to 2, DeckRole.SENTENCE to 5, DeckRole.SENTENCE_MEANING to 6,
                DeckRole.WORD_AUDIO to 4, DeckRole.SENTENCE_AUDIO to 8, DeckRole.PICTURE to 12,
            ),
            roles,
        )
        // A few cards say more: the field is offered as the note. A "note id" is none.
        val told = note.toMutableList().also { it[9] = "Only of people." }
        assertEquals(9, DeckFields.guess(names, listOf(note, told))[DeckRole.NOTE])
        assertEquals(9, DeckFields.guess(names, List(1500) { if (it == 7) told else note })[DeckRole.NOTE])
        val numbered = names.map { if (it == "Notes") "Note ID" else it }
        assertEquals(null, DeckFields.guess(numbered, listOf(note, note.toMutableList().also { it[9] = "4711" }))[DeckRole.NOTE])
    }

    @Test
    fun theNoteOnTheWordComesBeforeTheOneOnItsAccent() {
        val names = listOf("Word", "Word Meaning", "Pitch Accent Notes", "Pitch Accent", "Notes")
        val roles = DeckFields.guess(names, listOf(listOf("猫", "cat", "As a counter it differs.", "＼ネコ", "Only of animals."), listOf("犬", "dog", "", "イヌ＼", "")))
        assertEquals(listOf(3, 4, 2), listOf(DeckRole.PITCH, DeckRole.NOTE, DeckRole.MORE_NOTES).map { roles[it] })
    }

    @Test
    fun anAccentIsReadFromItsDrawing() {
        val line = "border-color:currentColor;display:block;position:absolute;top:0.1em;border-top-width:0.1em;border-top-style:solid;"
        fun fall(kana: String) = "<span style=\"display:inline-block;padding-right:0.1em;margin-right:0.1em;\"><span style=\"display:inline;\">$kana</span><span style=\"${line}right:-0.1em;border-right-width:0.1em;border-right-style:solid;\"></span></span>"
        assertEquals(2, DeckText.downstep("ア" + fall("ナ") + "タ", "あなた"))
        assertEquals(1, DeckText.downstep(fall("キョ") + "ー", "きょう"))
        assertEquals(1, DeckText.downstep(fall("サ") + "ン*", "さん"))
        assertEquals(0, DeckText.downstep("ベ<span style=\"text-decoration:overline;\">ンキョー</span>", "べんきょう"))
        assertEquals(0, DeckText.downstep("ガ<span><span><span style=\"color: royalblue;\">ク</span>セー</span><span style=\"$line\"></span></span>", "がくせい"))
        assertEquals(3, DeckText.downstep("アタマꜜ", "あたま"))
        assertEquals(2, DeckText.downstep("[2]", "たべる"))
        assertEquals(1, DeckText.downstep("1・0", "ねこ"))
        // For another word, or without any mark.
        assertNull(DeckText.downstep("ア" + fall("ナ") + "タ", "ねこ"))
        assertNull(DeckText.downstep("5", "ねこ"))
        assertNull(DeckText.downstep("ネコ", "ねこ"))
        assertNull(DeckText.downstep("", "ねこ"))
    }

    @Test
    fun aCoreDeckThatCallsItsSentenceExpressionIsRead() {
        val names = listOf("Index", "Vocabulary-Kanji", "Vocabulary-Furigana", "Vocabulary-Kana", "Vocabulary-English", "Vocabulary-Audio", "Expression", "Reading", "Sentence-Kana", "Sentence-English", "Sentence-Audio", "Sentence-Image")
        val note = listOf("1", "行く", " 行[い]く", "いく", "go", "[sound:v.mp3]", "日曜日は図書館に行きます。", "日曜日[にちようび]は 図書館[としょかん]に 行[い]きます。", "にちようびはとしょかんにいきます。", "I go to the library on Sundays.", "[sound:s.mp3]", "<img src=\"i.jpg\">")
        val roles = DeckFields.guess(names, listOf(note, note))
        assertEquals(1, roles[DeckRole.WORD])
        assertEquals(3, roles[DeckRole.READING])
        assertEquals(4, roles[DeckRole.MEANING])
        assertEquals(6, roles[DeckRole.SENTENCE])
        assertEquals(9, roles[DeckRole.SENTENCE_MEANING])
        assertEquals(5, roles[DeckRole.WORD_AUDIO])
        assertEquals(10, roles[DeckRole.SENTENCE_AUDIO])
        assertEquals(11, roles[DeckRole.PICTURE])
    }

    @Test
    fun aPlainFrontAndBackDeckIsWordAndMeaning() {
        assertEquals(mapOf(DeckRole.WORD to 0, DeckRole.MEANING to 1), DeckFields.guess(listOf("Front", "Back"), listOf(listOf("猫", "cat"), listOf("犬", "dog"))))
    }

    @Test
    fun notesWithMoreFieldsThanTheirTypeNamesAreNoReasonToFail() {
        assertEquals(emptyMap<DeckRole, Int>(), DeckFields.guess(emptyList(), listOf(listOf("犬"))))
        assertEquals(0, DeckFields.guess(listOf("Front"), List(3) { listOf("a dog", "犬") })[DeckRole.WORD])
    }
}
