package app.honmani.reader.lookup

/** What a grammar word does in the sentence it was tapped in, where its dictionary entry leads with something else. */
enum class SentenceNote {
    /** 静かな部屋: な joins the word before it to the noun. */
    NA_LINK,

    /** いいな: な at the end shows a feeling. */
    NA_END,

    /** 行くんだ, 花なんです: ん is の and explains. */
    N_EXPLAINS,

    /** 行くの？ */
    NO_END,

    /** トムって, 行くって. */
    TTE,

    /** っつった: と言った. */
    TTSU,

    /** 行くと思う. */
    TO_QUOTE,

    /** 行くそうだ. */
    SOU_HEARSAY,

    /** 見てやる. */
    TE_YARU,

    /** 行かなければならない. */
    MUST,

    /** 行ってはいけない. */
    MUST_NOT,

    /** The verb itself in 行かなければならない. */
    MUST_VERB,

    /** The verb itself in 行ってはいけない. */
    MUST_NOT_VERB,

    /** そういうもんだ. */
    MONO_DA,

    /** 行かなきゃ。 */
    MUST_SHORT,

    /** 行きますが、: but. */
    BUT,

    /** 食べてもいい. */
    MAY,

    /** 登るのに一晩かかる. */
    NONI_FOR,

    /** ２台. */
    COUNTER,

    /** 牛田さん. */
    NAME,

    /** 正ちゃん. */
    PERSON,
}

/**
 * What the sentence around a tapped word says about it: the lookup itself only sees the text from the word on. Moves the
 * entry meant here to the front (にん for 人 after a number) and adds a [SentenceNote] to a grammar word.
 */
object SentenceContext {
    private val COUNTERS = mapOf(
        '人' to "にん", '時' to "じ", '分' to "ふん", '日' to "にち", '月' to "がつ", '年' to "ねん", '代' to "だい", '回' to "かい",
        '本' to "ほん", '枚' to "まい", '円' to "えん", '階' to "かい", '度' to "ど", '羽' to "わ", '倍' to "ばい", '歳' to "さい", '話' to "わ",
    )
    private const val NUMBERS = "0123456789０１２３４５６７８９〇一二三四五六七八九十百千万億数何"

    /** A verb in its plain form, an い-adjective or た ends in one of these. */
    private const val PLAIN_ENDS = "るうくすつぬむぐぶいただ"
    private const val SENTENCE_ENDS = "。、！？!?…‥」』）)\n　 ―ー～〜♪♡♥"
    private val NOT_NOUN = "はがをにもへでとやかのて".toSet()
    private val AFTER_MUST = listOf("なければ", "ねば", "なくては", "なきゃ", "なくちゃ", "ないと", "なけりゃ")
    private val AFTER_MUST_NOT = listOf("ては", "では", "ちゃ", "じゃ")
    private val VERB_AFTER_STEM = listOf("始め", "はじめ", "続け", "つづけ", "終わ", "終え", "過ぎ", "すぎ", "直し", "直す", "切っ", "切れ", "ながら", "かけ", "まく", "出し", "出す")
    private val HONORIFICS = listOf("さん", "くん", "君", "ちゃん", "様", "さま", "殿", "氏", "先生", "先輩")
    private val MUST_ENDS = listOf("ならな", "ならぬ", "ならん", "なりませ", "なるまい", "いけな", "いけませ", "いけね", "だめ", "ダメ", "駄目", "あかん")

    /** What a story calls ちゃん or くん without its being a name. */
    private const val CREATURES = "犬猫熊兎狐狸豚牛馬羊猿鳥鶏亀蛙蟹虎象鼠蟻蜂蛇魚鬼孫嫁姪甥婿弟妹兄姉"

    /** 今ちゃんと, 私ちゃんと: "properly" follows. */
    private const val BEFORE_CHANTO = "今皆私僕俺君前昔後次朝昼夜時度日事方"
    private const val NAME_ENDS = "吉作雄郎助蔵夫彦"
    private val FEELINGS = listOf("懸念", "疑問", "疑い", "不安", "希望", "夢", "感情", "感", "思い", "想い", "恨み", "憧れ", "興味", "関心", "好意", "敵意", "殺意", "不満", "幻想", "憎しみ", "念")

    /** [result] of a lookup at [offset] of [sentence]. */
    fun apply(result: LookupResult, sentence: String, offset: Int): LookupResult {
        if (result.entries.isEmpty() || offset !in 0 until sentence.length) return result
        // Only what stands before in the same sentence.
        val before = sentence.take(offset).takeLastWhile { it !in SENTENCE_ENDS || it == 'ー' }
        val rest = sentence.substring(offset)
        val known = reordered(hurts(wordNotParticle(result.entries, sentence, offset), sentence, offset), before, rest)
        val ordered = result.copy(entries = Homophones.meant(known, sentence, offset))
        val first = ordered.entries.first()
        val note = note(first, before, rest.drop(first.source.length), rest)
        // って and そう stand for themselves then, also where a longer entry was found.
        return ordered.copy(note = note, beforeNa = isBeforeNa(rest.drop(first.source.length)))
    }

    /** はが いたい: 痛い, no いる. */
    private fun hurts(entries: List<LookupEntry>, sentence: String, offset: Int): List<LookupEntry> {
        if (HURTS.none { sentence.startsWith(it, offset) } || sentence.take(offset).trimEnd().lastOrNull() != 'が') return entries
        return entries.partition { it.term.expression == "痛い" }.let { (these, others) -> these + others }
    }

    /** はな in おかあさんは はなを, not は: no particle stands there, so the longest word found is meant. */
    private fun wordNotParticle(entries: List<LookupEntry>, sentence: String, offset: Int): List<LookupEntry> {
        if (entries.first().source.length != 1 || !ParticlePlace.isParticle(sentence[offset]) || !ParticlePlace.noneAt(sentence, offset, sentence = true)) return entries
        // In kana text only: と before ジョン is と.
        if (sentence.getOrNull(offset + 1)?.let { it in 'ぁ'..'ゖ' } != true) return entries
        val longest = entries.maxOf { it.source.length }
        // はが いたい: 歯.
        if (longest == 1 && sentence.startsWith("はが", offset)) return entries.partition { it.term.expression == "歯" }.let { (these, others) -> these + others }
        return entries.partition { it.source.length == longest }.let { (these, others) -> these + others }
    }

    private fun reordered(entries: List<LookupEntry>, before: String, rest: String): List<LookupEntry> {
        fun prefer(wanted: (LookupEntry) -> Boolean): List<LookupEntry>? =
            entries.partition(wanted).takeIf { (these, _) -> these.isNotEmpty() }?.let { (these, others) -> these + others }
        val best = entries.first()
        val source = best.source
        val after = rest.drop(source.length)
        val last = before.lastOrNull()
        val katakana = source.takeWhile { it in 'ァ'..'ヺ' || it == 'ー' }
        fun word(expression: String, reading: String? = null) =
            prefer { it.term.expression == expression && (reading == null || it.term.reading == reading) && it.source.length <= source.length }
        fun shorter(written: String) = prefer { it.source == written }

        if (last != null && last in NUMBERS) {
            if (rest.first() == 'つ' && source.length > 1) return shorter("つ") ?: entries
            if (source == "日間") return prefer { it.source == "日" && it.term.reading == "にち" } ?: entries
            if (source.length == 1) COUNTERS[rest.first()]?.let { reading -> return prefer { it.source.length == 1 && it.term.reading == reading } ?: entries }
        }
        return when {
            // 行かなければなりません: ならない as a word of its own, not 成る.
            source.startsWith("ならな") || source.startsWith("ならぬ") || source.startsWith("ならん") || source.startsWith("なりませ") -> if (needs(before) == null) null else word("ならない")
            rest.startsWith("までに") -> shorter("までに")
            rest.startsWith("マジで") -> shorter("マジで")
            source == "ないか" && last != null && last in "がはも" -> shorter("ない")
            // どこへいってた, 物をもとめる, 返事をして, それがきらきら, 人にものをもらう: a particle and the word after it.
            source == "へい" && HE_IKU.any(rest::startsWith) || source == "へいこう" && after.startsWith("と") -> shorter("へ")
            source == "をも" && after.startsWith("と") || source == "をして" -> shorter("を")
            source == "それが" && (last != null || !after.startsWith("、")) -> shorter("それ")
            source in setOf("ものを", "もので") && after.isNotEmpty() && after.first() !in SENTENCE_ENDS -> shorter("もの")
            source == "ちゃんと" && last != null && last !in NOT_NOUN && listOf("いう", "言").any(after::startsWith) -> shorter("ちゃん")
            source == "来た" && before.isNotEmpty() -> prefer { it.term.expression == "来る" }
            source == "何" && after.firstOrNull()?.let { it in COUNTERS || it in MORE_COUNTERS } == true -> word("何", "なん")
            // 何話す; 何です stays なん.
            source == "何" && after.firstOrNull()?.let { JapaneseText.isKanji(it.code) } == true -> word("何", "なに")
            source == "年" && (last == null || last == 'の') -> word("年", "とし")
            source == "いいか" && last == 'ば' -> shorter("いい")
            source == "そうとも" && listOf("言", "い", "思", "限", "な").any(after::startsWith) -> shorter("そう")
            source.startsWith("がさ") && last != null -> shorter("が")
            source.startsWith("について") && after.firstOrNull()?.let { it in "いこきけっ行歩" } == true && !after.startsWith("いつ") -> shorter("に")
            source == "は" && last == 'を' -> prefer { it.source.length > 1 && it.term.expression in WEARS } ?: prefer { it.source.length > 1 && it.term.rules.isNotEmpty() }
            // 発生し、: no particle.
            source == "し" && last != null && (JapaneseText.isKanji(last.code) || JapaneseText.containsKatakana(last.toString())) -> prefer { it.source == "し" && it.term.expression == "する" }
            source == "なんか" && last == null -> word("何か", "なんか")
            listOf("いった", "いって").any(rest::startsWith) && WHERE.any(before::endsWith) -> prefer { it.term.expression == "行く" && it.term.reading == "いく" }
            source == "もの" && listOf("はい", "がい", "もい").any(after::startsWith) -> word("者", "もの")
            rest.startsWith("やめ") && JOBS.none { it in before.takeLast(5) } -> prefer { it.term.expression == "止める" && it.term.reading == "やめる" }
            source == "臭い" && last == 'の' -> word("臭い", "におい")
            source == "ひと" && after.firstOrNull()?.let { it in "瓶袋皿杯束箱匙" } == true -> word("一", "ひと")
            // あっ is あっ, before あ.
            source.endsWith("っ") && best.term.expression != source && best.term.reading != source -> word(source)
            // 踏んで向うへ越す: the other side; not 東へ向うが.
            source == "向う" && (last == null || last !in "にへ") && OTHER_SIDE.any(after::startsWith) -> word("向う", "むこう")
            source == "方" && (last != null && last in "きしちにひみりぎじびえけせねべめれ" || listOf("この", "その", "あの").any(before::endsWith) && after.firstOrNull()?.let { it in "はをにとも" } == true) -> word("方", "かた")
            // ある日; not 机にある本.
            rest.startsWith("ある") && (last == null || last == 'は') && rest.getOrNull(2)?.let { JapaneseText.isKanji(it.code) } == true -> word("或る", "ある")
            rest.startsWith("弾") && FLICKED.none { it in before.takeLast(5) } -> if (rest.startsWith("弾け")) word("弾ける", "ひける") ?: word("弾く", "ひく") else word("弾く", "ひく")
            rest.startsWith("終っ") -> prefer { it.term.reading == "おわる" }
            rest.startsWith("いかれ") -> word("いかれる")
            rest.startsWith("済ま") && listOf("では", "じゃ", "で").any(before::endsWith) -> prefer { it.term.expression == "済む" }
            rest.startsWith("とけ") && UNTIED.any { it in before.takeLast(6) } -> prefer { it.term.expression == "解ける" }
            rest.startsWith("つ") && BREATHED.any { before.removeSuffix("を").endsWith(it) } -> prefer { it.term.expression == "吐く" && it.term.reading == "つく" }
            rest.startsWith("と") && last == 'を' && best.term.expression.startsWith("と") && best.term.rules.isNotEmpty() -> word("取る", "とる")
            // お入りください: the verb.
            last != null && last in "おご御" && listOf("下さい", "ください", "にな", "する", "します").any(after::startsWith) -> prefer { it.source == source && it.inflections == STEM }
            // 御歩きになる: お before a verb's stem; 御病気 keeps ご.
            source == "御" && Regex("御\\p{IsHan}[きしちみりぎびえけせてめれべげい]").matchesAt(rest, 0) -> word("御", "お")
            source == "その上" -> word("その上", "そのうえ")
            source == "それは" -> shorter("それ")
            // Set phrases that begin a sentence, or stand alone.
            last != null && source == "時に" -> shorter("時")
            last != null && source == "所が" -> shorter("所")
            last != null && source == "いいよ" -> shorter("いい")
            source == "見るべき" && listOf("もの", "物", "所", "ところ").none(after::startsWith) -> shorter("見る")
            source.endsWith("と言って") && (after.startsWith("い") || after.startsWith("る") || after.startsWith("た")) -> shorter("か")
            source == "ないと" && last != null && last in "がはもにしの" -> shorter("ない")
            last == 'の' && source.endsWith("って") && best.inflections.isNotEmpty() ->
                prefer { it.source == source.dropLast(2) && it.term.score >= COMMON && it.inflections.isEmpty() }
            source == "後に" && last != null && last in "たの" -> word("後", "あと")
            // キスする: キス, no 期する.
            Inflection.SURU_VERB in best.inflections && katakana.length > 1 && !JapaneseText.containsKatakana(best.term.expression) -> prefer { it.term.expression == katakana }
            // しあいです: 試合, no し合う cut short.
            best.inflections == STEM && source.all { it in 'ぁ'..'ゖ' } && BEFORE_NOUN_END.any(after::startsWith) ->
                prefer { it.source == source && it.inflections.isEmpty() && it.term.score >= COMMON }
            last == 'に' && source.startsWith("したが") -> prefer { it.term.expression == "従う" }
            rest.startsWith("うち") && rest.drop(2).startsWith("に") && last != null && last in "うくすつぬむぐぶいるたのな" -> word("内", "うち")
            rest.startsWith("開") && last != 'を' && Inflection.PASSIVE !in best.inflections && (Inflection.PROGRESSIVE in best.inflections || last == 'が') && best.inflections.isNotEmpty() -> word("開く", "あく")
            rest.startsWith("降") && RAIN.any { it in before.takeLast(5) } -> word("降る", "ふる")
            rest.startsWith("抱") && last == 'を' && FEELINGS.any(before.dropLast(1)::endsWith) -> word("抱く", "いだく")
            rest.startsWith("立て") && listOf("役に", "役にも", "役には").any(before::endsWith) -> word("立つ", "たつ")
            rest.startsWith("は") && (before.endsWith("ずに") || before.endsWith("ないで")) && source.length > 1 -> shorter("は")
            listOf("つった", "つって").any(rest::startsWith) -> if (last != null && last in "をでがは") prefer { it.term.expression == "釣る" } else word("と言う") ?: word("という")
            listOf("いてー", "いてぇ", "いてえ").any(rest::startsWith) && (last == null || last !in "てで") -> prefer { it.term.expression == "痛い" }
            source in setOf("うち", "ウチ") && after.isNotEmpty() && after.first() in "のがはも" -> word("内", "うち")
            // 行くんじゃない, そんなんじゃ: no "bye then".
            last != null && source == "んじゃ" -> shorter("ん")
            // 花なんです; not これはなんです.
            rest.startsWith("なん") && last != null && last !in NOT_NOUN && isCopula(rest.drop(2)) -> shorter("な")
            last != null && MONO.any(rest::startsWith) -> prefer { it.source == "もん" && it.term.expression == "物" }
            best.term.rules.isEmpty() && source.any { JapaneseText.isKanji(it.code) } && (VERB_AFTER_STEM.any(after::startsWith) || last == 'を' && after.startsWith("、")) ->
                prefer { it.source == source && it.inflections == STEM }
            else -> null
        } ?: entries
    }

    private fun note(best: LookupEntry, before: String, after: String, rest: String): SentenceNote? {
        mustOfVerb(best, after)?.let { return it }
        val atEnd = after.isEmpty() || after.first() in SENTENCE_ENDS || after.first() in "よねっぁ"
        val last = before.lastOrNull()
            ?: return SentenceNote.MUST_SHORT.takeIf { atEnd && SHORT_MUST.any(best.source::endsWith) } ?: nameNote(best, before, rest)
        val plain = last in PLAIN_ENDS
        return when (best.source) {
            "な", "なあ", "なぁ", "なー" -> when {
                after.startsWith("ん") || after.startsWith("の") -> SentenceNote.N_EXPLAINS.takeUnless { after.startsWith("の") && !isCopula(after.drop(1)) } ?: SentenceNote.NA_LINK
                atEnd -> SentenceNote.NA_END.takeUnless { last in "るうくすつぬむぐぶ" }
                last in PLAIN_ENDS -> null
                else -> SentenceNote.NA_LINK
            }
            "ん" -> SentenceNote.N_EXPLAINS.takeIf { plain || last == 'な' }
            "んだ", "んです" -> SentenceNote.N_EXPLAINS.takeIf { plain || last == 'な' }
            "の" -> SentenceNote.NO_END.takeIf { (isCopula(after) || after.startsWith("か") || after.isEmpty() || after.first() in SENTENCE_ENDS || after.first() in "よね") && (plain || last in "んな") }
            "って" -> SentenceNote.TTE
            "が" -> SentenceNote.BUT.takeIf {
                BEFORE_BUT.any(before::endsWith) || after.startsWith("、") && last in "うくすつぬむぐぶるただい" && NOT_BEFORE_BUT.none(before::endsWith)
            }
            "のに" -> SentenceNote.NONI_FOR.takeIf { last in "うくすつぬむぐぶる" && NEEDS_FOR.any(after::startsWith) }
            "だって" -> SentenceNote.TTE.takeIf { last == 'ん' || listOf("言", "い", "聞", "思", "知", "さ", "よ", "ね").any(after::startsWith) }
            "と" -> SentenceNote.TO_QUOTE.takeIf { listOf("思", "おも", "言", "い", "聞", "考え", "感じ", "呼", "叫", "答え", "は言", "は思", "は限", "までは言", "まで言", "認", "名").any(after::startsWith) && !after.startsWith("いる") }
            "そう" -> SentenceNote.SOU_HEARSAY.takeIf { plain }
            else -> when {
                (rest.startsWith("つった") || rest.startsWith("つって")) && best.term.reading == "という" -> SentenceNote.TTSU
                best.term.expression == "やる" && (last == 'て' || last == 'で') -> SentenceNote.TE_YARU
                (best.source.startsWith("なら") || best.source.startsWith("なりませ")) && (best.term.reading == "なる" && Inflection.NEGATIVE in best.inflections || best.term.reading == "ならない") -> needs(before)
                best.term.reading.let { it == "いけない" || it == "いける" || it == "だめ" } && best.source.startsWith("いけ") -> needs(before)
                best.source in setOf("もの", "もん", "もんだ", "ものだ") && listOf(rest.drop(2)).any { isCopula(it) } && !(best.source.startsWith("もの") && last == 'た') && !before.endsWith("ような") && !before.endsWith("みたいな") && (plain || last == 'な' || last == 'て') -> SentenceNote.MONO_DA
                atEnd && SHORT_MUST.any(best.source::endsWith) -> SentenceNote.MUST_SHORT
                best.term.reading in MAY && (before.endsWith("ても") || before.endsWith("でも")) -> SentenceNote.MAY
                last in NUMBERS && best.source.length == 1 && (best.source[0] in COUNTERS || best.source[0] in MORE_COUNTERS) -> SentenceNote.COUNTER
                else -> nameNote(best, before, rest)
            }
        }
    }

    /** 恰好な宿; not 猫なの, 猫なら, 猫など. */
    private fun isBeforeNa(after: String): Boolean =
        after.startsWith("な") && after.length > 1 && after[1] !in SENTENCE_ENDS && after[1] !in NOT_AFTER_NA

    /** ゆかねば before なりません, 行って before はいけない: what the whole says. */
    private fun mustOfVerb(best: LookupEntry, after: String): SentenceNote? = when {
        best.inflections.isEmpty() -> null
        AFTER_MUST.any(best.source::endsWith) -> SentenceNote.MUST_VERB.takeIf { MUST_ENDS.any(after::startsWith) }
        AFTER_MUST_NOT.any(best.source::endsWith) -> SentenceNote.MUST_NOT_VERB.takeIf { MUST_ENDS.any(after::startsWith) }
        best.source.endsWith("て") || best.source.endsWith("で") -> SentenceNote.MUST_NOT_VERB.takeIf { after.startsWith("は") && MUST_ENDS.any(after.drop(1)::startsWith) }
        else -> null
    }

    private fun needs(before: String): SentenceNote? = when {
        AFTER_MUST.any(before::endsWith) -> SentenceNote.MUST
        AFTER_MUST_NOT.any(before::endsWith) -> SentenceNote.MUST_NOT
        else -> null
    }

    /** 牛田さん: kanji the dictionaries only know one by one, before a word that follows names. */
    private fun nameNote(best: LookupEntry, before: String, rest: String): SentenceNote? {
        if (before.lastOrNull()?.let { JapaneseText.isKanji(it.code) } == true) return null
        val run = rest.takeWhile { JapaneseText.isKanji(it.code) }
        // 正ちゃん: no 正.
        if (run.length == 1 && best.source == run && run[0] !in CREATURES && (rest.startsWith("ちゃん", 1) && !(run[0] in BEFORE_CHANTO && rest.startsWith("ちゃんと", 1)) || rest.startsWith("くん", 1))) return SentenceNote.PERSON
        // 孝吉が, 杉作と
        if (run.length == 2 && run[1] in NAME_ENDS && best.source.length == 1) return SentenceNote.NAME
        val name = HONORIFICS.firstOrNull { run.endsWith(it) }?.let(run::removeSuffix) ?: run.takeIf { HONORIFICS.any(rest.drop(run.length)::startsWith) } ?: return null
        return SentenceNote.NAME.takeIf { name.length in 2..3 && best.source.length < name.length }
    }

    private fun isCopula(text: String): Boolean =
        listOf("だ", "です", "でしょ", "じゃ", "ではな", "でな", "だろ").any(text::startsWith)

    /** なの, なん, なら, など, なく, なし, ない, なる, なり, なって, なか, なが, なお, なけ, なさ, なっ, なれ, なに. */
    private const val NOT_AFTER_NA = "のんらどくしいるりっかがおけされにぁあー"

    private val STEM = listOf(Inflection.STEM)
    private val SHORT_MUST = listOf("なきゃ", "なくちゃ", "なけりゃ")
    private const val MORE_COUNTERS = "台個件軒杯匹頭冊足皿袋曲着通番"
    private val MAY = setOf("いい", "よい", "かまわない", "だいじょうぶ")
    private val NEEDS_FOR = listOf("使", "必要", "かか", "便利", "役", "苦労", "時間", "十分", "最適", "よい", "いい", "一", "何")
    private val FLICKED = listOf("指", "玉", "弾丸", "汗", "水", "コイン", "そろばん")
    private val UNTIED = listOf("ひも", "紐", "帯", "誤解", "謎", "魔法", "呪い", "緊張", "結び")
    private val BREATHED = listOf("嘘", "うそ", "ウソ", "ため息", "溜息", "溜め息", "悪態", "息")
    private val BEFORE_NOUN_END = listOf("です", "だった", "の", "を", "が", "は")
    private val BEFORE_BUT = listOf("です", "ます", "ません", "でした", "ました", "だった", "かった", "ない", "のだ", "んだ")
    private val NOT_BEFORE_BUT = listOf("ほう", "あなた", "いくつ", "かた")
    private val OTHER_SIDE = listOf("の", "は", "が", "に", "へ", "を", "も", "から", "まで", "側")
    private val HURTS = listOf("いたい", "いたく", "いたか")
    private val WEARS = setOf("履く", "穿く")
    private val WHERE = listOf("どっか", "どこか", "どこ", "に", "へ")
    private val HE_IKU = listOf("へいっ", "へいく", "へいき", "へいこ", "へいけ", "へいか")
    private val JOBS = listOf("会社", "仕事", "学校", "部", "バイト", "職", "店")
    private val RAIN = listOf("雨", "雪", "霰", "雹", "みぞれ", "あめ", "ゆき")
    private val MONO = listOf("もんだ", "もんじゃ", "もんです", "もんでしょ", "もんな")

    /** The score of a word the dictionary marks as common. */
    private const val COMMON = 100.0
}
