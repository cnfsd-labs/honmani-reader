package app.honmani.reader.data.decks

import app.honmani.reader.anki.AnkiWords

/** What a field of a deck's notes is to a Honmani card. */
enum class DeckRole { WORD, READING, MEANING, SENTENCE, SENTENCE_MEANING, WORD_AUDIO, SENTENCE_AUDIO, PICTURE, PITCH, NOTE, MORE_NOTES }

/** Which field of a note type holds what: a proposal by the fields' names and what they hold, which the reader can change. */
object DeckFields {
    private const val SAMPLE = 80
    private const val HALF = 0.5

    private val SENTENCE_NAMES = listOf("sentence", "example", "context", "phrase", "例文", "文")
    private val MEANING_NAMES = listOf("meaning", "english", "translation", "definition", "gloss", "back", "意味", "英語", "訳")
    private val READING_NAMES = listOf("reading", "kana", "furigana", "hiragana", "romaji", "読み", "よみ", "かな")
    private val NOTE_NAMES = listOf("note", "hint", "mnemonic", "remark", "comment", "備考", "メモ")
    private val PITCH_NAMES = listOf("pitch", "accent", "アクセント")
    private val AUDIO_NAMES = listOf("audio", "sound", "音声")

    fun guess(names: List<String>, notes: List<List<String>>): Map<DeckRole, Int> {
        if (names.isEmpty()) return emptyMap()
        // Spread over the deck: its first notes may be a welcome.
        val sample = if (notes.size <= SAMPLE) notes else List(SAMPLE) { notes[it * notes.size / SAMPLE] }
        val plain = names.map { it.lowercase() }
        fun share(field: Int, test: (String) -> Boolean): Double {
            val filled = sample.mapNotNull { it.getOrNull(field)?.takeIf(String::isNotBlank) }
            return if (filled.isEmpty()) 0.0 else filled.count(test).toDouble() / filled.size
        }
        fun named(field: Int, words: List<String>) = words.any { it in plain[field] }
        val found = LinkedHashMap<DeckRole, Int>()
        fun free(field: Int) = field !in found.values
        fun first(role: DeckRole, vararg tests: (Int) -> Boolean) {
            for (test in tests) names.indices.firstOrNull { free(it) && test(it) }?.let { found[role] = it; return }
        }

        val sounds = names.indices.filter { field -> share(field) { DeckText.sound(it) != null } >= HALF }
        val pictures = names.indices.filter { field -> share(field) { DeckText.image(it).isNotEmpty() } >= HALF }
        val text = names.indices.filter { it !in pictures && share(it) { html -> DeckText.plain(html).isNotEmpty() } > 0 }
        val japanese = text.filter { field -> share(field) { DeckText.hasJapanese(DeckText.plain(it)) } >= HALF }
        val foreign = text - japanese.toSet()

        found[DeckRole.WORD] = AnkiWords.wordField(names, sample).coerceAtMost(names.lastIndex)
        AnkiWords.readingField(names)
            ?.takeIf { free(it) && !named(it, SENTENCE_NAMES) && share(it) { html -> AnkiWords.kana(html) != null } >= HALF }
            ?.let { found[DeckRole.READING] = it }
        first(DeckRole.READING, { it in japanese && named(it, READING_NAMES) && !named(it, SENTENCE_NAMES) && share(it) { html -> AnkiWords.kana(html) != null } >= HALF })

        val length = names.indices.associateWith { field ->
            sample.mapNotNull { it.getOrNull(field)?.let(DeckText::plain)?.length?.takeIf { size -> size > 0 } }.sorted().let { it.getOrElse(it.size / 2) { 0 } }
        }
        val wordLength = length.getValue(found.getValue(DeckRole.WORD))
        first(
            DeckRole.SENTENCE,
            { it in japanese && named(it, SENTENCE_NAMES) && !named(it, READING_NAMES + MEANING_NAMES + AUDIO_NAMES + "cloze") },
            { it in japanese && !named(it, READING_NAMES + MEANING_NAMES) && length.getValue(it) >= maxOf(6, wordLength * 3) },
        )
        first(
            DeckRole.MEANING,
            { it in foreign && named(it, MEANING_NAMES) && !named(it, SENTENCE_NAMES + AUDIO_NAMES) },
            { it in foreign && it !in sounds && !named(it, SENTENCE_NAMES) && share(it) { html -> DeckText.plain(html).any { c -> c.isLetter() } } >= HALF },
        )
        if (DeckRole.SENTENCE in found) {
            first(DeckRole.SENTENCE_MEANING, { it in foreign && named(it, SENTENCE_NAMES) && !named(it, AUDIO_NAMES) && share(it) { html -> DeckText.plain(html).any { c -> c.isLetter() } } >= HALF })
            sounds.firstOrNull { named(it, SENTENCE_NAMES) }?.let { found[DeckRole.SENTENCE_AUDIO] = it }
        }
        sounds.firstOrNull { it != found[DeckRole.SENTENCE_AUDIO] && !named(it, SENTENCE_NAMES) }?.let { found[DeckRole.WORD_AUDIO] = it }
        pictures.firstOrNull()?.let { found[DeckRole.PICTURE] = it }
        // All of the deck, not the sample: a Kaishi deck has a note on 56 of its 1,501 words. Words, not the number of a "note id".
        fun isNote(field: Int): Boolean {
            if (!named(field, NOTE_NAMES) || field in sounds || field in pictures) return false
            val told = notes.mapNotNull { note -> note.getOrNull(field)?.let(DeckText::plain)?.takeIf { it.isNotEmpty() } }
            return told.isNotEmpty() && told.count { it.any(Char::isLetter) } >= told.size * HALF
        }
        first(DeckRole.PITCH, { named(it, PITCH_NAMES) && !named(it, NOTE_NAMES) && share(it) { html -> DeckText.downstep(html, null) != null } >= HALF })
        // Those on the word itself before those on its accent.
        first(DeckRole.NOTE, { isNote(it) && !named(it, PITCH_NAMES) }, ::isNote)
        if (DeckRole.NOTE in found) first(DeckRole.MORE_NOTES, ::isNote)
        return found
    }
}
