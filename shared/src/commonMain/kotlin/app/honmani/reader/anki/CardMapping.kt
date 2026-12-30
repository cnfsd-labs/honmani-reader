package app.honmani.reader.anki

import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.PitchAccent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A note type of AnkiDroid as the settings and the exporter see it. */
data class AnkiNoteTypeInfo(val id: Long, val name: String, val fields: List<String>)

/**
 * What Honmani can put into a field of the reader's own note type ([CardStyle.CUSTOM]). Most
 * are the text of one of Honmani's own fields ([AnkiCard], [SentenceCard]), so a card reads the
 * same whichever note type it lands in; the rest is what other mining note types ask for (Lapis:
 * every dictionary, pitch as number and name, a number to sort by, an "x" that turns a card on).
 * The names are stored: add, never rename.
 */
enum class CardSource {
    /** The word as written. */
    WORD,

    /** The reading in kana. */
    READING,

    /** The word with `<ruby>` furigana. */
    FURIGANA,

    /** The word with Anki's furigana brackets (`漢字[かんじ]`). */
    FURIGANA_PLAIN,

    /** The meanings, a numbered list if there are several. */
    MEANING,

    /** The meanings of every dictionary, each under its title. */
    GLOSSARY,

    /** The meanings of one dictionary the reader chose ([FieldMapping.dictionaries]); empty if it does not have the word. */
    DICTIONARY,

    /** The sentence with the looked-up text in `<b>`. */
    SENTENCE_MARKED,

    /** The sentence as it is, or the word if none was stored. */
    SENTENCE_PLAIN,

    /** The sentence with Anki's furigana brackets, the looked-up text in `<b>`. */
    SENTENCE_FURIGANA,

    BOOK,
    WORD_AUDIO,
    SENTENCE_AUDIO,

    /** Pitch accent as HTML. */
    PITCH,

    /** The downsteps as numbers: `[0], [2]`. */
    PITCH_POSITION,

    /** The patterns by name: `heiban`, `atamadaka`, `nakadaka`, `odaka`. */
    PITCH_CATEGORY,
    FREQUENCY,

    /** The rank alone, for sorting cards by how common the word is. */
    FREQUENCY_RANK,

    /** Optional image HTML (`<img src="…">`), such as a manga panel screenshot. */
    PICTURE,

    /** Always `x`: note types such as Lapis switch a kind of card on with any text in a field. */
    TICK,
    ;

    /** This source's text for [content]; the media sources are the strings given. */
    fun render(
        content: CardContent,
        wordAudio: String = "",
        sentenceAudio: String = "",
        picture: String = "",
    ): String = renderAll(content, wordAudio, sentenceAudio, picture).getValue(this)

    companion object {
        /** Every source's text for [content], worked out once. */
        fun renderAll(
            content: CardContent,
            wordAudio: String = "",
            sentenceAudio: String = "",
            picture: String = "",
        ): Map<CardSource, String> {
            val honmani = AnkiCard.FIELDS.zip(AnkiCard.fields(content, wordAudio, sentenceAudio, picture)).toMap()
            val reading = content.reading.ifEmpty { content.expression }
            return mapOf(
                WORD to honmani.getValue("Word"),
                READING to honmani.getValue("Reading"),
                FURIGANA to honmani.getValue("Furigana"),
                FURIGANA_PLAIN to honmani.getValue(AnkiCard.PLAIN_FURIGANA),
                MEANING to honmani.getValue("Meaning"),
                // Which one is the field's to say.
                DICTIONARY to "",
                GLOSSARY to AnkiCard.glossary(content.glossary, content.senses),
                SENTENCE_MARKED to honmani.getValue("Sentence"),
                SENTENCE_PLAIN to SentenceCard.sentence(content),
                SENTENCE_FURIGANA to content.sentenceFurigana.ifEmpty { SentenceCard.sentence(content) },
                BOOK to honmani.getValue("Book"),
                WORD_AUDIO to wordAudio,
                SENTENCE_AUDIO to sentenceAudio,
                PITCH to honmani.getValue("Pitch"),
                PITCH_POSITION to content.pitches.filter { PitchAccent.category(reading, it) != null }.joinToString(", ") { "[$it]" },
                PITCH_CATEGORY to content.pitches.mapNotNull { PitchAccent.category(reading, it) }.distinct().joinToString(","),
                FREQUENCY to honmani.getValue("Frequency"),
                FREQUENCY_RANK to rank(content.frequency),
                PICTURE to picture,
                TICK to "x",
            )
        }

        /** The rank in a label such as "Jiten #1,234㋕": the number after its last `#`, else its last number. */
        private fun rank(label: String?): String {
            if (label == null) return ""
            val tail = if ('#' in label) label.substringAfterLast('#') else label
            val numbers = Regex("[0-9][0-9,.]*").findAll(tail).map { it.value.filter(Char::isDigit) }.toList()
            return (if ('#' in label) numbers.firstOrNull() else numbers.lastOrNull()).orEmpty()
        }

        fun fromName(name: String?): CardSource? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Which [CardSource] fills which field of the reader's note type: field name to source. A field
 * has at most one source, a source may fill several fields, and fields left out stay empty.
 * [dictionaries]: the dictionary of each field with [CardSource.DICTIONARY], by its [LookupGroups.shortTitle].
 */
data class FieldMapping(val sources: Map<String, CardSource>, val dictionaries: Map<String, String> = emptyMap()) {
    /** The first of [fieldNames] that [source] fills. */
    fun fieldFor(source: CardSource, fieldNames: List<String>): String? =
        fieldNames.firstOrNull { sources[it] == source }

    fun uses(source: CardSource, fieldNames: List<String>): Boolean = fieldFor(source, fieldNames) != null

    /** The same mapping without fields that [fieldNames] doesn't have (a note type that changed). */
    fun restrictedTo(fieldNames: List<String>): FieldMapping = FieldMapping(sources.filterKeys { it in fieldNames }, dictionaries.filterKeys { it in fieldNames })

    /** The field values for [fieldNames], in their order; unmapped fields are empty. */
    fun fill(
        fieldNames: List<String>,
        content: CardContent,
        wordAudio: String,
        sentenceAudio: String,
        picture: String = "",
    ): List<String> {
        val rendered = CardSource.renderAll(content, wordAudio, sentenceAudio, picture)
        return fieldNames.map { name ->
            if (sources[name] == CardSource.DICTIONARY) {
                content.glossary.firstOrNull { LookupGroups.shortTitle(it.dictionary) == dictionaries[name] }?.let { AnkiCard.meaning(it.senses) }.orEmpty()
            } else {
                sources[name]?.let(rendered::getValue).orEmpty()
            }
        }
    }

    companion object {
        val EMPTY = FieldMapping(emptyMap())

        /** The mappings of several note types as stored in the settings: `{"Note type":{"Field":"SOURCE"}}`, with `DICTIONARY:title`. */
        fun toJson(byNoteType: Map<String, FieldMapping>): String = JsonObject(
            byNoteType.mapValues { (_, mapping) ->
                JsonObject(mapping.sources.mapValues { (field, source) -> JsonPrimitive(source.name + mapping.dictionaries[field]?.let { ":$it" }.orEmpty()) })
            },
        ).toString()

        /**
         * Reads [toJson]'s text; unreadable text gives nothing, and a damaged note type or field is
         * dropped on its own (the others stay), as are unknown sources.
         */
        fun fromJson(text: String?): Map<String, FieldMapping> {
            if (text.isNullOrBlank()) return emptyMap()
            val root = try {
                Json.parseToJsonElement(text) as? JsonObject
            } catch (_: IllegalArgumentException) {
                null
            } ?: return emptyMap() // Not JSON or not the shape we wrote (a damaged backup).
            return root.mapNotNull { (noteType, fields) ->
                val stored = (fields as? JsonObject)?.mapNotNull { (field, source) -> (source as? JsonPrimitive)?.contentOrNull?.let { field to it } }
                    ?: return@mapNotNull null
                val dictionaries = stored.filter { ':' in it.second }.associate { (field, text) -> field to text.substringAfter(':') }
                noteType to FieldMapping(stored.mapNotNull { (field, text) -> CardSource.fromName(text.substringBefore(':'))?.let { field to it } }.toMap(), dictionaries)
            }.toMap()
        }
    }
}

/** The note types [MappingPresets] knows by their field names. */
enum class PresetName(val label: String) {
    LAPIS("Lapis"),
    JPMN("Marvin’s Mining Note"),
}

/** A guessed [mapping]; [preset] is set if the note type looks like a well-known one. */
data class PresetGuess(val mapping: FieldMapping, val preset: PresetName?)

/** Guesses a [FieldMapping] from a note type's field names, so most readers only press Save. */
object MappingPresets {
    private val LAPIS = mapOf(
        "expression" to CardSource.WORD,
        "expressionreading" to CardSource.READING,
        // Lapis writes its furigana in Anki's bracket notation.
        "expressionfurigana" to CardSource.FURIGANA_PLAIN,
        "sentence" to CardSource.SENTENCE_MARKED,
        "sentencefurigana" to CardSource.SENTENCE_FURIGANA,
        "maindefinition" to CardSource.MEANING,
        "glossary" to CardSource.GLOSSARY,
        "expressionaudio" to CardSource.WORD_AUDIO,
        "sentenceaudio" to CardSource.SENTENCE_AUDIO,
        "miscinfo" to CardSource.BOOK,
        "pitchposition" to CardSource.PITCH_POSITION,
        "pitchcategories" to CardSource.PITCH_CATEGORY,
        "frequency" to CardSource.FREQUENCY,
        "freqsort" to CardSource.FREQUENCY_RANK,
        "picture" to CardSource.PICTURE,
    )

    private val JPMN = mapOf(
        "word" to CardSource.WORD,
        "wordreading" to CardSource.FURIGANA_PLAIN,
        "wordreadinghiragana" to CardSource.READING,
        "wordaudio" to CardSource.WORD_AUDIO,
        "sentence" to CardSource.SENTENCE_MARKED,
        "sentencereading" to CardSource.SENTENCE_FURIGANA,
        "sentenceaudio" to CardSource.SENTENCE_AUDIO,
        "primarydefinition" to CardSource.MEANING,
        "extradefinitions" to CardSource.GLOSSARY,
        "frequencysort" to CardSource.FREQUENCY_RANK,
        "frequency" to CardSource.FREQUENCY,
        "picture" to CardSource.PICTURE,
    )

    private val GENERIC = mapOf(
        "word" to CardSource.WORD,
        "expression" to CardSource.WORD,
        "front" to CardSource.WORD,
        "vocab" to CardSource.WORD,
        "vocabulary" to CardSource.WORD,
        "term" to CardSource.WORD,
        "単語" to CardSource.WORD,
        "表現" to CardSource.WORD,
        "reading" to CardSource.READING,
        "expressionreading" to CardSource.READING,
        "kana" to CardSource.READING,
        "読み" to CardSource.READING,
        "よみ" to CardSource.READING,
        "meaning" to CardSource.MEANING,
        "meanings" to CardSource.MEANING,
        "definition" to CardSource.MEANING,
        "definitions" to CardSource.MEANING,
        "translation" to CardSource.MEANING,
        "back" to CardSource.MEANING,
        "sentence" to CardSource.SENTENCE_MARKED,
        "sentencefurigana" to CardSource.SENTENCE_FURIGANA,
        "example" to CardSource.SENTENCE_MARKED,
        "例文" to CardSource.SENTENCE_MARKED,
        "book" to CardSource.BOOK,
        "source" to CardSource.BOOK,
        "audio" to CardSource.WORD_AUDIO,
        "wordaudio" to CardSource.WORD_AUDIO,
        "expressionaudio" to CardSource.WORD_AUDIO,
        "sentenceaudio" to CardSource.SENTENCE_AUDIO,
        "pitch" to CardSource.PITCH,
        "pitchaccent" to CardSource.PITCH,
        "pitchposition" to CardSource.PITCH_POSITION,
        "pitchcategory" to CardSource.PITCH_CATEGORY,
        "pitchcategories" to CardSource.PITCH_CATEGORY,
        "glossary" to CardSource.GLOSSARY,
        "frequency" to CardSource.FREQUENCY,
        "freqsort" to CardSource.FREQUENCY_RANK,
        "frequencysort" to CardSource.FREQUENCY_RANK,
        "picture" to CardSource.PICTURE,
    )

    /** The first of [noteTypes] that is a well-known one for Japanese words, with its mapping. */
    fun wellKnown(noteTypes: List<AnkiNoteTypeInfo>): Pair<AnkiNoteTypeInfo, FieldMapping>? = noteTypes.firstNotNullOfOrNull { type ->
        detect(type.fields).takeIf { it.preset != null && it.mapping.uses(CardSource.WORD, type.fields) }?.let { type to it.mapping }
    }

    fun guess(fieldNames: List<String>): FieldMapping = detect(fieldNames).mapping

    fun detect(fieldNames: List<String>): PresetGuess {
        val keys = fieldNames.map { key(it) }.toSet()
        val preset = when {
            "expression" in keys && "expressionreading" in keys && ("maindefinition" in keys || "sentencefurigana" in keys) ->
                PresetName.LAPIS
            "word" in keys && ("wordreadinghiragana" in keys || "primarydefinition" in keys) -> PresetName.JPMN
            else -> null
        }
        val sources = mutableMapOf<String, CardSource>()
        for (name in fieldNames) {
            val k = key(name)
            val source = when (preset) {
                PresetName.LAPIS -> if (k == "glossary" && "maindefinition" !in keys) CardSource.MEANING else LAPIS[k]
                PresetName.JPMN -> JPMN[k]
                null -> GENERIC[k]
            }
            if (source != null) sources[name] = source
        }
        return PresetGuess(FieldMapping(sources), preset)
    }

    private fun key(name: String) = name.trim().lowercase()
}

/** Why the reader's own note type can't take cards. */
enum class CustomProblem {
    /** [CardStyle.CUSTOM] is on but no note type was ever chosen (for example after a restore). */
    NOT_CHOSEN,

    /** The note type is not in AnkiDroid any more. */
    MISSING,

    /** No field of the note type is set to take the word. */
    NO_WORD_FIELD,
}

/** The reader's own note type in AnkiDroid, with its mapping, ready to take cards. */
class CustomNoteType(val id: Long, val name: String, val fieldNames: List<String>, val mapping: FieldMapping) {
    val wordIndex: Int = fieldNames.indexOfFirst { mapping.sources[it] == CardSource.WORD }
    val readingIndex: Int? = fieldNames.indexOfFirst { mapping.sources[it] == CardSource.READING }.takeIf { it >= 0 }

    val usesWordAudio = mapping.uses(CardSource.WORD_AUDIO, fieldNames)
    val usesSentenceAudio = mapping.uses(CardSource.SENTENCE_AUDIO, fieldNames)
    val usesSentenceFurigana = mapping.uses(CardSource.SENTENCE_FURIGANA, fieldNames)
    val usesPicture = mapping.uses(CardSource.PICTURE, fieldNames)

    fun fields(
        content: CardContent,
        wordAudio: String,
        sentenceAudio: String,
        picture: String = "",
    ): List<String> = mapping.fill(fieldNames, content, wordAudio, sentenceAudio, picture)

    /** What identifies [content] among the notes: the word and, if the type has a reading field, the reading. */
    fun key(expression: String, reading: String): Pair<String, String> =
        AnkiCard.escape(expression) to
            (if (readingIndex != null) AnkiCard.escape(reading.ifEmpty { expression }) else "")

    fun key(content: CardContent): Pair<String, String> = key(content.expression, content.reading)

    /** The key of an existing note's [fields], as [key] makes it. */
    fun key(fields: List<String>): Pair<String, String> =
        fields.getOrNull(wordIndex).orEmpty() to (readingIndex?.let { fields.getOrNull(it) }.orEmpty())
}

/** Finds the reader's own note type; shared by adding cards and checking against Anki. */
sealed interface CustomResolution {
    data class Ready(val type: CustomNoteType) : CustomResolution

    data class Unusable(val name: String, val problem: CustomProblem) : CustomResolution
}

/**
 * The note type chosen in the settings for [CardStyle.CUSTOM]: found by its stored id if that note
 * type still has the stored name, else by its name (then the new id is remembered). The id stays
 * on this phone while the name comes back with a backup, so an id of another name is not trusted.
 * Nothing here changes the note type in AnkiDroid.
 */
fun resolveCustomNoteType(anki: AnkiApi, settings: AnkiSettings): CustomResolution {
    val name = settings.customNoteTypeName.value
        ?: return CustomResolution.Unusable("", CustomProblem.NOT_CHOSEN)
    val types = anki.noteTypes()
    val storedId = settings.noteTypeId(CardStyle.CUSTOM)
    val found = types.firstOrNull { it.id == storedId && it.name == name } ?: types.firstOrNull { it.name == name }
        ?: return CustomResolution.Unusable(name, CustomProblem.MISSING)
    if (found.id != storedId) settings.setNoteTypeId(CardStyle.CUSTOM, found.id)
    val mapping = settings.fieldMapping(name).restrictedTo(found.fields)
    val type = CustomNoteType(found.id, name, found.fields, mapping)
    if (type.wordIndex < 0) return CustomResolution.Unusable(name, CustomProblem.NO_WORD_FIELD)
    return CustomResolution.Ready(type)
}
