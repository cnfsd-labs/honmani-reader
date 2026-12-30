package app.honmani.reader.lookup

import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.Glossary
import app.honmani.reader.data.dictionary.TermEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentenceContextTest {
    private val dictionary = DictionaryEntity(id = 1, title = "words", revision = "1", formatVersion = 3, importedAt = 0)

    private fun entry(source: String, expression: String, reading: String, rules: String = "", vararg inflections: Inflection) = LookupEntry(
        term = TermEntity(
            dictionaryId = 1, expression = expression, reading = reading, definitionTags = null,
            rules = rules, score = 200.0, glossary = Glossary.plain("[]"), sequence = 0, termTags = null,
        ),
        dictionary = dictionary, source = source, inflections = inflections.toList(), matchedExpression = true,
    )

    /** The lookup of [entries] at the | of [sentence]. */
    private fun at(sentence: String, vararg entries: LookupEntry): LookupResult =
        SentenceContext.apply(LookupResult(entries.toList()), sentence.replace("|", ""), sentence.indexOf('|'))

    private fun LookupResult.readings() = entries.map { it.term.reading }

    private fun note(sentence: String, word: String) = at(sentence, entry(word, word, word)).note

    @Test
    fun afterANumberTheCounterComesFirst() {
        val person = arrayOf(entry("人", "人", "ひと"), entry("人", "人", "にん"))
        assertEquals(listOf("にん", "ひと"), at("3|人いる", *person).readings())
        assertEquals(listOf("ひと", "にん"), at("あの|人", *person).readings())
        assertEquals(listOf("ひと", "にん"), at("|人", *person).readings())
        assertEquals(listOf("じかん"), at("3|時間", entry("時間", "時間", "じかん")).readings())
        assertEquals("つ", at("２|つの衛星", entry("つの", "角", "つの"), entry("つ", "つ", "つ")).entries.first().source)
    }

    @Test
    fun theWordsBeforeTellWhichVerbIsMeant() {
        val fall = arrayOf(entry("降ります", "降りる", "おりる", "v1"), entry("降ります", "降る", "ふる", "v5"))
        assertEquals("ふる", at("雨がよく|降ります", *fall).readings().first())
        assertEquals("おりる", at("駅で|降ります", *fall).readings().first())
        val open = arrayOf(entry("開いてる", "開く", "ひらく", "v5", Inflection.PROGRESSIVE), entry("開いてる", "開く", "あく", "v5", Inflection.PROGRESSIVE))
        assertEquals("あく", at("窓が|開いてる", *open).readings().first())
        assertEquals("ひらく", at("口を|開いてる", *open).readings().first())
    }

    @Test
    fun beforeAVerbTheHonorificIsO() {
        val honorific = arrayOf(entry("御", "御", "ご"), entry("御", "御", "お"))
        assertEquals("お", at("|御歩きになる", *honorific).readings().first())
        assertEquals("ご", at("|御病気は", *honorific).readings().first())
    }

    @Test
    fun beforeNaTheAdjectiveIsMeant() {
        fun before(sentence: String, word: String) = at(sentence, entry(word, word, word)).beforeNa
        assertEquals(true, before("|恰好な宿を探す", "恰好"))
        assertEquals(true, before("|好きなところ", "好き"))
        for (other in listOf("|猫なの？", "|猫なんだ", "|猫なら", "|猫などが", "|猫な。", "|猫が", "|猫なのに")) assertEquals(other, false, before(other, "猫"))
    }

    @Test
    fun aCryIsItsOwnWord() {
        val cry = arrayOf(entry("あっ", "あ", "あ"), entry("あっ", "あっ", "あっ"))
        assertEquals("あっ", at("|あっ、猫だ", *cry).readings().first())
    }

    @Test
    fun theOtherSideIsNoVerbBeforeAParticle() {
        val beyond = arrayOf(entry("向う", "向う", "むかう", "v5"), entry("向う", "向う", "むこう"))
        assertEquals("むこう", at("踏んで|向うへ越す", *beyond).readings().first())
        assertEquals("むこう", at("|向うから来た", *beyond).readings().first())
        assertEquals("むかう", at("東へ|向う", *beyond).readings().first())
        assertEquals("むかう", at("東へ|向うが", *beyond).readings().first())
    }

    @Test
    fun aVerbStemBeforeAnotherVerbIsNoNoun() {
        val read = arrayOf(entry("読み", "読み", "よみ"), entry("読み", "読む", "よむ", "v5", Inflection.STEM))
        assertEquals("よむ", at("本を|読み始めた", *read).readings().first())
        assertEquals("よみ", at("漢字の|読みは", *read).readings().first())
    }

    @Test
    fun afterASpaceKanaBeginAWord_noParticle() {
        val flower = arrayOf(entry("は", "は", "は"), entry("はな", "花", "はな"))
        assertEquals("はな", at("おかあさんは　|はなを　かいました", *flower).readings().first())
        assertEquals("はな", at("|はなを　かいました", *flower).readings().first())
        // A particle follows a word, a quote or a name.
        assertEquals("は", at("おかあさん|はなを", *flower).readings().first())
        assertEquals("と", at("「はい」　|とり", entry("と", "と", "と"), entry("とり", "鳥", "とり")).readings().first())
        assertEquals("と", at("そうだね。|とジョンが", entry("と", "と", "と"), entry("とジ", "刀自", "とじ")).readings().first())
        assertEquals("歯", at("|はが　いたい", entry("は", "は", "は"), entry("は", "歯", "は")).entries.first().term.expression)
        assertEquals("いたい", at("はが　|いたい", entry("いたい", "居る", "いる", "v1", Inflection.WANT), entry("いたい", "痛い", "いたい")).readings().first())
    }

    @Test
    fun nounsInKanaAreNoVerbsCutShort() {
        val match = arrayOf(entry("しあい", "し合う", "しあう", "v5", Inflection.STEM), entry("しあい", "試合", "しあい"))
        assertEquals("しあい", at("はつ|しあいです", *match).readings().first())
        assertEquals("しあう", at("はなしを|しあい、", *match).readings().first())
        val kiss = arrayOf(entry("キスする", "期する", "きする", "vs", Inflection.SURU_VERB), entry("キス", "キス", "キス"))
        assertEquals("キス", at("彼に|キスする", *kiss).readings().first())
    }

    @Test
    fun gaAfterAStatementMeansBut() {
        assertEquals(SentenceNote.BUT, note("行きます|が、今日は", "が"))
        assertEquals(SentenceNote.BUT, note("走った|が、間に合わない", "が"))
        assertNull(note("猫|がいる", "が"))
        assertNull(note("違い|がある", "が"))
        assertNull(note("あなた|が、好き", "が"))
    }

    @Test
    fun setPhrasesInsideAClauseAreTheirWords() {
        val good = arrayOf(entry("いいよ", "いいよ", "いいよ"), entry("いい", "いい", "いい"))
        assertEquals("いい", at("ずっと|いいよ", *good).entries.first().source)
        assertEquals("いいよ", at("ううん、|いいよ", *good).entries.first().source)
    }

    @Test
    fun grammarWordsSayWhatTheyDoHere() {
        assertEquals(SentenceNote.NA_LINK, note("綺麗|な花", "な"))
        assertEquals(SentenceNote.NA_END, note("いい|な。", "な"))
        assertNull(note("行く|な！", "な"))
        assertEquals(SentenceNote.N_EXPLAINS, note("言う|んじゃない", "ん"))
        assertNull(note("|ん？", "ん"))
        assertEquals(SentenceNote.NO_END, note("行く|の？", "の"))
        assertNull(note("私|の本", "の"))
        assertEquals(SentenceNote.TTE, note("トム|って誰", "って"))
        assertEquals(SentenceNote.TO_QUOTE, note("行く|と思う", "と"))
        assertNull(note("猫|と犬", "と"))
        assertEquals(SentenceNote.SOU_HEARSAY, note("行く|そうよ", "そう"))
        assertNull(note("|そうよ", "そう"))
        assertEquals(SentenceNote.TE_YARU, at("見て|やる", entry("やる", "やる", "やる", "v5")).note)
        assertEquals(SentenceNote.MUST, note("行かなきゃ|いけない", "いけない"))
        assertEquals(SentenceNote.MUST_NOT, note("見ては|いけない", "いけない"))
        assertNull(note("それは|いけない", "いけない"))
    }

    @Test
    fun mustIsOneFormWithItsVerb() {
        val go = entry("ゆかねば", "行く", "ゆく", "v5", Inflection.NEGATIVE, Inflection.CONDITIONAL_BA)
        assertEquals(SentenceNote.MUST_VERB, at("|ゆかねばなりません。", go).note)
        assertEquals(SentenceNote.MUST_VERB, at("町へ|ゆかねばならない", go).note)
        assertNull(at("町へ|ゆかねばと思う", go).note)
        assertEquals(SentenceNote.MUST_NOT_VERB, at("町へ|行ってはいけない", entry("行って", "行く", "いく", "v5", Inflection.TE)).note)
        val become = arrayOf(entry("なりません", "成る", "なる", "v5", Inflection.NEGATIVE), entry("なりません", "ならない", "ならない", "adj-i"))
        assertEquals("ならない", at("ゆかねば|なりません", *become).readings().first())
        assertEquals(SentenceNote.MUST, at("ゆかねば|なりません", *become).note)
        assertEquals("なる", at("雪に|なりません", *become).readings().first())
    }

    @Test
    fun aKanjiBeforeChanIsAName() {
        assertEquals(SentenceNote.PERSON, note("|正ちゃんは", "正"))
        assertEquals(SentenceNote.PERSON, note("もう、|正くんは", "正"))
        assertNull(note("|犬ちゃんは", "犬"))
        assertEquals(SentenceNote.PERSON, note("|正ちゃんと遊ぶ", "正"))
        assertNull(note("|今ちゃんと見た", "今"))
        assertNull(note("|正しい", "正しい"))
    }

    @Test
    fun morePatternsHaveTheirNote() {
        assertEquals(SentenceNote.MUST_SHORT, note("もう|行かなきゃ。", "行かなきゃ"))
        assertEquals(SentenceNote.MAY, note("食べなくても|いいよ", "いい"))
        assertEquals(SentenceNote.NONI_FOR, note("登る|のに一晩かかった", "のに"))
        assertNull(note("待った|のに来ない", "のに"))
        assertEquals(SentenceNote.COUNTER, note("２|台のバス", "台"))
        assertNull(note("この|台に", "台"))
        assertEquals(SentenceNote.MONO_DA, note("そんな|もんだ", "もん"))
        assertNull(note("同じような|もんだ", "もん"))
    }

    @Test
    fun theWordAroundTellsTheReading() {
        val way = arrayOf(entry("方", "方", "ほう"), entry("方", "方", "かた"))
        assertEquals("かた", at("弾き|方", *way).readings().first())
        assertEquals("ほう", at("高い|方が", *way).readings().first())
        val play = arrayOf(entry("弾いて", "弾く", "はじく", "v5"), entry("弾いて", "弾く", "ひく", "v5"))
        assertEquals("ひく", at("ピアノを|弾いて", *play).readings().first())
        assertEquals("はじく", at("指で|弾いて", *play).readings().first())
        val certain = arrayOf(entry("ある", "ある", "ある", "v5"), entry("ある", "或る", "ある"))
        assertEquals("或る", at("|ある日", *certain).entries.first().term.expression)
        assertEquals("ある", at("机に|ある本", *certain).entries.first().term.expression)
    }

    @Test
    fun aStemAfterANounIsTheVerb() {
        val shi = arrayOf(entry("し", "し", "し"), entry("し", "する", "する", "vs", Inflection.STEM))
        assertEquals("する", at("火災が発生|し、", *shi).entries.first().term.expression)
        assertEquals("し", at("綺麗だ|し、", *shi).entries.first().term.expression)
    }

    @Test
    fun loneKanjiBeforeSanAreAName() {
        assertEquals(SentenceNote.NAME, note("|牛田さん", "牛"))
        assertNull(note("|牛田さん", "牛田"))
        assertNull(note("|牛さん", "牛"))
        assertNull(note("|牛乳を", "牛"))
    }

    /** What is found first at the | of [sentence] among [words], each written there as [source]. */
    private fun meant(sentence: String, source: String, vararg words: LookupEntry) = at(sentence, *words).entries.first().also { assertEquals(source, it.source) }.term.expression

    @Test
    fun wordsInKanaAreToldApartByTheSentence() {
        val live = arrayOf(entry("すむ", "済む", "すむ", "v5"), entry("すむ", "住む", "すむ", "v5"))
        assertEquals("住む", meant("海に　|すむ　けもの", "すむ", *live))
        assertEquals("済む", meant("泣かずに|すむ", "すむ", *live))
        val ask = arrayOf(entry("たずねました", "訪ねる", "たずねる", "v1"), entry("たずねました", "尋ねる", "たずねる", "v1"))
        assertEquals("尋ねる", meant("と、|たずねました。", "たずねました", *ask))
        assertEquals("訪ねる", meant("おばさんの家を|たずねました。", "たずねました", *ask))
        val go = arrayOf(entry("いえ", "言う", "いう", "v5", Inflection.IMPERATIVE), entry("いえ", "家", "いえ"))
        assertEquals("家", meant("このへんには|いえがなく", "いえ", *go))
        assertEquals("言う", meant("はっきり|いえ！", "いえ", *go))
        val hole = arrayOf(entry("あなた", "貴方", "あなた"), entry("あな", "穴", "あな"))
        assertEquals("a longer word stays", "貴方", meant("あのすずめが、|あなたに", "あなた", *hole))
    }

    @Test
    fun aCounterInKanaAfterANumber() {
        val sheets = arrayOf(entry("まい", "まい", "まい"), entry("まい", "枚", "まい"))
        assertEquals("枚", meant("鳥の羽を三|まい、空へ", "まい", *sheets))
        assertEquals("まい", meant("そうは|まい、と", "まい", *sheets))
        val order = arrayOf(entry("ばんめ", "番目", "ばんめ"), entry("ばん", "番", "ばん"))
        assertEquals("番目", meant("三|ばんめの王子", "ばんめ", *order))
    }

    @Test
    fun aNameBeforeAParticle() {
        assertEquals(SentenceNote.NAME, at("|孝吉が、へやで", entry("孝", "孝", "こう")).note)
    }
}
