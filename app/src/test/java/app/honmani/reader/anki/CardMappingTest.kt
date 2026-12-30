package app.honmani.reader.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardMappingTest {
    @Test
    fun aFieldCanTakeOneDictionarysMeanings() {
        val mapping = FieldMapping(mapOf("W" to CardSource.WORD, "Mono" to CardSource.DICTIONARY, "Other" to CardSource.DICTIONARY), mapOf("Mono" to "大辞泉", "Other" to "明鏡"))
        assertEquals("kept in the settings", mapOf("T" to mapping), FieldMapping.fromJson(FieldMapping.toJson(mapOf("T" to mapping))))
        val content = CardContent(
            "猫", "ねこ", listOf(listOf("cat")), "", 0, 0,
            glossary = listOf(DictionaryMeaning("Jitendex", listOf(listOf("cat"))), DictionaryMeaning("大辞泉", listOf(listOf("ネコ科の動物")))),
        )
        assertEquals(listOf("猫", "ネコ科の動物", ""), mapping.fill(listOf("W", "Mono", "Other"), content, "", ""))
    }

    private val content = CardContent(
        expression = "取り扱う",
        reading = "とりあつかう",
        senses = listOf(listOf("to handle"), listOf("to treat")),
        sentence = "荷物を丁寧に取り扱った。",
        surfaceStart = 6,
        surfaceEnd = 11,
        bookTitle = "猫 & 犬",
        pitches = listOf(0),
        frequency = "Jiten #5000",
    )

    /** The fields of Lapis (donkuri). */
    private val lapis = listOf(
        "Expression", "ExpressionFurigana", "ExpressionReading", "ExpressionAudio", "SelectionText",
        "MainDefinition", "DefinitionPicture", "Sentence", "SentenceFurigana", "SentenceAudio", "Picture",
        "Glossary", "Hint", "IsWordAndSentenceCard", "IsClickCard", "IsSentenceCard", "IsAudioCard",
        "PitchPosition", "PitchCategories", "Frequency", "FreqSort", "MiscInfo",
    )

    private val jpmn = listOf(
        "Key", "Word", "WordReading", "WordReadingHiragana", "WordAudio", "PAOverride", "PAOverrideText",
        "AJTWordPitch", "PrimaryDefinition", "PrimaryDefinitionPicture", "SecondaryDefinition",
        "ExtraDefinitions", "Sentence", "SentenceReading", "SentenceAudio", "AltDisplay", "Picture",
        "Comment", "Hint", "FrequenciesStylized",
    )

    @Test
    fun lapisIsRecognised_andMapped() {
        val guess = MappingPresets.detect(lapis)

        assertEquals(PresetName.LAPIS, guess.preset)
        assertEquals(
            mapOf(
                "Expression" to CardSource.WORD,
                "ExpressionFurigana" to CardSource.FURIGANA_PLAIN,
                "ExpressionReading" to CardSource.READING,
                "ExpressionAudio" to CardSource.WORD_AUDIO,
                "MainDefinition" to CardSource.MEANING,
                "Glossary" to CardSource.GLOSSARY,
                "PitchPosition" to CardSource.PITCH_POSITION,
                "PitchCategories" to CardSource.PITCH_CATEGORY,
                "FreqSort" to CardSource.FREQUENCY_RANK,
                "Sentence" to CardSource.SENTENCE_MARKED,
                "SentenceFurigana" to CardSource.SENTENCE_FURIGANA,
                "SentenceAudio" to CardSource.SENTENCE_AUDIO,
                "Picture" to CardSource.PICTURE,
                "Frequency" to CardSource.FREQUENCY,
                "MiscInfo" to CardSource.BOOK,
            ),
            guess.mapping.sources,
        )
        // What only the reader can say stays empty: a hint, and which kind of card it is.
        assertNull(guess.mapping.sources["Hint"])
        assertNull(guess.mapping.sources["IsClickCard"])
    }

    @Test
    fun lapisGlossaryTakesTheMeaningsOnlyWithoutAMainDefinition() {
        val without = lapis - "MainDefinition"

        val guess = MappingPresets.detect(without)

        assertEquals(PresetName.LAPIS, guess.preset)
        assertEquals(CardSource.MEANING, guess.mapping.sources["Glossary"])
    }

    @Test
    fun jpmnIsRecognised_andMapped() {
        val guess = MappingPresets.detect(jpmn)

        assertEquals(PresetName.JPMN, guess.preset)
        assertEquals(CardSource.WORD, guess.mapping.sources["Word"])
        assertEquals(CardSource.FURIGANA_PLAIN, guess.mapping.sources["WordReading"])
        assertEquals(CardSource.READING, guess.mapping.sources["WordReadingHiragana"])
        assertEquals(CardSource.WORD_AUDIO, guess.mapping.sources["WordAudio"])
        assertEquals(CardSource.SENTENCE_MARKED, guess.mapping.sources["Sentence"])
        assertEquals(CardSource.SENTENCE_FURIGANA, guess.mapping.sources["SentenceReading"])
        assertEquals(CardSource.SENTENCE_AUDIO, guess.mapping.sources["SentenceAudio"])
        assertEquals(CardSource.MEANING, guess.mapping.sources["PrimaryDefinition"])
        assertEquals(CardSource.PICTURE, guess.mapping.sources["Picture"])
        assertNull(guess.mapping.sources["Key"])
    }

    @Test
    fun otherNoteTypesAreGuessedByFieldName_ignoringCaseAndSpaces() {
        val basic = MappingPresets.detect(listOf("Front", "Back"))
        assertNull(basic.preset)
        assertEquals(mapOf("Front" to CardSource.WORD, "Back" to CardSource.MEANING), basic.mapping.sources)

        val own = MappingPresets.guess(listOf(" 単語 ", "READING", "Definition", "Sentence", "Book", "Audio", "Pitch", "Frequency", "Notes"))
        assertEquals(
            mapOf(
                " 単語 " to CardSource.WORD,
                "READING" to CardSource.READING,
                "Definition" to CardSource.MEANING,
                "Sentence" to CardSource.SENTENCE_MARKED,
                "Book" to CardSource.BOOK,
                "Audio" to CardSource.WORD_AUDIO,
                "Pitch" to CardSource.PITCH,
                "Frequency" to CardSource.FREQUENCY,
            ),
            own.sources,
        )
        assertEquals(FieldMapping.EMPTY, MappingPresets.guess(listOf("Foo", "Bar")))
    }

    @Test
    fun everySourceRendersTheTextOfHonmanisOwnFields() {
        val rendered = CardSource.renderAll(content, wordAudio = "[sound:w.mp3]", sentenceAudio = "[sound:s.mp3]", picture = "<img src=\"p.png\">")
        val honmani = AnkiCard.FIELDS.zip(AnkiCard.fields(content, "[sound:w.mp3]", "[sound:s.mp3]", "<img src=\"p.png\">")).toMap()

        assertEquals(CardSource.entries.toSet(), rendered.keys)
        assertEquals("取り扱う", CardSource.WORD.render(content))
        assertEquals("とりあつかう", CardSource.READING.render(content))
        assertEquals(honmani["Furigana"], rendered[CardSource.FURIGANA])
        assertEquals("取[と]り 扱[あつか]う", rendered[CardSource.FURIGANA_PLAIN])
        assertEquals("<ol><li>to handle</li><li>to treat</li></ol>", rendered[CardSource.MEANING])
        assertEquals("荷物を丁寧に<b>取り扱った</b>。", rendered[CardSource.SENTENCE_MARKED])
        assertEquals("荷物を丁寧に取り扱った。", rendered[CardSource.SENTENCE_PLAIN])
        assertEquals("猫 &amp; 犬", rendered[CardSource.BOOK])
        assertEquals("[sound:w.mp3]", rendered[CardSource.WORD_AUDIO])
        assertEquals("[sound:s.mp3]", rendered[CardSource.SENTENCE_AUDIO])
        assertEquals(honmani["Pitch"], rendered[CardSource.PITCH])
        assertEquals("Jiten #5000", rendered[CardSource.FREQUENCY])
        assertEquals("<img src=\"p.png\">", rendered[CardSource.PICTURE])
    }

    @Test
    fun otherMiningNoteTypesGetTheirFieldsFilled() {
        val rich = content.copy(
            pitches = listOf(0, 5, 99),
            frequency = "Jiten #1,234㋕",
            glossary = listOf(
                DictionaryMeaning("JMdict <en>", listOf(listOf("to handle"), listOf("to treat"))),
                DictionaryMeaning("大辞林", listOf(listOf("物事を処理する。"))),
            ),
        )

        assertEquals("[0], [5]", CardSource.PITCH_POSITION.render(rich))
        assertEquals("heiban,nakadaka", CardSource.PITCH_CATEGORY.render(rich))
        assertEquals("1234", CardSource.FREQUENCY_RANK.render(rich))
        assertEquals("395", CardSource.FREQUENCY_RANK.render(content.copy(frequency = "BCCWJ 2 395")))
        assertEquals("", CardSource.FREQUENCY_RANK.render(content.copy(frequency = null)))
        assertEquals("x", CardSource.TICK.render(rich))
        assertEquals(
            "<div><i>(JMdict &lt;en&gt;)</i> <ol><li>to handle</li><li>to treat</li></ol></div>" +
                "<div><i>(大辞林)</i> 物事を処理する。</div>",
            CardSource.GLOSSARY.render(rich),
        )
        // Without the other dictionaries' meanings the one that is known stands there.
        assertEquals(CardSource.MEANING.render(content), CardSource.GLOSSARY.render(content))
    }

    @Test
    fun theFirstCardAsksOnlyAboutAWellKnownNoteType() {
        val basic = AnkiNoteTypeInfo(1, "Basic", listOf("Front", "Back"))
        val found = MappingPresets.wellKnown(listOf(basic, AnkiNoteTypeInfo(2, "Lapis", lapis)))

        assertEquals(2L, found?.first?.id)
        assertEquals(CardSource.WORD, found?.second?.sources?.get("Expression"))
        assertNull(MappingPresets.wellKnown(listOf(basic, AnkiNoteTypeInfo(3, "Honmani", AnkiCard.FIELDS))))
    }

    @Test
    fun aPlainSentenceIsTheWordWhenNoSentenceWasStored() {
        val bare = content.copy(sentence = "", surfaceStart = 0, surfaceEnd = 0)

        assertEquals("取り扱う", CardSource.SENTENCE_PLAIN.render(bare))
        assertEquals("", CardSource.SENTENCE_MARKED.render(bare))
    }

    @Test
    fun fillPutsEachSourceIntoItsFields_andLeavesTheRestEmpty() {
        val names = listOf("Front", "Kana", "Also front", "Notes")
        val mapping = FieldMapping(mapOf("Front" to CardSource.WORD, "Kana" to CardSource.READING, "Also front" to CardSource.WORD))

        assertEquals(listOf("取り扱う", "とりあつかう", "取り扱う", ""), mapping.fill(names, content, "", ""))
        assertEquals("Front", mapping.fieldFor(CardSource.WORD, names))
        assertNull(FieldMapping(mapOf("Kana" to CardSource.READING)).fieldFor(CardSource.WORD, names))
    }

    @Test
    fun theMappingsSurviveTheSettingsText_withOddCharacters() {
        val odd = mapOf(
            "Lapis \"JP\" \\ 日本語" to FieldMapping(
                mapOf("Field: \u001f \"q\" \\ {x}\n" to CardSource.WORD, "単語" to CardSource.SENTENCE_MARKED, "emoji 🐱" to CardSource.PITCH),
            ),
            "Empty" to FieldMapping.EMPTY,
        )

        assertEquals(odd, FieldMapping.fromJson(FieldMapping.toJson(odd)))
    }

    @Test
    fun damagedSettingsTextGivesNoMappings_andUnknownSourcesAreDropped() {
        assertEquals(emptyMap<String, FieldMapping>(), FieldMapping.fromJson(null))
        assertEquals(emptyMap<String, FieldMapping>(), FieldMapping.fromJson("{oops"))
        assertEquals(emptyMap<String, FieldMapping>(), FieldMapping.fromJson("[1,2]"))
        assertEquals(emptyMap<String, FieldMapping>(), FieldMapping.fromJson("{\"T\":5}"))
        // One damaged note type or field loses only itself.
        assertEquals(
            mapOf("U" to FieldMapping(mapOf("A" to CardSource.WORD))),
            FieldMapping.fromJson("{\"T\":5,\"U\":{\"A\":\"WORD\",\"B\":{}},\"V\":[1]}"),
        )

        val read = FieldMapping.fromJson("{\"T\":{\"A\":\"WORD\",\"B\":\"FROM_THE_FUTURE\",\"C\":7}}")
        assertEquals(mapOf("A" to CardSource.WORD), read.getValue("T").sources)
        assertTrue(CardStyle.CUSTOM in CardStyle.entries)
    }
}
