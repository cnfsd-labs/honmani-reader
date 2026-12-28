package app.honmani.reader.lookup

import app.honmani.reader.anki.AnkiCard

/** A sentence in Anki's own furigana notation, for note types with a field for it (`{{furigana:SentenceFurigana}}`). */
object SentenceFurigana {
    /**
     * [sentence] with the readings of its kanji, the looked-up text ([start] until [end]) in bold: it is read as
     * [reading], everything else as [segment] says ([TextReading.of]). Escaped for a field.
     */
    suspend fun of(sentence: String, start: Int, end: Int, reading: String, segment: suspend (String) -> Pair<Int, String>?): String {
        val from = start.coerceIn(0, sentence.length)
        val to = end.coerceIn(from, sentence.length)
        val out = StringBuilder()
        append(out, sentence.substring(0, from), segment)
        if (to > from) {
            // The notation's space goes before the bold: inside it, the word would begin with a gap.
            val word = AnkiCard.plainFurigana(sentence.substring(from, to), reading)
            if (out.isNotEmpty() && '[' in word) out.append(' ')
            out.append("<b>").append(word).append("</b>")
        }
        append(out, sentence.substring(to), segment)
        return out.toString()
    }

    private suspend fun append(out: StringBuilder, text: String, segment: suspend (String) -> Pair<Int, String>?) {
        TextReading.parts(text, segment) { part, reading ->
            val written = if (reading == null) AnkiCard.escape(part) else AnkiCard.plainFurigana(part, reading)
            if (reading != null && out.isNotEmpty() && '[' in written) out.append(' ')
            out.append(written)
        }
    }
}
