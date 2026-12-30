package app.honmani.reader.lookup

import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.Glossary
import app.honmani.reader.data.dictionary.TermEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LookupGroupsTest {
    private val jmdict = DictionaryEntity(id = 1, title = "JMdict", revision = "1", formatVersion = 3, importedAt = 0)
    private val jitendex = DictionaryEntity(id = 2, title = "Jitendex", revision = "1", formatVersion = 3, importedAt = 0)
    private var nextId = 1L

    private fun entry(dictionary: DictionaryEntity, expression: String, reading: String, gloss: String) = LookupEntry(
        term = TermEntity(
            id = nextId++,
            dictionaryId = dictionary.id,
            expression = expression,
            reading = reading,
            definitionTags = null,
            rules = "",
            score = 0.0,
            glossary = Glossary.plain("""["$gloss"]"""),
            sequence = null,
            termTags = null,
        ),
        dictionary = dictionary,
        source = expression,
        inflections = emptyList(),
        matchedExpression = true,
    )

    @Test
    fun entriesForTheSameWordAreGroupedInRankOrder() {
        val result = LookupResult(
            listOf(
                entry(jmdict, "猫", "ねこ", "cat"),
                entry(jmdict, "ねこ", "ねこ", "cat (kana)"),
                entry(jitendex, "猫", "ねこ", "feline"),
                // JMdict keeps senses as separate rows of the same word.
                entry(jmdict, "猫", "ねこ", "shamisen"),
            ),
        )

        val groups = LookupGroups.from(result)

        assertEquals(listOf("猫", "ねこ"), groups.map { it.expression })
        assertEquals(
            listOf(
                "JMdict" to listOf(Sense(listOf("cat")), Sense(listOf("shamisen"))),
                "Jitendex" to listOf(Sense(listOf("feline"))),
            ),
            groups.first().sections.map { it.dictionaryTitle to it.senses },
        )
    }

    @Test
    fun beforeNaTheMeaningsAsAnAdjectiveComeFirst() {
        fun tagged(gloss: String, tags: String) = entry(jmdict, "恰好", "かっこう", gloss).let { it.copy(term = it.term.copy(definitionTags = tags)) }
        val entries = listOf(tagged("shape", "1 n"), tagged("appearance", "2 n"), tagged("suitable", "3 adj-na adj-no"), tagged("about", "4 suf"))

        val asNoun = LookupGroups.from(LookupResult(entries)).single().sections.single()
        assertEquals(listOf("shape", "appearance", "suitable", "about"), asNoun.senses.map { it.glosses.single() })

        val asAdjective = LookupGroups.from(LookupResult(entries, beforeNa = true)).single().sections.single()
        assertEquals(listOf("suitable", "shape", "appearance", "about"), asAdjective.senses.map { it.glosses.single() })
        assertEquals("with the dictionary's number", listOf("3.", "1.", "2.", "4."), asAdjective.lines.mapNotNull { it.marker })
    }

    @Test
    fun aReadingTheDefinitionItselfCorrectsIsNotShown() {
        val groups = LookupGroups.from(
            LookupResult(
                listOf(
                    entry(jitendex, "栗", "くり", "chestnut"),
                    entry(jmdict, "栗", "リチ", "（くり）ブナ科の植物。"),
                    entry(jmdict, "栗", "リツ", "きびしいさま。"),
                ),
            ),
        )
        assertEquals(listOf("くり", "リツ"), groups.map { it.reading })
        assertEquals(listOf("JMdict", "Jitendex"), groups.first().sections.map { it.dictionaryTitle }.sorted())
    }

    @Test
    fun readingsWithTheSameMeaningsBecomeOneEntry() {
        val result = LookupResult(
            listOf(
                entry(jmdict, "盗人", "ぬすっと", "thief; robber"),
                entry(jitendex, "盗人", "ぬすっと", "thief"),
                entry(jmdict, "盗人", "ぬすと", "thief; robber"),
                entry(jmdict, "盗人", "とうじん", "person who steals"),
                // Jitendex alone has this reading: nothing in the first entry to compare with.
                entry(jitendex, "盗人", "ぬすびと", "burglar"),
            ),
        )

        val groups = LookupGroups.from(result)

        assertEquals(
            listOf(
                Triple("盗人", "ぬすっと", listOf("ぬすと")),
                Triple("盗人", "とうじん", emptyList()),
                Triple("盗人", "ぬすびと", emptyList()),
            ),
            groups.map { Triple(it.expression, it.reading, it.otherReadings) },
        )
    }

    @Test
    fun aKanaWordTakesInItsKanjiSpellingWithTheSameMeanings_butKanjiSpellingsStayApart() {
        val groups = LookupGroups.from(
            LookupResult(
                listOf(
                    entry(jmdict, "する", "", "to do"),
                    entry(jmdict, "為る", "する", "to do"),
                    entry(jmdict, "擦る", "する", "to rub"),
                    entry(jmdict, "分かる", "わかる", "to understand"),
                    entry(jmdict, "判る", "わかる", "to understand"),
                ),
            ),
        )

        assertEquals(
            listOf("する" to listOf("為る"), "擦る" to emptyList(), "分かる" to emptyList(), "判る" to emptyList()),
            groups.map { it.expression to it.otherReadings },
        )
    }

    @Test
    fun entriesWithoutAReadingJoinTheSameWordFromAnotherDictionary_inDictionaryOrder() {
        // Moved to the top of the Dictionaries screen.
        val wiktionary = DictionaryEntity(
            id = 3, title = "wty-ja-ja", revision = "1", formatVersion = 3, importedAt = 0, priority = -1,
        )
        val result = LookupResult(
            listOf(
                entry(wiktionary, "杞憂", "", "取り越し苦労"),
                entry(jmdict, "杞憂", "きゆう", "needless anxiety"),
                entry(wiktionary, "猫又", "", "猫の妖怪"),
            ),
        )

        val groups = LookupGroups.from(result)

        assertEquals(listOf("杞憂" to "きゆう", "猫又" to ""), groups.map { it.expression to it.reading })
        assertEquals(listOf("wty-ja-ja", "JMdict"), groups.first().sections.map { it.dictionaryTitle })
    }

    @Test
    fun kanjiRepeatedAsTheReadingIsNone() {
        val groups = LookupGroups.from(
            LookupResult(listOf(entry(jmdict, "正面衝突", "しょうめんしょうとつ", "head-on collision"), entry(jmdict, "正面衝突", "正面衝突", "正面からぶつかること"))),
        )

        assertEquals(listOf("正面衝突" to "しょうめんしょうとつ"), groups.map { it.expression to it.reading })
    }

    @Test
    fun aWordFoundByItsFuriganaUnderOtherKanjiIsToldFromItsOwnSpelling() {
        fun of(expression: String, source: String) = LookupGroups.from(LookupResult(listOf(entry(jmdict, expression, "すすむ", "to advance").copy(source = source)))).single()
        assertEquals(true, LookupGroups.otherKanji(of("進む", "勧まない")))
        assertEquals(listOf(false, false), listOf("進まない", "すすまない").map { LookupGroups.otherKanji(of("進む", it)) })
    }

    @Test
    fun aWordWithoutAReadingKeepsItsRank() {
        val meta = WordMeta(frequencies = listOf(Frequency("Jiten", "7", 7.0)), pitches = listOf(1))
        val groups = LookupGroups.from(LookupResult(listOf(entry(jmdict, "正面衝突", "正面衝突", "正面からぶつかること")), meta = mapOf(metaKey("正面衝突", "正面衝突") to meta)))

        assertEquals("" to meta.frequencies, groups.single().let { it.reading to it.frequencies })
        assertEquals(emptyList<Int>(), groups.single().pitches)
    }

    @Test
    fun splitSensesAreNumbered_theSpellingListIsLeftOut_andWordClassesBecomeTags() {
        fun term(tags: String, glossary: String) = TermEntity(
            id = nextId++, dictionaryId = 1, expression = "あっさり", reading = "あっさり", definitionTags = tags,
            rules = "", score = 0.0, glossary = Glossary.plain(glossary), sequence = 1, termTags = null,
        )
        val lines = LookupGroups.lines(
            listOf(
                term("1 adv vs", """["easily", "readily"]"""),
                term("2 adv", """["lightly"]"""),
                term("forms", """["あっさり（★）", "アッサリ"]"""),
            ),
        )

        assertEquals(
            listOf(
                "1." to listOf(GlossItem.Tag("adv"), GlossItem.Tag("vs"), GlossItem.Text("easily")),
                null to listOf(GlossItem.Text("readily")),
                "2." to listOf(GlossItem.Tag("adv"), GlossItem.Text("lightly")),
            ),
            lines.map { it.marker to it.items },
        )
    }

    @Test
    fun grammarWordsAreParticlesAuxiliariesAndTheCopula_notWordsWithAContentClass() {
        fun group(vararg tags: String) = LookupGroup(
            expression = "x",
            reading = "x",
            source = "x",
            inflections = emptyList(),
            sections = listOf(
                DictionarySection(
                    dictionaryTitle = "Jitendex",
                    senses = emptyList(),
                    lines = listOf(GlossLine(tags.map(GlossItem::Tag) + GlossItem.Text("meaning"))),
                ),
            ),
        )

        assertEquals(true, LookupGroups.isGrammarWord(group("particle")))
        assertEquals(true, LookupGroups.isGrammarWord(group("copula", "auxiliary verb")))
        assertEquals(true, LookupGroups.isGrammarWord(group("auxiliary adjective", "suffix")))
        assertEquals(true, LookupGroups.isGrammarWord(group("prt")))
        // Jitendex's short label for た.
        assertEquals(true, LookupGroups.isGrammarWord(group("aux-verb")))
        assertEquals(false, LookupGroups.isGrammarWord(group("noun (common) (futsuumeishi)")))
        assertEquals(false, LookupGroups.isGrammarWord(group("noun", "particle")))
        assertEquals(false, LookupGroups.isGrammarWord(group("adv", "prt")))
        // い of a word not found, taken for いる.
        val rest = group("v1").copy(expression = "いる", reading = "いる", source = "い", inflections = listOf(Inflection.STEM))
        assertEquals(true, LookupGroups.isGrammarWord(rest))
        assertEquals(false, LookupGroups.isGrammarWord(rest.copy(source = "いた")))
        assertEquals(false, LookupGroups.isGrammarWord(group()))
    }

    @Test
    fun aLetterLeftOverInsideAWordIsNoWordMet() {
        fun leftover(sentence: String, at: Int, length: Int = 1) = LookupGroups.isLeftover(
            LookupGroup(expression = "血", reading = "ち", source = sentence.substring(at, at + length), inflections = emptyList(), sections = emptyList()), sentence, at,
        )
        assertEquals(true, leftover("木はしんちじゅう鳴く", 4))
        assertEquals("a particle after it", false, leftover("ああちが出た", 2))
        assertEquals("a particle before it", false, leftover("木のちじゅう", 2))
        assertEquals("after a space", false, leftover("赤い　ちです", 3))
        assertEquals("a word", false, leftover("木はしんちじゅう鳴く", 4, length = 2))
        assertEquals("a kanji", false, leftover("この木がある", 2))
    }

    @Test
    fun theStemIsOnlyShownWhenNothingElseWasUndone() {
        assertEquals(
            listOf(Inflection.POLITE, Inflection.PAST),
            LookupGroups.visibleInflections(listOf(Inflection.STEM, Inflection.POLITE, Inflection.PAST)),
        )
        assertEquals(listOf(Inflection.STEM), LookupGroups.visibleInflections(listOf(Inflection.STEM)))
    }

    @Test
    fun brief_keepsTheFirstThreeMeaningsWithoutExamples() {
        fun line(text: String, marker: String? = null, depth: Int = 1, style: GlossStyle = GlossStyle.GLOSS) =
            GlossLine(listOf(GlossItem.Text(text)), style, depth, marker)
        val lines = listOf(
            line("now", "①"),
            line("今更後悔しても無駄だ。", style = GlossStyle.EXAMPLE),
            line("It's no use regretting it now.", style = GlossStyle.TRANSLATION),
            line("Note: usually kana", style = GlossStyle.NOTE),
            line("afresh", "②"),
            line("sub-sense", "a.", depth = 2),
            line("again", "③"),
            line("fourth", "④"),
            line("its note", style = GlossStyle.NOTE),
        )
        assertEquals(
            listOf("now", "Note: usually kana", "afresh", "sub-sense", "again"),
            LookupGroups.brief(lines).map { (it.items.single() as GlossItem.Text).text },
        )
        // The word class of the first meaning left out goes with it.
        val tag = GlossLine(listOf(GlossItem.Tag("particle")), GlossStyle.GLOSS, 1, null)
        val withTag = listOf(tag) + lines.take(7) + tag + lines.drop(7)
        assertEquals(listOf(true) + List(5) { false }, LookupGroups.brief(withTag).map { it.items.single() is GlossItem.Tag })
        assertEquals("the fourth", 1, LookupGroups.leftOut(withTag))
        assertEquals(0, LookupGroups.leftOut(lines.take(7)))
        // Without markers, everything but the examples is the one meaning.
        assertEquals(1, LookupGroups.brief(listOf(line("a"), line("ex", style = GlossStyle.EXAMPLE))).size)
    }

    @Test
    fun shortTitle_dropsTheBracketedDate() {
        assertEquals("Jitendex.org", LookupGroups.shortTitle("Jitendex.org [2026-10-03]"))
        assertEquals("JMdict", LookupGroups.shortTitle("JMdict"))
        assertEquals("[x]", LookupGroups.shortTitle("[x]"))
    }

    @Test
    fun aWordIsUsuallyKanaWhenTaggedUk_orRankedInKana_andGathersItsWordClasses() {
        fun tagged(expression: String, reading: String, tags: String?, rules: String) =
            entry(jmdict, expression, reading, "x").let { it.copy(term = it.term.copy(definitionTags = tags, rules = rules)) }
        val result = LookupResult(
            listOf(
                tagged("事", "こと", "n uk", ""),
                tagged("食べる", "たべる", "v1 vt", "v1"),
                tagged("橋", "はし", "n", ""),
                tagged("時", "とき", null, ""),
            ),
            meta = mapOf(metaKey("時", "とき") to WordMeta(frequencies = listOf(Frequency("Jiten", "50\u32D5", 50.0)))),
        )

        val groups = LookupGroups.from(result).associateBy { it.expression }

        assertEquals(true, groups.getValue("事").usuallyKana)
        assertEquals(true, groups.getValue("時").usuallyKana)
        assertEquals(false, groups.getValue("橋").usuallyKana)
        assertEquals(WordClass.V1, groups.getValue("食べる").wordClasses)
        assertEquals(0, groups.getValue("橋").wordClasses)
    }

    @Test
    fun dictionarySectionComputesSensesAndLinesLazily() {
        var sensesCalls = 0
        var linesCalls = 0
        val section = DictionarySection(
            dictionaryTitle = "JMdict",
            computeSenses = {
                sensesCalls++
                listOf(Sense(listOf("cat")))
            },
            computeLines = {
                linesCalls++
                listOf(GlossLine(listOf(GlossItem.Text("cat"))))
            },
        )

        assertEquals(0, sensesCalls)
        assertEquals(0, linesCalls)
        assertEquals(listOf(Sense(listOf("cat"))), section.senses)
        assertEquals(listOf(Sense(listOf("cat"))), section.senses)
        assertEquals(1, sensesCalls)
        assertEquals(0, linesCalls)
        assertEquals(listOf(GlossLine(listOf(GlossItem.Text("cat")))), section.lines)
        assertEquals(listOf(GlossLine(listOf(GlossItem.Text("cat")))), section.lines)
        assertEquals(1, linesCalls)
        assertEquals(
            DictionarySection("JMdict", listOf(Sense(listOf("cat"))), listOf(GlossLine(listOf(GlossItem.Text("cat"))))),
            section,
        )
    }
}
