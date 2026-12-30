package app.honmani.reader.lookup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.dictionary.DictionaryFileFormat
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.GlossIndex
import app.honmani.reader.data.dictionary.LOOKUP_SQL_PLAN_CHECK
import app.honmani.reader.data.dictionary.TermDao
import app.honmani.reader.data.dictionary.TermEntity
import app.honmani.reader.data.dictionary.TermRuleKey
import app.honmani.reader.data.dictionary.index
import app.honmani.reader.data.dictionary.writeZip
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DictionaryLookupTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var database: HonmaniDatabase
    private lateinit var lookup: DictionaryLookup

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HonmaniDatabase::class.java,
        ).allowMainThreadQueries().build()
        lookup = DictionaryLookup(
            database.dictionaryDao(),
            database.termDao(),
            database.termMetaDao(),
            database.kanjiDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** Imports a format 3 dictionary; each row is expression, reading, rules, score, gloss. */
    private suspend fun install(title: String, vararg rows: List<Any>): Long {
        val bank = rows.withIndex().joinToString(",", "[", "]") { (i, row) ->
            val (expression, reading, rules, score, gloss) = row
            """["$expression","$reading","","$rules",$score,["$gloss"],${i + 1},""]"""
        }
        val files = mapOf("index.json" to index(title), "term_bank_1.json" to bank)
        return DictionaryImporter(database).import(writeZip(temp.root, files, "$title.zip")).id
    }

    private suspend fun jmdict() = install(
        "JMdict",
        listOf("食べる", "たべる", "v1", 10, "to eat"),
        listOf("食べ物", "たべもの", "", 5, "food"),
        listOf("書く", "かく", "v5", 10, "to write"),
        listOf("高い", "たかい", "adj-i", 10, "high"),
        listOf("猫", "ねこ", "", 10, "cat"),
        listOf("ねこ", "ねこ", "", 0, "cat (kana)"),
        listOf("帰る", "かえる", "v5", 10, "to return"),
        listOf("変える", "かえる", "v1", 10, "to change"),
        listOf("来る", "くる", "vk", 10, "to come"),
        listOf("勉強", "べんきょう", "vs", 10, "study"),
    )

    @Test
    fun aWordWrittenAsSpokenIsFoundAsItsUsualForm() = runTest {
        install("JMdict", listOf("一日", "いちにち", "", 10, "one day"), listOf("一日中", "いちにちじゅう", "", 10, "all day long"))
        assertEquals("一日", lookup.lookup("いちんちその木の").headwords().first())
        val whole = lookup.lookup("いちんちじゅう小鳥の")
        assertEquals("一日中", whole.headwords().first())
        assertEquals(7, whole.matchedLength)
    }

    private fun LookupResult.headwords() = entries.map { it.term.expression }

    @Test
    fun aRankShowsWithHash_aCountDoesNot() {
        assertEquals("#395", Frequency("Jiten", "395", 395.0).badge)
        assertEquals("Jiten #395", Frequency("Jiten", "395", 395.0).label)
        assertEquals("4242", Frequency("My freq", "4242㋕", null).badge)
        assertEquals("My freq 4242", Frequency("My freq", "4242㋕", null).label)
    }

    @Test
    fun frequencyRanksTheCommonWordFirst_andPitchAndFrequencyReachTheGroups() = runTest {
        jmdict()
        // かえる by reading: 帰る and 変える tie on everything a dictionary of terms says.
        val files = mapOf(
            "index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""),
            "term_meta_bank_1.json" to """[
                ["帰る","freq",{"reading":"かえる","frequency":{"value":300,"displayValue":"300"}}],
                ["変える","freq",{"reading":"かえる","frequency":{"value":200,"displayValue":"200"}}],
                ["変える","freq",{"reading":"かわる","frequency":{"value":1,"displayValue":"1"}}]
            ]""",
        )
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))
        val pitch = temp.newFile("accents.txt").apply { writeText("帰る\tかえる\t1\n変える\tかえる\t0\nそれ\t\t1\n") }
        DictionaryImporter(database).import(pitch, DictionaryFileFormat.KANJIUM_ACCENTS)

        val result = lookup.lookup("かえる")

        assertEquals(listOf("変える", "帰る"), result.headwords().take(2))
        val groups = LookupGroups.from(result)
        assertEquals(listOf(Frequency("Jiten", "200", 200.0)), groups[0].frequencies)
        assertEquals(listOf(0), groups[0].pitches)
        assertEquals(listOf(1), groups[1].pitches)
        // The word, not the call the list means.
        assertEquals(listOf(0), lookup.pitches("それ", "それ"))
    }

    @Test
    fun aWordInKanaTakesThePitchItsEntryHasInKanji_unlessItsFormsDisagree() = runTest {
        fun term(expression: String, reading: String, sequence: Int) =
            "[\"$expression\",\"$reading\",\"\",\"\",1,[\"x\"],$sequence,\"\"]"
        val bank = listOf(
            term("しかし", "しかし", 7), term("然し", "しかし", 7), term("併し", "しかし", 7),
            term("はし", "はし", 8), term("箸", "はし", 8), term("端", "はし", 8), term("橋", "はし", 9),
        ).joinToString(",", "[", "]")
        DictionaryImporter(database).import(writeZip(temp.root, mapOf("index.json" to index("JMdict"), "term_bank_1.json" to bank), "seq.zip"))
        val pitch = temp.newFile("accents.txt").apply { writeText("然し\tしかし\t2\n箸\tはし\t1\n端\tはし\t0\n") }
        DictionaryImporter(database).import(pitch, DictionaryFileFormat.KANJIUM_ACCENTS)

        assertEquals(listOf(2), lookup.pitches("しかし", "しかし"))
        assertEquals(listOf(2), LookupGroups.from(lookup.lookup("しかし")).first().pitches)
        assertEquals(emptyList<Int>(), lookup.pitches("はし", "はし"))
        assertEquals("another word that sounds the same", emptyList<Int>(), lookup.pitches("橋", "はし"))
    }

    @Test
    fun aFrequencyDictionaryAloneFindsNothing() = runTest {
        val files = mapOf("index.json" to index("Jiten"), "term_meta_bank_1.json" to """[["猫","freq",5]]""")
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))

        assertFalse(lookup.lookup("猫").dictionariesAvailable)
    }

    @Test
    fun namesRankBelowOrdinaryWordsOfTheSameMatch_evenWhenInstalledFirst() = runTest {
        // Installed first, so it is the first dictionary on the Dictionaries screen.
        install(
            "JMnedict [2026-10-30]",
            listOf("猫", "ねこ", "surname", 0, "Neko (surname)"),
            listOf("猫田", "ねこた", "surname", 0, "Nekota (surname)"),
        )
        jmdict()

        val same = lookup.lookup("猫です")
        assertEquals(listOf("猫", "猫"), same.headwords())
        assertEquals(listOf("JMdict", "JMnedict [2026-10-30]"), same.entries.take(2).map { it.dictionary.title })

        // A longer match is still the longer match, and a word that is only a name is found.
        assertEquals("猫田", lookup.lookup("猫田です").entries.first().term.expression)
        assertEquals("猫田", lookup.lookup("猫田").entries.first().term.expression)
        assertEquals(listOf(true), LookupGroups.from(lookup.lookup("猫田")).filter { it.expression == "猫田" }.map { it.isName })
        assertFalse(LookupGroups.from(lookup.lookup("猫")).first().isName)
    }

    @Test
    fun countedThingsAreNotSomebodysName() = runTest {
        install(
            "JMnedict [2026-10-30]",
            listOf("四五人", "よごと", "given", 0, "Yogoto (given name)"),
            listOf("五十嵐", "いがらし", "surname", 0, "Igarashi (surname)"),
        )
        install("JMdict", listOf("四五", "しご", "adv", 0, "four or five"), listOf("五十", "ごじゅう", "num", 0, "fifty"))

        assertEquals("四五", lookup.lookup("四五人の男").entries.first().term.expression)
        assertEquals("五十嵐", lookup.lookup("五十嵐さん").entries.first().term.expression)
    }

    @Test
    fun frequenciesOfSavedWordsComeFromTheFirstFrequencyDictionaryInOneBatch() = runTest {
        // Nothing installed, or only definitions: nothing to show.
        assertEquals(emptyMap<String, Frequency>(), lookup.frequencies(listOf("猫" to "ねこ")))
        jmdict()
        assertEquals(emptyMap<String, Frequency>(), lookup.frequencies(listOf("猫" to "ねこ")))

        val files = mapOf(
            "index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""),
            "term_meta_bank_1.json" to """[
                ["猫","freq",{"reading":"ねこ","frequency":{"value":727,"displayValue":"727"}}],
                ["帰る","freq",{"reading":"かえる","frequency":{"value":300,"displayValue":"300"}}]
            ]""",
        )
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))

        val found = lookup.frequencies(listOf("猫" to "ねこ", "猫" to "ねこ", "犬" to "いぬ", "帰る" to "かえる"))

        assertEquals(setOf(metaKey("猫", "ねこ"), metaKey("帰る", "かえる")), found.keys)
        assertEquals("727", found.getValue(metaKey("猫", "ねこ")).display)
        assertEquals("#300", "#" + found.getValue(metaKey("帰る", "かえる")).display)
        // A reading the dictionary gives for another reading says nothing.
        assertEquals(emptyMap<String, Frequency>(), lookup.frequencies(listOf("猫" to "びょう")))
    }

    @Test
    fun deinflectsTheLongestMatch() = runTest {
        jmdict()

        val result = lookup.lookup("食べさせられなかった。名前は")

        val first = result.entries.first()
        assertEquals("食べる", first.term.expression)
        assertEquals("食べさせられなかった", first.source)
        assertEquals(10, result.matchedLength)
        assertEquals(
            listOf(Inflection.CAUSATIVE, Inflection.POTENTIAL_OR_PASSIVE, Inflection.NEGATIVE, Inflection.PAST),
            first.inflections,
        )
    }

    @Test
    fun longerMatchesComeFirst() = runTest {
        jmdict()

        val result = lookup.lookup("食べ物を買う")

        // 食べ物 (3 chars) before 食べる from the stem 食べ (2 chars).
        assertEquals(listOf("食べ物", "食べる"), result.headwords())
        assertEquals(listOf(Inflection.STEM), result.entries[1].inflections)
    }

    @Test
    fun wordClassMustFitTheDeinflection() = runTest {
        jmdict()

        // かえった is the past of a godan verb: 帰る (v5) fits, 変える (v1) does not. (The prefix
        // かえ can still be the stem of 変える, a shorter match.)
        val result = lookup.lookup("かえった")

        val full = result.entries.filter { it.source == "かえった" }
        assertEquals(listOf("帰る"), full.map { it.term.expression })
        assertFalse(full.single().matchedExpression)
        assertEquals("帰る", result.entries.first().term.expression)
    }

    @Test
    fun aPolitePastRanksAboveTheSameTextReadAsAShortCausative() = runTest {
        // Word classes and scores as in JMdict: しました is する + ました, not the past of 占ます,
        // the short causative of the archaic 占む (fewer steps, but a rare form).
        install(
            "JMdict",
            listOf("占む", "しむ", "v5", -200, "to occupy"),
            listOf("する", "する", "vs", 999800, "to do"),
            listOf("忌む", "いむ", "v5", -200, "to avoid"),
            listOf("いる", "いる", "v1", 999800, "to be"),
        )

        val suru = lookup.lookup("しました").entries.filter { it.source == "しました" }
        assertEquals(listOf("する", "占む"), suru.map { it.term.expression })
        assertEquals(listOf(Inflection.STEM, Inflection.POLITE, Inflection.PAST), suru.first().inflections)
        assertEquals("いる", lookup.lookup("いました").entries.first().term.expression)
    }

    /** Jiten's ranks: ㋕ marks the rank of the word written in kana. */
    private suspend fun jiten(vararg rows: Triple<String, String, String>) {
        val bank = rows.joinToString(",", "[", "]") { (expression, reading, display) ->
            """["$expression","freq",{"reading":"$reading","frequency":{"value":${display.trimEnd('㋕')},"displayValue":"$display"}}]"""
        }
        val files = mapOf("index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""), "term_meta_bank_1.json" to bank)
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))
    }

    /** A lookup that knows the words of a text: [split] is the text with | between them. */
    private suspend fun splitLookup(split: String): List<Pair<String, String>> {
        val ends = split.split('|').runningFold(0) { at, word -> at + word.length }.drop(1)
        val lookup = DictionaryLookup(
            database.dictionaryDao(), database.termDao(), database.termMetaDao(), database.kanjiDao(), wordEnds = { ends },
        )
        return lookup.lookup(split.replace("|", "")).entries.map { it.term.expression to it.source }
    }

    @Test
    fun aMatchByReadingDoesNotRunOverTheFirstWord() = runTest {
        install(
            "JMdict",
            listOf("は", "は", "", 10, "topic"),
            listOf("波動", "はどう", "n", 10, "wave"),
            listOf("俺", "おれ", "", 10, "I"),
            listOf("俺ら", "おれら", "", 5, "we"),
            listOf("それ", "それ", "", 10, "that"),
            listOf("それに", "それに", "", 10, "besides"),
            listOf("その", "その", "", 10, "that"),
            listOf("その事", "そのこと", "", 10, "that matter"),
        )
        assertEquals("は" to "は", splitLookup("は|どう").first())
        assertEquals("俺" to "俺", splitLookup("俺|から").first())
        // Written like that in the dictionary: a phrase.
        assertEquals("それに" to "それに", splitLookup("それ|に").first())
        assertEquals("その" to "その", splitLookup("その|事実").first())
        // Nothing known about the words: the longest match, as before.
        assertEquals("波動" to "はどう", first("はどう"))
    }

    @Test
    fun anEndingStopsBeforeTheNextWord() = runTest {
        install(
            "JMdict",
            listOf("なくす", "なくす", "v5", 10, "to lose"),
            listOf("連れる", "つれる", "v1", 10, "to take along"),
            listOf("役立つ", "やくだつ", "v5", 10, "to be useful"),
            listOf("知らない", "しらない", "adj-i", 10, "unknown"),
            listOf("知る", "しる", "v5", 10, "to know"),
        )
        assertEquals("なくす" to "なくした", first("なくしたらしい"))
        assertEquals("なくす" to "なくしたら", first("なくしたら困る"))
        assertEquals("連れる" to "連れて", first("連れていらっしゃい"))
        assertEquals("連れる" to "連れてい", first("連れています").let { it.first to it.second.take(4) })
        assertEquals("役立つ" to "役立つ", first("役立つために"))
        assertEquals("知る" to "知らなかった", first("知らなかった"))
    }

    @Test
    fun aReadingDoesNotJoinAParticleAndAKatakanaWord() = runTest {
        install(
            "JMdict",
            listOf("伸ばす", "のばす", "v5", 10, "to lengthen"),
            listOf("の", "の", "", 10, "of"),
            listOf("ペン", "ペン", "", 10, "pen"),
            listOf("ペン画", "ペンが", "", 10, "pen drawing"),
            listOf("格好いい", "かっこいい", "adj-i", 10, "cool"),
        )
        assertEquals("の" to "の", first("のバスは"))
        assertEquals("ペン" to "ペン", first("ペンがある"))
        assertEquals("格好いい" to "カッコいい", first("カッコいい"))
    }

    @Test
    fun aPlaceAndItsParticle_areNotTheOldWordForNine() = runTest {
        install("JMdict", listOf("九", "ここの", "n", 10, "nine"), listOf("ここの", "ここの", "n", 10, "nine"), listOf("ここ", "ここ", "n", 10, "here"))
        assertEquals("ここ" to "ここ", splitLookup("ここ|の|やり方").first())
    }

    @Test
    fun aNamesakeInKanaStandsBehindTheEverydayWord() = runTest {
        install("JMdict", listOf("こと", "こと", "", -100, "particle of a command"), listOf("事", "こと", "n", 100, "thing"))
        jiten(Triple("こと", "こと", "12㋕"), Triple("事", "こと", "12㋕"))
        assertEquals("事" to "こと", first("こと"))
    }

    @Test
    fun aKatakanaNameIsNoVerbThatSoundsLikeIt() = runTest {
        install(
            "JMdict",
            listOf("富む", "とむ", "v5", 10, "to be rich"),
            listOf("とむ", "とむ", "v5", 10, "to be rich, listed in kana"),
            listOf("駄目", "だめ", "adj-na", 10, "no good"),
            listOf("バカ", "ばか", "n", 10, "fool"),
        )
        jiten(Triple("富む", "とむ", "53430㋕"), Triple("とむ", "とむ", "53430㋕"), Triple("駄目", "だめ", "300㋕"))
        assertEquals(emptyList<Any>(), lookup.lookup("トムは").entries)
        assertEquals("とむ" to "とむ", first("とむ"))
        assertEquals("駄目" to "ダメ", first("ダメだ"))
        assertEquals("バカ" to "バカ", first("バカ"))
    }

    private suspend fun first(text: String) = lookup.lookup(text).entries.first().let { it.term.expression to it.source }

    @Test
    fun textInKanaShowsTheWordMostCommonInKana() = runTest {
        install(
            "JMdict",
            listOf("板", "いた", "n", 10, "board"),
            listOf("居る", "いる", "v1", 10, "to be"),
            listOf("なう", "なう", "v5", 10, "to twist"),
            listOf("成る", "なる", "v5", 10, "to become"),
            listOf("軟化", "なんか", "n", 10, "softening"),
            listOf("なんか", "なんか", "", 10, "things like"),
            listOf("此", "これ", "", 10, "this (rare)"),
            listOf("或る", "ある", "", 10, "a certain"),
            listOf("或る", "わくる", "", 10, "invented reading"),
        )
        assertEquals("板" to "いた", first("いた"))
        jiten(
            Triple("板", "いた", "5594"), Triple("板", "いた", "10729㋕"),
            Triple("居る", "いる", "37㋕"), Triple("居る", "いる", "3276"),
            Triple("なう", "なう", "36734㋕"),
            Triple("成る", "なる", "19㋕"), Triple("成る", "なる", "9472"),
            Triple("軟化", "なんか", "31834"), Triple("軟化", "なんか", "36224㋕"),
            Triple("なんか", "なんか", "118814㋕"),
            Triple("或る", "ある", "609㋕"), Triple("或る", "ある", "53389"), Triple("或る", "わくる", "20000"),
        )

        assertEquals("居る" to "いた", first("いた"))
        assertEquals("成る" to "なって", first("なって"))
        // Automatic counts miss words like なんか: the entry written so comes first.
        assertEquals("なんか" to "なんか", first("なんか"))
        // In kanji, the rank in kana does not count.
        assertEquals("板" to "板", first("板"))
        assertEquals("わくる", lookup.lookup("或る").entries.first().term.reading)
    }

    @Test
    fun aMatchThatEndsInsideTheNextWordRanksBelowTheShorterOnes() = runTest {
        install(
            "JMdict",
            listOf("事", "こと", "n", 10, "thing"),
            listOf("琴柱", "ことじ", "n", 10, "bridge of a koto"),
            listOf("もの", "もの", "n", 10, "thing"),
            listOf("もので", "もので", "", 10, "because"),
            listOf("無い", "ない", "adj-i", 10, "not"),
            listOf("飲む", "のむ", "v5", 10, "to drink"),
            listOf("何処", "どこ", "n", 10, "where"),
            listOf("どこか", "どこか", "n", 10, "somewhere"),
            listOf("居る", "いる", "v1", 10, "to be"),
            listOf("いたこ", "いたこ", "n", 10, "medium"),
            listOf("蛸", "たこ", "n", 10, "octopus"),
            listOf("た", "た", "aux-v", 10, "past"),
            listOf("先生", "せんせい", "n", 10, "teacher"),
            listOf("先", "さき", "n", 10, "tip"),
        )

        assertEquals("事" to "こと", first("ことじゃない"))
        assertEquals("琴柱" to "ことじ", first("ことじが"))
        assertEquals("もの" to "もの", first("ものですが"))
        assertEquals("もので" to "もので", first("もので、"))
        // The same entry over the part that is its own.
        assertEquals("無い" to "ない", first("ないでしょう"))
        assertEquals("飲む" to "飲んで", first("飲んですぐ"))
        assertEquals("何処" to "どこ", first("どこから"))
        assertEquals("どこか" to "どこか", first("どこからしい"))
        assertEquals("居る" to "いた", first("いたこと"))
        // A tap on the た of 見たこと: the past ending, not 蛸 running into こと.
        assertEquals("た" to "た", first("たことがある"))
        assertEquals("先生" to "先生", first("先生ー"))
    }

    @Test
    fun inKanaAParticleBeforeACommonWordBeatsARareLongerMatch() = runTest {
        install(
            "JMdict",
            listOf("は", "は", "", 10, "topic marker"),
            listOf("浜", "はま", "n", 10, "beach"),
            listOf("未だ", "まだ", "", 10, "still"),
            listOf("だ", "だ", "", 10, "be"),
            listOf("が", "が", "", 10, "subject marker"),
            listOf("害", "がい", "n", 10, "harm"),
            listOf("居る", "いる", "v1", 10, "to be"),
            listOf("に", "に", "", 10, "to"),
            listOf("兄", "にい", "n", 10, "older brother"),
            listOf("行く", "いく", "v5", 10, "to go"),
            listOf("も", "も", "", 10, "also"),
            listOf("もう", "もう", "", 10, "already"),
            listOf("臼", "うす", "n", 10, "mortar"),
            listOf("直ぐ", "すぐ", "", 10, "soon"),
            listOf("橋", "はし", "n", 10, "bridge"),
            listOf("為る", "する", "vs", 10, "to do"),
            listOf("を", "を", "", 10, "object marker"),
            listOf("庭", "にわ", "n", 10, "garden"),
            listOf("鶏", "にわとり", "n", 10, "chicken"),
            listOf("鳥", "とり", "n", 10, "bird"),
        )
        // Without ranks the longest match comes first, as in Yomitan.
        assertEquals("浜" to "はま", first("はまだ学校に"))
        jiten(
            Triple("は", "は", "2㋕"), Triple("浜", "はま", "5000"), Triple("未だ", "まだ", "150㋕"),
            Triple("だ", "だ", "4㋕"), Triple("が", "が", "3㋕"), Triple("害", "がい", "3000"),
            Triple("居る", "いる", "37㋕"), Triple("に", "に", "5㋕"), Triple("兄", "にい", "8000"),
            Triple("行く", "いく", "60㋕"), Triple("も", "も", "6㋕"), Triple("もう", "もう", "30㋕"),
            Triple("臼", "うす", "20000"), Triple("直ぐ", "すぐ", "200㋕"), Triple("橋", "はし", "2000"),
            Triple("為る", "する", "10㋕"), Triple("を", "を", "1㋕"), Triple("庭", "にわ", "4000"),
            Triple("鶏", "にわとり", "9000"), Triple("鳥", "とり", "3000"),
        )

        // 私はまだ is は + まだ, not 浜 + だ; 彼がいた, 町にいく the same.
        assertEquals("は" to "は", first("はまだ学校に"))
        assertEquals("が" to "が", first("がいたので"))
        assertEquals("に" to "に", first("にいく。"))
        // The longer match stays first when the split is less likely, or nothing runs past its end.
        assertEquals("もう" to "もう", first("もうすぐ"))
        assertEquals("橋" to "はし", first("はしをわたる"))
        assertEquals("鶏" to "にわとり", first("にわとりが"))
    }

    /** Counts the term queries a lookup makes. */
    private class CountingTermDao(private val terms: TermDao) : TermDao by terms {
        var queries = 0
        var fullLoads = 0

        override suspend fun findByExpressionOrReading(texts: List<String>): List<TermEntity> {
            queries++
            return terms.findByExpressionOrReading(texts)
        }

        override suspend fun findByExpressionAndReading(
            expressionTexts: List<String>,
            readingTexts: List<String>,
        ): List<TermEntity> {
            queries++
            return terms.findByExpressionAndReading(expressionTexts, readingTexts)
        }

        override suspend fun findByExpression(expressionTexts: List<String>): List<TermEntity> {
            queries++
            return terms.findByExpression(expressionTexts)
        }

        override suspend fun ruleKeysByExpressionAndReading(
            expressionTexts: List<String>,
            readingTexts: List<String>,
        ): List<TermRuleKey> {
            queries++
            return terms.ruleKeysByExpressionAndReading(expressionTexts, readingTexts)
        }

        override suspend fun ruleKeysByExpression(expressionTexts: List<String>): List<TermRuleKey> {
            queries++
            return terms.ruleKeysByExpression(expressionTexts)
        }

        override suspend fun findByIds(ids: List<Long>): List<TermEntity> {
            fullLoads++
            return terms.findByIds(ids)
        }
    }

    @Test
    fun theWordsAfterEachKanaMatchAreFoundInOneQuery() = runTest {
        install(
            "JMdict",
            listOf("は", "は", "", 10, "topic marker"),
            listOf("浜", "はま", "n", 10, "beach"),
            listOf("未だ", "まだ", "", 10, "still"),
            listOf("だ", "だ", "", 10, "be"),
            listOf("が", "が", "", 10, "subject marker"),
            listOf("害", "がい", "n", 10, "harm"),
            listOf("居る", "いる", "v1", 10, "to be"),
        )
        jiten(
            Triple("は", "は", "2㋕"), Triple("浜", "はま", "5000"), Triple("未だ", "まだ", "150㋕"),
            Triple("だ", "だ", "4㋕"), Triple("が", "が", "3㋕"), Triple("害", "がい", "3000"),
            Triple("居る", "いる", "37㋕"),
        )
        val terms = CountingTermDao(database.termDao())
        val counted = DictionaryLookup(database.dictionaryDao(), terms, database.termMetaDao(), database.kanjiDao())

        // は and はま both match: the words after each (まだ, だ) decide, looked up together on light rows only.
        val result = counted.lookup("はまだ学校に")
        assertEquals("は" to "は", result.entries.first().let { it.term.expression to it.source })
        assertEquals(listOf("は", "浜"), result.entries.map { it.term.expression }.distinct())
        // Before a kanji a third, whether the kana are part of its word (きょ年).
        assertEquals(3, terms.queries)
        assertEquals(0, terms.fullLoads)

        terms.queries = 0
        terms.fullLoads = 0
        assertEquals("が" to "が", counted.lookup("がいたので").entries.first().let { it.term.expression to it.source })
        assertEquals(2, terms.queries)
        assertEquals(0, terms.fullLoads)

        // Kanji after the kana run ("学校") is not queried in nextWords, and nextWords loads no full rows.
        terms.queries = 0
        terms.fullLoads = 0
        assertEquals("浜" to "はま", counted.lookup("はま学校").entries.first().let { it.term.expression to it.source })
        assertEquals(3, terms.queries)
        assertEquals(0, terms.fullLoads)

        counted.warmUp()
    }

    @Test
    fun anEntryWithoutWordClassesBorrowsThoseOfTheSameWordInAnotherDictionary() = runTest {
        jmdict()
        install("Plain", listOf("食べる", "たべる", "", 1, "eat (plain)"))

        val full = lookup.lookup("食べた").entries.filter { it.source == "食べた" }

        assertTrue(full.any { it.dictionary.title == "Plain" && it.term.expression == "食べる" })
    }

    @Test
    fun anEntryWithoutWordClassesAloneMatchesOnlyUninflectedText() = runTest {
        install("Plain", listOf("食べる", "たべる", "", 1, "eat (plain)"))

        assertTrue(lookup.lookup("食べた").entries.none { it.term.expression == "食べる" })
        assertEquals(listOf("食べる"), lookup.lookup("食べる").headwords())
    }

    @Test
    fun aKanaWordOfADictionaryWithWordClassesBorrowsNone_andTheFirstDictionaryDecidesATie() = runTest {
        jiten(Triple("成る", "なる", "19㋕"), Triple("なる", "なる", "19㋕"))
        install("JMdict", listOf("成る", "なる", "v5", 10, "to become"), listOf("なる", "なる", "", 10, "that is in"))
        install("Monolingual", listOf("なる", "なる", "v5", 10, "to become (second dictionary)"))

        val full = lookup.lookup("なって").entries.filter { it.source == "なって" }

        assertEquals(
            listOf("JMdict" to "成る", "Monolingual" to "なる"),
            full.map { it.dictionary.title to it.term.expression },
        )
    }

    @Test
    fun politePastsTappedThemselvesAreMasuAndDesu() = runTest {
        jiten(Triple("増す", "ます", "2833㋕"), Triple("ます", "ます", "2833㋕"), Triple("です", "です", "16㋕"), Triple("弟子", "でし", "9000㋕"))
        install(
            "JMdict",
            listOf("増す", "ます", "v5", 10, "to increase"), listOf("ます", "ます", "", 10, "polite"),
            listOf("です", "です", "", 10, "to be (polite)"), listOf("弟子", "でし", "n", 10, "disciple"),
        )

        assertEquals("ます" to "ました", first("ました。"))
        assertEquals("です" to "でした", first("でした。"))
    }

    @Test
    fun suruNounsAndKuru() = runTest {
        jmdict()

        assertEquals("勉強", lookup.lookup("勉強しています").entries.first().term.expression)
        assertEquals("勉強しています", lookup.lookup("勉強しています").entries.first().source)
        assertEquals("来る", lookup.lookup("来なかった").entries.first().term.expression)
    }

    @Test
    fun katakanaIsAlsoLookedUpAsHiragana_andWrittenFormsRankFirst() = runTest {
        jmdict()

        val result = lookup.lookup("ネコが")

        // ねこ matches the written form of ねこ but only the reading of 猫.
        assertEquals(listOf("ねこ", "猫"), result.headwords())
        assertEquals("ネコ", result.entries.first().source)
    }

    @Test
    fun dictionaryPriorityThenScoreOrderEqualMatches() = runTest {
        jmdict()
        val second = install("Second", listOf("猫", "ねこ", "", 99, "neko"))
        database.openHelper.writableDatabase.execSQL("UPDATE dictionary SET priority = 1 WHERE id = $second")

        val result = lookup.lookup("猫")

        assertEquals(listOf("JMdict", "Second"), result.entries.map { it.dictionary.title })
    }

    @Test
    fun furiganaRanksTheEntryWithThatReadingFirst() = runTest {
        install(
            "JMdict",
            listOf("今日", "きょう", "", 10, "today"),
            listOf("今日", "こんにち", "", 5, "nowadays"),
        )

        assertEquals("きょう", lookup.lookup("今日は").entries.first().term.reading)
        val result = lookup.lookup("今日は", ruby = listOf(RubySpan(0, 2, "こんにち")))
        assertEquals(listOf("こんにち", "きょう"), result.entries.map { it.term.reading })
        assertEquals(listOf(true, false), result.entries.map { it.matchesFurigana })
    }

    @Test
    fun furiganaPicksTheReadingOfAnInflectedWord() = runTest {
        install(
            "JMdict",
            listOf("行く", "いく", "v5", 10, "to go"),
            listOf("行う", "おこなう", "v5", 10, "to carry out"),
        )

        assertEquals("行く", lookup.lookup("行った").headwords().first())
        val result = lookup.lookup("行った", ruby = listOf(RubySpan(0, 1, "おこな")))
        assertEquals(listOf("行う", "行く"), result.headwords())
        assertEquals("行った", result.entries.first().source)
    }

    @Test
    fun aLongerMatchTheFuriganaContradictsRanksBelowOneItAgreesWith() = runTest {
        install(
            "JMdict",
            listOf("誰", "だれ", "", 10, "who"),
            listOf("誰が", "たが", "", 10, "whose (archaic)"),
            listOf("上", "うえ", "", 10, "above"),
            listOf("上野", "こうずけ", "", 10, "Kōzuke"),
        )

        assertEquals(listOf("誰が", "誰"), lookup.lookup("誰が来た").headwords())
        val who = lookup.lookup("誰が来た", ruby = listOf(RubySpan(0, 1, "だれ")))
        assertEquals(listOf("誰", "誰が"), who.headwords())
        assertEquals(1, who.matchedLength)

        // With no entry agreeing (a name read うえの), the longest match still comes first.
        val ueno = lookup.lookup("上野に", ruby = listOf(RubySpan(0, 2, "うえの")))
        assertEquals("上野", ueno.headwords().first())
        assertEquals(2, ueno.matchedLength)
    }

    @Test
    fun furiganaOverPartOfALongerWordAgreesWithIt() = runTest {
        install(
            "JMdict",
            listOf("心", "こころ", "", 10, "heart"),
            listOf("心", "しん", "", 10, "core"),
            listOf("心持", "こころもち", "", 10, "feeling"),
            listOf("心持ち", "こころもち", "", 10, "feeling"),
            listOf("持", "じ", "", 10, "holding"),
        )

        // 心持は with こころ over 心 only: the furigana is the start of 心持's reading.
        val heart = lookup.lookup("心持は", ruby = listOf(RubySpan(0, 1, "こころ")))
        assertEquals("心持", heart.headwords().first())
        assertEquals(2, heart.matchedLength)
        assertTrue(heart.entries.first().matchesFurigana)
        assertEquals("心", heart.entries.last().term.expression)
        assertEquals("しん", heart.entries.last().term.reading)
        // A tap on 持 scans from 持, as in Yomitan: 心持 starts before it.
        assertEquals(listOf("持"), lookup.lookup("持は").headwords())
    }

    @Test
    fun disabledDictionariesAreSkipped() = runTest {
        val id = jmdict()
        database.dictionaryDao().setEnabled(id, false)

        assertEquals(emptyList<LookupEntry>(), lookup.lookup("猫").entries)
    }

    @Test
    fun noMatchGivesAnEmptyResult() = runTest {
        jmdict()

        val result = lookup.lookup("ゑゐ")

        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.matchedLength)
    }

    @Test
    fun lookupQueryUsesTheIndexes() {
        val plan = database.query(LOOKUP_SQL_PLAN_CHECK, null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("detail"))) }
        }.joinToString("\n")

        assertTrue(plan, plan.contains("index_term_expression"))
        assertTrue(plan, plan.contains("index_term_reading"))
        assertFalse(plan, Regex("""SCAN (TABLE )?term\b(?! USING)""").containsMatchIn(plan))
    }

    @Test
    fun kanjiComeFromTheFirstKanjiDictionary_andOnlyForKanji() = runTest {
        suspend fun installKanji(title: String, meaning: String): Long {
            val bank = """[["食","ショク","た.べる","jouyou",["$meaning"],{"strokes":"9","grade":"2","freq":"328"}]]"""
            val files = mapOf("index.json" to index(title), "kanji_bank_1.json" to bank)
            return DictionaryImporter(database).import(writeZip(temp.root, files, "$title.zip")).id
        }
        val first = installKanji("KANJIDIC", "eat")
        installKanji("Other kanji", "meal")
        database.dictionaryDao().setEnabledAndPriority(first, enabled = true, priority = -1)

        val kanji = lookup.kanji("食べ物を食べる")

        assertEquals(setOf("食"), kanji.keys)
        val info = kanji.getValue("食")
        assertEquals(listOf("eat"), info.meanings)
        assertEquals(listOf("ショク"), info.onyomi)
        assertEquals(listOf("た.べる"), info.kunyomi)
        assertEquals(9, info.strokes)
        assertEquals(KanjiInfo.Level.SCHOOL, info.level)
        assertEquals(328, info.frequency)
        assertEquals("KANJIDIC", info.dictionaryTitle)
        assertTrue(lookup.kanji("たべる々").isEmpty())

        database.dictionaryDao().setEnabled(first, false)
        assertEquals(listOf("meal"), lookup.kanji("食").getValue("食").meanings)
    }

    /** Pointer entries as Jitendex (link plus Yomitan's form-of item) and JMdict write them. */
    private suspend fun installWithPointers(title: String, jitendexStyle: Boolean): Long {
        val pointer = if (jitendexStyle) {
            """[{"type":"structured-content","content":{"tag":"div","content":["⟶",""" +
                """{"tag":"a","href":"?query=%E7%94%9F%E3%81%BE%E3%82%8C%E3%82%8B&wildcards=off","content":"生まれる"}]}},""" +
                """["生まれる",["redirected from 生れる"]]]"""
        } else {
            """[{"type":"structured-content","content":{"tag":"span","content":["⟶",""" +
                """{"tag":"a","href":"?query=生まれる&wildcards=off","content":"生まれる"}]}}]"""
        }
        val bank = """[
            ["生まれる","うまれる","","v1",200,["to be born"],1378690,""],
            ["産まれる","うまれる","","v1",99,["to be born (of a child)"],1378690,""],
            ["生れる","","","v1",-102,$pointer,-1378690,""],
            ["生れ","","","",-102,[{"type":"structured-content","content":{"tag":"a","href":"?query=missing","content":"missing"}}],-42,""],
            ["生","なま","","",10,["raw"],7,""]
        ]"""
        val files = mapOf("index.json" to index(title), "term_bank_1.json" to bank)
        return DictionaryImporter(database).import(writeZip(temp.root, files, "$title.zip")).id
    }

    @Test
    fun pointerEntriesShowTheWordTheyPointTo() = runTest {
        for (jitendexStyle in listOf(true, false)) {
            val id = installWithPointers(if (jitendexStyle) "Jitendex" else "JMdict", jitendexStyle)

            val result = lookup.lookup("生れた")

            val first = result.entries.first()
            assertEquals("生まれる", first.term.expression)
            assertEquals("うまれる", first.term.reading)
            assertEquals("生れた", first.source)
            assertEquals(listOf(Inflection.PAST), first.inflections)
            assertEquals("[\"to be born\"]", first.term.glossary.json)
            assertFalse(result.headwords().contains("生れる"))
            database.dictionaryDao().setEnabled(id, false)
        }
    }

    @Test
    fun aPointerWithoutItsTargetRanksBelowRealEntries() = runTest {
        installWithPointers("Jitendex", jitendexStyle = true)
        install("Other", listOf("生れ", "うまれ", "", 1, "birth"))

        val result = lookup.lookup("生れ")

        assertEquals(
            listOf("Other 生れ", "Jitendex 生まれる", "Jitendex 生れ"),
            result.entries.filter { it.source == "生れ" }.map { "${it.dictionary.title} ${it.term.expression}" },
        )
    }

    @Test
    fun formOfEntriesGiveWayToTheirLemma() = runTest {
        // As in the Japanese Wiktionary (wty): conjugated forms as entries that only name the lemma.
        val bank = """[
            ["食べる","たべる","","v1",0,["食物を口に入れる。"],0,""],
            ["食べた","食べた","non-lemma","v",0,[["食べる",["past"]]],0,""],
            ["ふん","ふん","","",0,["hmph"],0,""],
            ["ふふん","ふふん","non-lemma","",0,[["ふん",["reduplication"]]],0,""]
        ]"""
        val files = mapOf("index.json" to index("wty-ja-ja"), "term_bank_1.json" to bank)
        DictionaryImporter(database).import(writeZip(temp.root, files, "wty.zip"))

        val eaten = lookup.lookup("食べた")
        assertEquals(listOf("食べる"), eaten.headwords())
        assertEquals(listOf(Inflection.PAST), eaten.entries.single().inflections)

        // A lemma only the dictionary knows is still shown, for the whole form.
        val hmph = lookup.lookup("ふふん")
        assertEquals("ふん", hmph.headwords().first())
        assertEquals("ふふん", hmph.entries.first().source)
        assertFalse(hmph.headwords().contains("ふふん"))
    }

    /** Rows as in wty: conjugated forms point to every lemma spelled that way, whatever it is. */
    private suspend fun wty() {
        val bank = """[
            ["ある","ある","","v5",0,["存在する。"],0,""],
            ["ある","ある","","",0,["或る。"],0,""],
            ["あれ","あれ","non-lemma","",0,[["ある",["godan hypothetical"]],["ある",["imperative godan"]]],0,""],
            ["歩く","あるく","","v5",0,["足で進む。"],0,""],
            ["あるか","あるか","non-lemma","",0,[["歩く",["imperfective godan"]]],0,""],
            ["保護","ほご","","vs",0,["守ること。"],0,""],
            ["ほご","ほご","non-lemma","",0,[["保護",["transliteration"]]],0,""],
            ["いる","いる","","v5",0,["必要である。"],0,""]
        ]"""
        val files = mapOf("index.json" to index("wty-ja-ja"), "term_bank_1.json" to bank)
        DictionaryImporter(database).import(writeZip(temp.root, files, "wty.zip"))
    }

    @Test
    fun aConjugatedFormPointsOnlyToLemmasThatConjugateToIt() = runTest {
        wty()

        // あれ is the imperative of the verb, not a form of 或る.
        val are = lookup.lookup("あれ").entries
        assertEquals(listOf("存在する。", "或る。"), are.map { it.term.glossary.json.removeSurrounding("[\"", "\"]") })
        assertEquals(listOf(Inflection.IMPERATIVE), are.first().inflections)
        // The stem before another ending (あるかない) does not outrank ある before か, but stays listed.
        val aruka = lookup.lookup("あるか、").entries
        assertEquals("ある", aruka.first().source)
        assertEquals("歩く", aruka.last().term.expression)
        // Where the form really conjugates it is found as before.
        val arukanai = lookup.lookup("あるかない").entries.first()
        assertEquals("歩く", arukanai.term.expression)
        assertEquals(listOf(Inflection.NEGATIVE), arukanai.inflections)
        // Another spelling is no conjugated form.
        assertEquals("保護", lookup.lookup("ほごと").entries.first().term.expression)
    }

    @Test
    fun aKanaRankCountsForTheWordTheFirstDictionaryMeans() = runTest {
        install(
            "Jitendex",
            listOf("いる", "いる", "v1", 10, "to be"),
            listOf("言う", "いう", "v5", 10, "to say"),
        )
        wty()
        val files = mapOf(
            "index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""),
            "term_meta_bank_1.json" to """[
                ["いる","freq",{"reading":"いる","frequency":{"value":10,"displayValue":"10㋕"}}],
                ["言う","freq",{"reading":"いう","frequency":{"value":200,"displayValue":"200㋕"}}]
            ]""",
        )
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))

        // いった is 言う: the rank of いる says nothing about 要る.
        assertEquals("言う", lookup.lookup("いった").entries.first().term.expression)
        assertEquals("to be", lookup.lookup("いた").entries.first().term.glossary.json.removeSurrounding("[\"", "\"]"))
    }

    @Test
    fun repeatMarksVariationSelectorsAndWidthsAreNormalized() = runTest {
        install(
            "JMdict",
            listOf("こころ", "こころ", "", 10, "heart"),
            listOf("いすず", "いすず", "", 10, "Isuzu"),
            listOf("葛", "くず", "", 10, "kudzu"),
            listOf("ガラス", "がらす", "", 10, "glass"),
            listOf("居る", "いる", "v1", 10, "to be"),
        )

        val heart = lookup.lookup("こゝろ")
        assertEquals("こころ", heart.headwords().first())
        assertEquals("こゝろ", heart.entries.first().source)
        assertEquals("いすず", lookup.lookup("いすゞ").headwords().first())
        // The selector stays part of the matched text, so the mark covers it.
        val kudzu = lookup.lookup("葛󠄀の")
        assertEquals("葛", kudzu.headwords().first())
        assertEquals(3, kudzu.matchedLength)
        assertEquals("ガラス", lookup.lookup("ｶﾞﾗｽ").headwords().first())
        // ゐ of the old kana spelling.
        assertEquals("居る", lookup.lookup("ゐる").headwords().first())
    }

    @Test
    fun stretchedAndClippedWordsAreFound() = runTest {
        install(
            "JMdict",
            listOf("凄い", "すごい", "adj-i", 10, "amazing"),
            listOf("ねえ", "ねえ", "", 10, "hey"),
            listOf("ね", "ね", "", 5, "right?"),
            listOf("やば", "やば", "", 10, "yikes"),
            listOf("ラーメン", "らーめん", "", 10, "ramen"),
            listOf("らめん", "らめん", "", 10, "not a word"),
        )

        val amazing = lookup.lookup("すごーい！")
        assertEquals("凄い", amazing.headwords().first())
        assertEquals("すごーい", amazing.entries.first().source)
        assertEquals("凄い", lookup.lookup("すごぉい").headwords().first())
        val hey = lookup.lookup("ねぇ、")
        assertEquals("ねえ", hey.headwords().first())
        assertEquals("ねぇ", hey.entries.first().source)
        val yikes = lookup.lookup("やばっ！")
        assertEquals("やば", yikes.headwords().first())
        assertEquals("やばっ", yikes.entries.first().source)
        // っ before more kana is no clipped word.
        assertEquals("やば", lookup.lookup("やばっか").entries.first().source)
        // Katakana keeps its long-vowel mark.
        assertEquals(listOf("ラーメン"), lookup.lookup("ラーメン").headwords())
    }

    @Test
    fun katakanaAfterKanjiIsNotReadAsOkurigana() = runTest {
        install(
            "JMdict",
            listOf("赤", "あか", "", 10, "red"),
            listOf("赤い", "あかい", "adj-i", 10, "red"),
            listOf("赤する", "あかする", "vs", 10, "not a word"),
        )

        val result = lookup.lookup("赤シャツ")
        assertEquals(1, result.matchedLength)
        assertEquals("赤", result.headwords().first())
    }

    @Test
    fun extraOkuriganaOfOlderBooksIsDropped() = runTest {
        install(
            "JMdict",
            listOf("驚く", "おどろく", "v5", 10, "to be surprised"),
            listOf("見る", "みる", "v1", 10, "to see"),
            listOf("見える", "みえる", "v1", 10, "to be seen"),
            listOf("私", "わたし", "", 10, "I"),
            listOf("私か", "わたしか", "", 10, "not a word"),
        )

        val surprised = lookup.lookup("驚ろいて、")
        assertEquals("驚く", surprised.headwords().first())
        assertEquals("驚ろいて", surprised.entries.first().source)
        assertEquals(listOf(Inflection.TE), surprised.entries.first().inflections)
        // Only when nothing longer than the kanji matched.
        assertEquals("見える", lookup.lookup("見える").headwords().first())
        // A particle is no okurigana.
        assertEquals(listOf("私"), lookup.lookup("私はか").headwords())
    }

    @Test
    fun aKanjiOutsideTheBasicPlaneIsNoOkurigana() = runTest {
        // U+23041 is a kanji whose low 16 bits (U+3041) are a hiragana.
        install(
            "JMdict",
            listOf("私", "わたし", "", 10, "I"),
            listOf("私\uD84C\uDC41", "わたし", "", 10, "not a word"),
        )

        assertEquals(listOf("私"), lookup.lookup("私あ\uD84C\uDC41").headwords())
    }

    @Test
    fun furiganaThatOnlyVoicesTheWordsReadingNamesNoOtherWord() = runTest {
        install(
            "JMdict",
            listOf("太鼓", "たいこ", "", 10, "drum"),
            listOf("大根", "だいこ", "", 10, "radish"),
        )

        assertEquals("太鼓", lookup.lookup("太鼓の音", ruby = listOf(RubySpan(0, 2, "だいこ"))).headwords().first())
    }

    @Test
    fun furiganaThatIsNoReadingOfTheWordLooksUpTheWordItNames() = runTest {
        install(
            "JMdict",
            listOf("宅", "たく", "", 10, "house (formal)"),
            // A word written in kana and read like the furigana, before 家 in the dictionary.
            listOf("うち", "うち", "", 10, "emphasis prefix"),
            listOf("家", "うち", "", 10, "home"),
            listOf("失策", "しっさく", "vs", 10, "blunder"),
            listOf("仕舞う", "しまう", "v5", 10, "to finish"),
            listOf("島", "しま", "", 10, "island"),
            listOf("停車場", "ていしゃじょう", "", 10, "station"),
            listOf("ステーション", "ステーション", "", 10, "station"),
        )

        val station = lookup.lookup("停車場へ", ruby = listOf(RubySpan(0, 3, "ステーション")))
        assertEquals(listOf("ステーション", "停車場"), station.headwords())

        // Hiragana furigana over a kanji names a word written in kanji first.
        val home = lookup.lookup("宅へ", ruby = listOf(RubySpan(0, 1, "うち")))
        assertEquals(listOf("家", "うち", "宅"), home.headwords())
        assertEquals(listOf("宅", "宅", "宅"), home.entries.map { it.source })
        assertTrue(home.entries.first().matchesFurigana)

        // The kana after the base belong to the furigana's word: 失策った read しまった.
        val blunder = lookup.lookup("失策った", ruby = listOf(RubySpan(0, 2, "しま")))
        assertEquals("仕舞う", blunder.headwords().first())
        assertEquals("失策った", blunder.entries.first().source)
        assertFalse("島" in blunder.headwords())

        // Furigana that agrees with an entry looks up nothing more.
        val formal = lookup.lookup("宅へ", ruby = listOf(RubySpan(0, 1, "たく")))
        assertEquals(listOf("宅"), formal.headwords())
    }

    private suspend fun jitenRanks(vararg ranks: Pair<String, Int>) {
        val rows = ranks.joinToString(",", "[", "]") { (word, rank) -> """["$word","freq",$rank]""" }
        val files = mapOf(
            "index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""),
            "term_meta_bank_1.json" to rows,
        )
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))
    }

    private suspend fun searched(query: String) = LookupGroups.from(lookup.search(query), 50).map { it.expression }

    @Test
    fun searchFindsTheWordARomajiQuerySpellsFirst() = runTest {
        jmdict()
        jitenRanks("食べ物" to 50, "食べる" to 100, "猫" to 500)

        assertEquals("食べる", searched("taberu").first())
        assertEquals("食べる", searched("たべる").first())
        // Deinflected: 食べた is 食べる.
        assertEquals("食べる", searched("tabeta").first())
    }

    @Test
    fun searchShowsWordsStartingWithAHalfTypedSyllable_moreCommonFirst() = runTest {
        jmdict()
        jitenRanks("食べ物" to 50, "食べる" to 100, "猫" to 500)

        assertEquals(listOf("食べ物", "食べる"), searched("tab"))
        assertEquals(listOf("食べ物", "食べる"), searched("たb"))
        assertTrue(searched("t").containsAll(listOf("食べる", "高い")))
    }

    @Test
    fun searchFindsCatByItsReadingAndItsStart() = runTest {
        jmdict()
        jitenRanks("猫" to 500)

        assertEquals(listOf("猫", "ねこ"), searched("ねこ"))
        assertEquals(listOf("猫", "ねこ"), searched("neko"))
        assertEquals(listOf("猫", "ねこ"), searched("ne"))
        assertEquals("猫", searched("nek").first())
        assertEquals(listOf("猫"), searched("猫"))
    }

    @Test
    fun searchFindsRomajiWithUnwrittenLongVowels_belowExactMatches() = runTest {
        install(
            "JMdict",
            listOf("東京", "とうきょう", "", 10, "Tokyo"),
            listOf("時給", "じきゅう", "", 10, "hourly wage"),
            listOf("時", "とき", "", 10, "time"),
            listOf("通り", "とおり", "", 10, "street"),
            listOf("取り", "とり", "", 10, "taking"),
            listOf("鳥", "とり", "", 10, "bird"),
        )

        assertEquals("東京", searched("tokyo").first())
        assertEquals("時給", searched("jikyu").first())
        val tori = searched("tori")
        assertTrue(tori.toString(), tori.indexOf("通り") > maxOf(tori.indexOf("鳥"), tori.indexOf("取り")))
    }

    @Test
    fun englishSearchRanksTheQueryAsAGlossFirst_thenCommonWords_andRomajiKeepsWorking() = runTest {
        install(
            "JMdict",
            listOf("猫", "ねこ", "", 10, "cat (esp. the domestic cat)"),
            listOf("キャット", "キャット", "", 0, "cat"),
            listOf("三毛猫", "みけねこ", "", 5, "tortoiseshell cat"),
            listOf("猫車", "ねこぐるま", "", 5, "wheelbarrow (cat cart)"),
            listOf("食べる", "たべる", "v1", 10, "to eat"),
            listOf("食う", "くう", "v5", 10, "to eat (vulgar)"),
            listOf("食べ物", "たべもの", "", 5, "food; something to eat"),
        )
        // 猫車 is the most common, but only mentions a cat in brackets.
        jitenRanks("猫車" to 10, "食べ物" to 50, "食べる" to 100, "猫" to 500, "食う" to 2000, "三毛猫" to 8000, "キャット" to 20000)
        val glossIndex = GlossIndex(database)
        val english = DictionaryLookup(database.dictionaryDao(), database.termDao(), database.termMetaDao(), database.kanjiDao(), glossIndex)
        suspend fun searched(query: String) = LookupGroups.from(english.search(query), 50).map { it.expression }

        assertTrue(english.search("cat").englishPending)
        glossIndex.sync()
        assertFalse(english.search("cat").englishPending)

        assertEquals(listOf("猫", "キャット", "三毛猫", "猫車"), searched("cat"))
        assertEquals(listOf("食べる", "食う", "食べ物"), searched("eat"))
        assertEquals(listOf("食べる", "食う", "食べ物"), searched("to eat"))
        assertEquals(listOf("三毛猫"), searched("Tortoiseshell Cat"))
        // Romaji still spells words first; English matches come after.
        assertEquals("猫", searched("neko").first())
        assertEquals("食べる", searched("taberu").first())
        assertEquals(listOf("猫", "猫車"), searched("猫"))
    }

    @Test
    fun glossIndexFollowsTheInstalledDictionaries() = runTest {
        val id = jmdict()
        val glossIndex = GlossIndex(database)
        glossIndex.sync()
        assertEquals(listOf(id), glossIndex.indexed(listOf(id)))
        assertEquals(1, glossIndex.search("\"eat\"", listOf(id), 10).size)
        // No document lengths: nothing ranks by them, and they cost megabytes on a phone.
        val docsize = database.openHelper.readableDatabase
            .query("SELECT count(*) FROM sqlite_master WHERE name GLOB 'gloss_*_docsize'").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, docsize)

        database.dictionaryDao().delete(id)
        glossIndex.sync()
        assertTrue(glossIndex.indexed(listOf(id)).isEmpty())
    }

    @Test
    fun searchWithWildcards() = runTest {
        jmdict()

        assertEquals(setOf("食べる", "食べ物"), searched("食*").toSet())
        assertEquals(setOf("食べる", "食べ物", "高い"), searched("ta*").toSet())
        assertEquals(setOf("帰る", "来る"), searched("?る").toSet())
        assertEquals(listOf("勉強"), searched("*きょう"))
    }

    @Test
    fun aLargeDisabledDictionaryDoesNotCrowdOutWildcardResults() = runTest {
        // More rows than a search reads per pattern (SEARCH_KEY_LIMIT, 200).
        val big = install(
            "Big",
            *Array(201) { listOf("食x$it", "たx$it", "", 0, "filler") },
        )
        database.dictionaryDao().setEnabled(big, false)
        jmdict()

        assertEquals(setOf("食べる", "食べ物"), searched("食*").toSet())
    }

    @Test
    fun searchWithoutDictionariesSaysSo() = runTest {
        assertFalse(lookup.search("neko").dictionariesAvailable)
        jmdict()
        assertTrue(lookup.search("").entries.isEmpty())
        assertTrue(lookup.search("zzz").entries.isEmpty())
    }

    @Test
    fun searchPrefixQueryUsesTheIndexes() {
        val plan = listOf("expression", "reading").joinToString("\n") { column ->
            database.query("EXPLAIN QUERY PLAN SELECT id FROM term WHERE $column >= 'a' AND $column < 'b'", null).use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("detail"))) }
            }.joinToString("\n")
        }

        assertTrue(plan, plan.contains("index_term_expression"))
        assertTrue(plan, plan.contains("index_term_reading"))
    }

    @Test
    fun wordsWrittenPartlyInKana() = runTest {
        install(
            "words",
            listOf("日", "にち", "n", 200, "day"), listOf("日曜", "にちよう", "n", 200, "Sunday"), listOf("日曜日", "にちようび", "n", 200, "Sunday"),
            listOf("気", "き", "n", 200, "spirit"), listOf("気持ち", "きもち", "n", 200, "feeling"),
            listOf("年", "ねん", "n", 200, "year"), listOf("去年", "きょねん", "n", 200, "last year"),
            listOf("人", "じん", "n", 200, "person"), listOf("人外", "じんがい", "n", 200, "outside"),
            listOf("心", "こころ", "n", 200, "heart"), listOf("真心", "まごころ", "n", 200, "sincerity"),
            listOf("汚点", "おてん", "n", 200, "stain"), listOf("点", "てん", "n", 200, "point"),
        )
        suspend fun first(text: String) = lookup.lookup(text).entries.firstOrNull()?.let { it.source to it.term.expression }
        assertEquals("日よう日" to "日曜日", first("日よう日の朝"))
        assertEquals("気もち" to "気持ち", first("気もちがいい"))
        assertEquals("きょ年" to "去年", first("きょ年の夏"))
        assertEquals("ま心" to "真心", first("ま心をこめて"))
        assertEquals("が follows the word", "人" to "人", first("人がいる"))
        assertEquals("お is no part of a word", null, first("お点だ")?.takeIf { it.second == "汚点" })
        assertEquals(true, lookup.lookup("気もちが").entries.first().mixedSpelling)
    }
}
