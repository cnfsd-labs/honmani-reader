package app.honmani.reader.lookup

/**
 * Words written in kana that only the sentence tells apart, as in children's books: 海に すむ is 住む and not 済む,
 * 花の した is 下 and no form of する. Each rule names the word meant and where it is; the lookup's own order, by how
 * common a word is in kana, stays wherever none applies.
 */
internal object Homophones {
    /** What stands around the word, without the spaces children's books put between words. */
    class Place(val before: String, /** From the tapped word on. */ val rest: String, val source: String) {
        val after = rest.drop(source.length)
        fun follows(vararg ends: String) = ends.any(before::endsWith)
        fun near(vararg words: String) = words.any { it in before.takeLast(NEAR) }
        fun around(vararg words: String) = near(*words) || words.any { it in after.take(NEAR) }
        fun then(vararg starts: String) = starts.any(after::startsWith)
        /** A particle that follows nouns. */
        val beforeParticle get() = then("が", "を", "に", "は", "の", "へ", "も", "で", "から", "まで", "や", "と")
    }

    private class Rule(val starts: List<String>, val expression: String, val here: Place.() -> Boolean)

    private fun rule(starts: String, expression: String, here: Place.() -> Boolean) = Rule(starts.split(' '), expression, here)

    private val RULES = listOf(
        // Verbs
        rule("すむ すみ すん すま", "住む") { follows("に", "にも") && !follows("ずに", "なしに") },
        rule("たずね", "訪ねる") { follows("を", "へ") && near("家", "いえ", "うち", "ところ", "所", "もと", "村", "町", "国") },
        rule("たずね", "尋ねる") { true },
        rule("こたえ", "答える") { !near("期待", "要求", "要望", "声援", "求め") },
        rule("ふく ふき ふい ふか", "吹く") { near("風", "かぜ", "笛", "ふえ", "ラッパ", "あらし", "嵐") },
        rule("きた きて きま きる き", "着る") { follows("を") && near("きもの", "着物", "ゆき", "服", "ふく", "シャツ", "コート", "上着", "うわぎ", "ドレス", "ゆかた", "セーター", "マント") },
        rule("きか きく きき きい", "利く") { follows("口を", "口も", "気が", "気の", "足が", "手が", "足がよく", "手がよく", "鼻が", "目が") },
        rule("あく あい あき あか", "開く") { before.takeLast(5).let { b -> OPENS.any { it in b } } && !near("穴", "あな") },
        rule("しまっ しまり しまる しまら", "閉まる") { before.takeLast(5).let { b -> OPENS.any { it in b } } && follows("が", "は", "も", "あいたり", "開いたり") },
        rule("なく なき ない", "鳴く") { near("犬", "いぬ", "わんわん", "ワンワン", "猫", "ねこ", "ネコ", "鳥", "とりが", "虫", "せみ", "蝉", "カラス", "からす", "うぐいす", "かえる", "カエル", "ホーホー") && follows("が", "は", "も", "わんわん", "ワンワン") },
        rule("ふる ふり ふっ ふら ふれ", "振る") { follows("を") || near("バット") },
        rule("のぼ", "昇る") { near("日が", "日さま", "太陽", "月が", "朝日", "煙", "けむり") },
        rule("うつり うつっ うつる", "映る") { near("水", "鏡", "かがみ", "かお", "顔", "影", "かげ", "すがた", "姿", "湖") },
        rule("さく さい さき さか", "咲く") { near("花", "はな", "桜", "さくら") && !follows("を") },
        rule("さかし さかせ", "咲かす") { near("花", "はな") },
        rule("くわえ", "咥える") { near("口に", "口で", "くち", "タバコ", "たばこ", "煙草", "パイプ", "材料を") || then("たまま") || rest.startsWith("くわえてき") || rest.startsWith("くわえて飛") },
        rule("かって かわ", "飼う") { near("犬", "いぬ", "猫", "ねこ", "馬", "うま", "牛", "うし", "豚", "ぶた", "羊", "ひつじ", "にわとり") && (rest.startsWith("かっている") || rest.startsWith("かっていた") || rest.startsWith("かっておい") || rest.startsWith("かわれ")) },
        rule("しずめ", "沈める") { near("海", "船", "ふね", "水", "そこに", "底") },
        rule("うち うつ うっ うて", "打つ") { near("ヒット", "ホームラン", "ボール", "たまを", "バット", "太鼓", "たいこ") },
        rule("あわせ", "合わせる") { follows("を") },
        rule("いれよ いれて いれた いれる いれま", "入れる") { follows("を", "に") },
        rule("しかっ しかり しから しかる", "叱る") { !rest.startsWith("しかる後") && !rest.startsWith("しかるに") },
        rule("いたかった", "痛い") { !follows("に", "で", "と", "て") },
        rule("いたろう", "いる") { follows("て", "で") },
        rule("たって たっ たた たち", "立つ") { follows("に", "へ", "役には", "やくには") || rest.startsWith("たってい") || rest.startsWith("たっている") },
        rule("たりま たりな たりる たりて たりた", "足りる") { true },
        rule("なくなさ", "無くなす") { true },
        rule("もって", "持つ") { !follows("を") || near("なにを", "何を") },
        rule("いって", "行く") { follows("まで") || rest.startsWith("いってしま") && !follows("と") },
        rule("はじめて はじめた はじめま", "始める") { follows("を") },
        rule("やってく やってき やってこ やって来", "やって来る") { true },

        // Nouns that read like a form of a verb
        rule("した", "下") { follows("の") && then("で", "に", "から", "を", "へ", "の") && !then("のだ", "のです", "ので", "のは", "のか") },
        rule("いえ", "家") { beforeParticle && !then("と") || rest.startsWith("いえです") || rest.startsWith("いえだ") },
        rule("しろ", "城") { follows("お") },
        rule("むこう", "向こう") { beforeParticle && !then("と") },
        rule("いただき", "頂") { follows("い", "の") && then("に", "には", "へ", "は", "から") },
        rule("ひたい", "額") { then("に", "を", "の", "が", "から") },
        rule("さる", "猿") { then("のように", "が", "は", "を") && !follows("を") },
        rule("びん", "瓶") { then("を", "の", "は", "が", "に") && !follows("の") || follows("せっかくの") },
        rule("まえば", "前歯") { then("が", "を", "は", "の") },
        rule("あいて", "相手") { then("の", "を", "が", "は", "に") && !follows("が") },
        rule("なみ", "波") { follows("、", "の", "が", "い") && then("に", "が", "を", "は", "の") },

        // Nouns
        rule("はる", "春") { then("の", "が", "に", "は", "を", "、") && !follows("を", "に") },
        rule("うら", "裏") { true },
        rule("うば", "乳母") { beforeParticle },
        rule("あな", "穴") { beforeParticle },
        rule("おや", "親") { then("子", "が", "の", "に", "は", "を") && !follows("「") && before.isNotEmpty() },
        rule("へん", "変") { then("な", "に") && !then("なん") },
        rule("そこ", "底") { follows("の") && near("海", "うみ", "川", "かわの", "水", "池", "いけの", "井戸", "なべ", "箱", "はこ", "舟", "船", "ふね", "心", "谷") },
        rule("そば", "蕎麦") { then("の花", "の実", "のはな", "を食", "をたべ", "粉", "屋") },
        rule("いき", "息") { then("のね", "をひそ", "を吐", "をは", "をす", "を吸", "がき", "が切", "をのむ", "がくる", "が苦", "をつ") },
        rule("しょうたい", "正体") { then("の", "を", "が", "は", "も") && around("わから", "あらわ", "現", "見", "みやぶ", "あば") },
        rule("ようかん", "洋館") { around("たって", "たち", "建", "まど", "窓", "かっこう", "三が") },
        rule("こうてい", "校庭") { around("学校", "小学", "みんな", "あそ", "遊", "生徒", "先生") },
        rule("らん", "蘭") { then("の鉢", "の花", "のはち") },
        rule("はち", "蜂") { around("巣", "とん", "飛", "ひき", "匹", "さされ", "刺") },
        rule("すぎ", "杉") { then("の木", "のき", "林", "の森") },
        rule("かし", "樫") { then("の木", "のき") },
        rule("せき", "咳") { then("をする", "をし", "がで", "払", "ばら") },
        rule("きり", "霧") { then("が", "の中", "のなか", "に") && follows("い", "の", "が") },
        rule("かた", "肩") { then("にかけ", "にのせ", "をたた", "をすくめ", "をなら", "に手", "をおと") },
        rule("たま", "球") { near("バット", "ピッチャ", "投げ", "なげ", "うちま", "ヒット", "ボール", "ストライク") },
        rule("ちち", "乳") { follows("お") && around("す", "のみ", "のん", "のま", "ばっかり") },
        rule("かね", "鐘") { around("なり", "なる", "鳴", "つく", "寺", "てら", "ゴーン", "さがって") },
        rule("アサ あさ", "麻") { around("糸", "いとを", "つむ", "布") },
        rule("かも", "鴨") { follows("の") && then("が", "を", "は") },
        rule("たれ", "誰") { then("だって", "より", "か", "も", "が", "に", "の") && !follows("が", "を", "に") },
    )

    private val OPENS = listOf("戸", "窓", "まど", "ドア", "とびら", "扉", "門", "もん", "ふた", "幕")
    private const val NEAR = 14

    /** Counters after a number, as they sound there: 三まい, 一ぽん, 二ひき. */
    private val COUNTERS = listOf(
        "まい" to "枚", "ほん" to "本", "ぽん" to "本", "ぼん" to "本", "ひき" to "匹", "びき" to "匹", "ぴき" to "匹", "かい" to "回", "がい" to "階",
        "てん" to "点", "ど" to "度", "けん" to "軒", "げん" to "軒", "とう" to "頭", "ちょう" to "丁", "だい" to "台", "さつ" to "冊", "わ" to "羽", "ぱい" to "杯", "はい" to "杯", "ばい" to "杯",
        "にん" to "人", "ねん" to "年", "さい" to "歳", "ばん" to "番", "じ" to "時",
    )
    private const val NUMBERS = "〇一二三四五六七八九十百千何幾数0123456789０１２３４５６７８９"
    private const val STOPS = "。！？!?「」『』\n"

    fun meant(entries: List<LookupEntry>, sentence: String, offset: Int): List<LookupEntry> {
        val best = entries.firstOrNull() ?: return entries
        if (!best.source.all(JapaneseText::isKana)) return entries
        val before = sentence.take(offset).takeLastWhile { it !in STOPS }.filterNot { it == '　' || it == ' ' }
        val rest = sentence.substring(offset).takeWhile { it !in STOPS }
        if (before.isNotEmpty() && before.last() in NUMBERS && COUNTERS.none { (_, counter) -> best.term.expression.startsWith(counter) }) {
            counter(entries, rest)?.let { return it }
        }
        val place = Place(before, best.source + rest.drop(best.source.length).filterNot { it == '　' || it == ' ' }, best.source)
        for (rule in RULES) {
            if (rule.starts.none(place.rest::startsWith)) continue
            val named = entries.filter { it.term.expression == rule.expression }
            if (named.isEmpty() || !rule.here(place)) continue
            val length = named.maxOf { it.source.length }
            // うららか, あなた: the longer word stays.
            if (length < best.source.length && rule.expression != "いる") continue
            return first(entries) { it.term.expression == rule.expression && it.source.length == length }
        }
        return nounBeforeParticle(entries, best, place) ?: entries
    }

    private fun counter(entries: List<LookupEntry>, rest: String): List<LookupEntry>? {
        for ((sound, counter) in COUNTERS) {
            if (!rest.startsWith(sound)) continue
            val named = entries.filter { it.source == sound && it.term.expression == counter }
            if (named.isNotEmpty()) return first(entries) { it in named }
        }
        return null
    }

    /** しあいを, いえの: no command, て or volitional form stands before such a particle; a common noun written alike is meant. */
    private fun nounBeforeParticle(entries: List<LookupEntry>, best: LookupEntry, place: Place): List<LookupEntry>? {
        val particles = when (best.inflections.lastOrNull()) {
            Inflection.IMPERATIVE -> arrayOf("が", "を", "の", "に", "は", "へ", "で")
            Inflection.TE -> arrayOf("が", "を", "の", "に")
            Inflection.VOLITIONAL -> arrayOf("を", "の", "に", "は", "へ", "で")
            Inflection.PAST -> arrayOf("を", "に", "へ")
            else -> return null
        }
        if (!place.then(*particles)) return null
        val nouns = entries.filter { it.source == best.source && it.inflections.isEmpty() && it.term.rules.isEmpty() && it.term.score >= COMMON && it.term.expression.any { c -> JapaneseText.isKanji(c.code) } }
        return if (nouns.isEmpty()) null else first(entries) { it.term.expression == nouns.first().term.expression && it.source == best.source }
    }

    private fun first(entries: List<LookupEntry>, wanted: (LookupEntry) -> Boolean): List<LookupEntry> =
        entries.partition(wanted).let { (these, others) -> these + others }

    /** The score of a word the dictionary marks as common. */
    private const val COMMON = 100.0
}
