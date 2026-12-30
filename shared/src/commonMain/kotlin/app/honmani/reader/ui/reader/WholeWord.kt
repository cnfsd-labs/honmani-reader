package app.honmani.reader.ui.reader

import app.honmani.reader.data.difficulty.Segmenter
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.LookupResult
import app.honmani.reader.lookup.MixedSpelling
import app.honmani.reader.lookup.RubySpan
import app.honmani.reader.lookup.NumberWords
import app.honmani.reader.lookup.SentenceContext
import app.honmani.reader.lookup.SpokenForms

/**
 * A tap in the middle of a word means the word: 手袋 for a tap on 袋, はいりこんで for one on its り (not 離婚, りこん).
 * About half the characters of a book stand inside a word. Where words begin comes from the split the word marks use
 * ([app.honmani.reader.data.words.WordMarker.wordStart]); a selection still takes exactly what it marks.
 */
class WholeWord(
    /** Where in a sentence the word begins that the character at an index is inside; null if it begins there, or nobody knows. */
    private val wordStart: suspend (sentence: String, index: Int) -> Int?,
    private val lookup: suspend (text: String, ruby: List<RubySpan>) -> LookupResult,
) {
    /** [tap] from the start of its word and what was found there; null: the tapped character is looked up as it is. */
    suspend fun of(tap: TapLookup): Pair<TapLookup, LookupResult>? {
        if (tap.bySelection) return null
        number(tap)?.let { return it }
        // The ー of カッコいー means the word it draws out, not the sign.
        val leansOn = JapaneseText.letterBeforeMark(tap.sentence, tap.sentenceOffset)
        val start = SpokenForms.startAround(tap.sentence, tap.sentenceOffset) ?: wordStart(tap.sentence, leansOn ?: tap.sentenceOffset) ?: leansOn
        val word = start?.let(tap::fromWordStart) ?: return pair(tap) ?: mixedSpelling(tap)
        val found = SentenceContext.apply(lookup(word.text, word.ruby), word.sentence, word.sentenceOffset)
        // Nothing begins at the start of a name: ジョウフクイン, not ョウフクイン, is what is not in the dictionaries.
        // Nor is a word that only sounds like its end: 蒸す for the ム of トムさん.
        if (found.entries.isEmpty() && Segmenter.isKatakana(tap.text.first())) {
            val inName = word.text.take(word.back).all(Segmenter::isKatakana)
            if (lookup(tap.text, tap.ruby).entries.none { !inName || JapaneseText.containsKatakana(it.term.expression) }) return word to found
        }
        if (leansOn != null) return if (found.entries.isEmpty()) null else word to found
        // The dictionary's word has to reach the tapped character.
        if (found.entries.isEmpty() || found.matchedLength <= word.back) return null
        return if (endsAPhrase(tap, word.back, found.matchedLength)) null else word to found
    }

    /** 20歳 for a tap on any of it; the counter alone where the dictionary has no such number (37歳), if a digit was tapped. */
    private suspend fun number(tap: TapLookup): Pair<TapLookup, LookupResult>? {
        val at = tap.sentenceOffset
        val onDigit = tap.sentence.getOrNull(at)?.let(NumberWords::isDigit) ?: return null
        // Where the digits before the tap end: right before it, or before the longer counter it is inside (間 of 3時間).
        val end = if (onDigit) at else (at downTo maxOf(1, at - 3)).firstOrNull {
            NumberWords.isDigit(tap.sentence[it - 1]) && (it == at || it + NumberWords.longCounter(tap.sentence.substring(it)) > at)
        } ?: return null
        val start = end - tap.sentence.take(end).takeLastWhile(NumberWords::isDigit).length
        val digits = NumberWords.digits(tap.sentence.substring(start))
        val long = NumberWords.longCounter(tap.sentence.substring(start + digits))
        suspend fun found(word: TapLookup) = word to SentenceContext.apply(lookup(word.text, word.ruby), word.sentence, word.sentenceOffset)
        (if (start == at) tap else tap.fromWordStart(start))?.let { found(it) }?.takeIf { (_, result) -> result.matchedLength > digits && result.matchedLength >= digits + long }?.let { return it }
        if (long > 0) {
            val whole = if (onDigit) tap.after(start + digits - at) else if (at == start + digits) tap else tap.fromWordStart(start + digits)
            whole?.let { found(it) }?.takeIf { (_, result) -> result.matchedLength >= 2 }?.let { return it }
        }
        if (!onDigit) return null
        val counter = tap.after(start + digits - at) ?: return null
        if (JapaneseText.isHiragana(counter.text[0])) return null
        return found(counter).takeIf { (_, result) -> result.entries.isNotEmpty() }
    }

    /** 小鳥 for a tap on its 鳥, though the split takes the two for words of their own. */
    private suspend fun pair(tap: TapLookup): Pair<TapLookup, LookupResult>? {
        val at = tap.sentenceOffset
        // Over furigana the panel has already looked for the word of the whole base.
        if (tap.rubyBase != null || at < 1 || !JapaneseText.isKanji(tap.sentence[at].code) || !JapaneseText.isKanji(tap.sentence[at - 1].code)) return null
        if (at > 1 && JapaneseText.isKanji(tap.sentence[at - 2].code) || lookup(tap.text, tap.ruby).matchedLength != 1) return null
        val word = tap.fromWordStart(at - 1) ?: return null
        val found = SentenceContext.apply(lookup(word.text, word.ruby), word.sentence, word.sentenceOffset)
        return if (found.matchedLength == 2) word to found else null
    }

    /** 日よう日 for a tap on よう or the last 日. */
    private suspend fun mixedSpelling(tap: TapLookup): Pair<TapLookup, LookupResult>? {
        val at = tap.sentenceOffset
        for (start in at - 1 downTo maxOf(0, at - MIXED_REACH)) {
            val c = tap.sentence[start]
            if (!JapaneseText.isHiragana(c) && !JapaneseText.isKanji(c.code)) return null
            if (!JapaneseText.isKanji(c.code) || start > 0 && JapaneseText.isKanji(tap.sentence[start - 1].code)) continue
            val word = tap.fromWordStart(start)?.takeIf { MixedSpelling.couldBe(it.text) } ?: continue
            val found = SentenceContext.apply(lookup(word.text, word.ruby), word.sentence, word.sentenceOffset)
            if (found.entries.firstOrNull()?.mixedSpelling == true && found.matchedLength > word.back) return word to found
        }
        return null
    }

    /** 旅人 in 空の旅人, 取る in 帽子を取る: a word after a particle that reaches as far as the phrase is meant by itself. */
    private suspend fun endsAPhrase(tap: TapLookup, back: Int, length: Int): Boolean {
        val before = tap.sentence[tap.sentenceOffset - 1]
        if (back < 2 || before != 'を' && (before !in PARTICLES || !JapaneseText.isKanji(tap.text.codePointAt(0)))) return false
        val own = lookup(tap.text, tap.ruby)
        return own.entries.isNotEmpty() && own.matchedLength >= 2 && back + own.matchedLength >= length
    }

    private companion object {
        const val PARTICLES = "がのにへで"

        /** How far before the tapped character such a word may begin. */
        const val MIXED_REACH = 5
    }
}
