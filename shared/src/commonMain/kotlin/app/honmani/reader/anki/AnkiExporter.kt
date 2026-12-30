package app.honmani.reader.anki

import app.honmani.reader.data.decks.DeckExtras
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.SentenceFurigana
import app.honmani.reader.lookup.TextReading
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The outcome of adding a word to Anki. */
sealed interface AnkiResult {
    /** Added; [audioProblem] is set if the card went in without audio. */
    data class Added(val noteId: Long, val audioProblem: VoiceProblem? = null) : AnkiResult

    data object AlreadyInAnki : AnkiResult

    data object NotInstalled : AnkiResult

    data object NoPermission : AnkiResult

    /** AnkiDroid didn't take it, for example because it was never opened (no collection yet). */
    data object Refused : AnkiResult

    /**
     * The reader's own note type can't take the card ([problem]); nothing was added. [name] is
     * the note type's name, empty if none was ever chosen.
     */
    data class CustomUnusable(val name: String, val problem: CustomProblem) : AnkiResult

    /** A card just added could not be taken back ([AnkiExporter.takeBack]). */
    data object NotTakenBack : AnkiResult

    /** Something unexpected went wrong on AnkiDroid's side; [reason] picks the sentence (the detail goes to logcat). */
    data class Failed(val reason: FailureReason) : AnkiResult
}

/**
 * Adds saved words to AnkiDroid as Honmani cards ([AnkiCard]): sets up the note type and the
 * deck chosen in [AnkiSettings], skips words already there, and attaches audio from the chosen
 * voice. Also writes words for Anki on a computer: as a package with audio ([ankiPackage]) or as
 * a text file ([textFile]).
 */
class AnkiExporter(
    private val anki: AnkiApi,
    private val settings: AnkiSettings,
    private val words: WordRepository,
    private val phoneVoice: () -> CardVoice,
    /** Where audio waits until AnkiDroid has copied it (shared through the file provider). */
    private val audioDir: File,
    /**
     * The sentence of a card as a recording from the book's audiobook ([app.honmani.reader.readaloud.SentenceClips]),
     * null if there is none. The file stays the cache's: it is copied, never deleted here.
     */
    private val clip: suspend (CardContent) -> File? = { null },
    /** The word at the start of a text: its length and how it is read ([app.honmani.reader.lookup.TextReading.of]). */
    private val readingAt: suspend (String) -> Pair<Int, String>? = { null },
    /** What the reader's Anki decks have for a word: recordings by people and pictures, which go before a made voice. */
    private val ofDeck: suspend (expression: String, reading: String) -> DeckExtras? = { _, _ -> null },
    /** The panel a sentence from a manga was read in; null for a book or if it can't be had. */
    private val pictureOf: suspend (ReviewSentence) -> File? = { null },
    /** A person's recording of a word ([WordRecordings]), for cards with audio. */
    private val recordingOf: suspend (expression: String, reading: String) -> File? = { _, _ -> null },
    /** How far a word is in Honmani's reviews, which goes into a package with it. */
    private val progressOf: suspend (WordEntity) -> AnkiPackage.CardProgress? = { null },
    /** What the installed dictionaries say about a word (senses from the best dictionary). */
    private val details: suspend (expression: String, reading: String) -> WordDetails,
) {
    private val mutex = Mutex()

    /**
     * Adds [word] with the sentence of [lookup], or of its latest lookup if null. With [deferred],
     * the word's "in Anki" mark (word id to note id) is put there instead of written, so a caller
     * adding many can write them in one go ([WordRepository.setAnkiNotes]). Without [speak] the voice is
     * not asked (a caller adding many stops asking after it failed once).
     */
    suspend fun add(
        word: WordEntity,
        lookup: WordLookupEntity? = null,
        deferred: MutableMap<Long, Long>? = null,
        speak: Boolean = true,
    ): AnkiResult = insert(content(word, lookup), deferred, speak)

    /** [words] as a text file for Anki's import ([AnkiTextFile]), for the chosen deck. */
    suspend fun textFile(words: List<WordEntity>): String {
        val cards = words.map { content(it, null).withoutHalfQuotes() }
        return AnkiTextFile.text(cards, settings.deck.value) { settings.tagsFor(it.bookTitle) }
    }

    /**
     * [words] as an Anki package ([AnkiPackage]) for the chosen deck, written to [out], with
     * audio from the chosen voice. [onProgress] gets the number of words done. Returns why
     * cards went in without audio, if they did (the voice is not asked again after a failure).
     */
    suspend fun ankiPackage(words: List<WordEntity>, out: OutputStream, onProgress: (Int) -> Unit = {}): VoiceProblem? =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val dir = File(audioDir, "package").apply {
                    deleteRecursively()
                    mkdirs()
                }
                try {
                    val model = settings.cardStyle.value.model
                    val voice = settings.voice(phoneVoice)
                    var problem: VoiceProblem? = null
                    val notes = words.mapIndexed { i, word ->
                        val content = content(word, null)
                        val deck = ofDeck(word.expression, word.reading)
                        val media = mutableListOf<File>()
                        var wordAudio = ""
                        var sentenceAudio = ""
                        var picture = ""
                        /** Puts [file] into the package under [name]; null if it vanished or the disk is full: the card goes without it. */
                        fun pack(file: File, name: String): String? {
                            val copy = File(dir, name + "." + file.extension.ifBlank { "png" })
                            return try {
                                if (!copy.exists()) file.copyTo(copy)
                                media += copy
                                copy.name
                            } catch (e: IOException) {
                                logWarning("Honmani.anki", "Copying a card's file failed", e)
                                copy.delete()
                                null
                            }
                        }
                        (content.pictureFile ?: deck?.picture)?.takeIf { it.isFile }?.let { file ->
                            pack(file, pictureName(file))?.let { picture = "<img src=\"$it\">" }
                        }
                        (deck?.wordAudio?.takeIf { it.isFile } ?: recordingFor(content))?.let { file -> pack(file, recordingName(file))?.let { wordAudio = "[sound:$it]" } }
                        val clip = findClip(content)
                        val sentence = clip ?: deck?.sentenceOf(content)
                        if (sentence != null) {
                            pack(sentence, if (clip != null) clipName(sentence) else recordingName(sentence))?.let { sentenceAudio = "[sound:$it]" }
                        }
                        if (voice != null && problem == null) {
                            try {
                                if (wordAudio.isEmpty()) wordAudio = packageSound(voice, spokenWord(content), dir, media)
                                // Too long for the voice: this card's sentence goes without audio, the rest go on.
                                if (sentenceAudio.isEmpty() && content.sentence.isNotBlank() &&
                                    content.sentence.length <= voice.maxInputLength
                                ) {
                                    val rate = settings.sentenceSpeed.value.rate
                                    sentenceAudio = packageSound(voice, content.sentence, dir, media, rate)
                                }
                            } catch (e: VoiceException) {
                                problem = e.problem
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                // Any other voice error costs this card its audio, not the whole package.
                                logWarning("Honmani.anki", "The voice failed for a package card", e)
                                problem = VoiceProblem.FAILED
                            }
                        }
                        onProgress(i + 1)
                        AnkiPackage.Note(model.build(content.withoutHalfQuotes(), wordAudio, sentenceAudio, picture), media, tags = settings.tagsFor(content.bookTitle), progress = progressOf(word))
                    }
                    AnkiPackage.write(notes, settings.deck.value, dir, out, model = model)
                    problem
                } finally {
                    dir.deleteRecursively()
                }
            }
        }

    /** What the voice says for the word: its reading (or corrected furigana), as a voice can misread kanji, never kana. */
    private fun spokenWord(content: CardContent): String =
        FuriganaOverride.reading(content.expression, content.reading, content.furigana).ifEmpty { content.expression }

    private suspend fun recordingFor(content: CardContent): File? =
        if (settings.audio.value == CardAudio.OFF) null else recordingOf(content.expression, spokenWord(content))

    /** Speaks [text] into [dir] for a package and returns the field's `[sound:…]`. */
    private suspend fun packageSound(voice: CardVoice, text: String, dir: File, media: MutableList<File>, rate: Double = 1.0): String {
        val file = File(dir, soundName(voice, text, rate) + "." + voice.extension)
        if (!file.exists()) voice.speak(text, file, rate)
        media += file
        return "[sound:${file.name}]"
    }

    /** The card for [word] with the sentence of [lookup] (null: the latest). */
    private suspend fun content(word: WordEntity, lookup: WordLookupEntity?): CardContent {
        // A deck's word that was never met in a book has the deck's sentence.
        val deck = ofDeck(word.expression, word.reading)
        val decks = deck?.takeIf { lookup == null && word.lastSentence.isBlank() }
        val sentence = decks?.card?.sentence ?: lookup?.sentence ?: word.lastSentence
        val start = decks?.card?.start ?: lookup?.surfaceStart ?: word.lastSurfaceStart
        val end = decks?.card?.end ?: lookup?.surfaceEnd ?: word.lastSurfaceEnd
        val book = decks?.deck ?: if (lookup != null) lookup.bookTitle else word.lastBookTitle
        // A saved word keeps only the title of its latest lookup's book; the clips find the book by it.
        val bookId = lookup?.bookId
        val found = try {
            details(word.expression, word.reading)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Honmani.anki", "Word details for a card failed", e)
            WordDetails()
        }
        return CardContent(
            expression = word.expression,
            reading = word.reading,
            senses = ownMeaning(word.gloss, found, deck),
            sentence = sentence,
            surfaceStart = start,
            surfaceEnd = end,
            bookTitle = book,
            bookId = bookId,
            pitches = (listOfNotNull(deck?.card?.pitch) + found.pitches).distinct(),
            frequency = found.frequency,
            glossary = found.glossary,
            furigana = word.furigana,
            sentenceMeaning = deck?.card?.takeIf { it.sentence == sentence }?.sentenceMeaning.orEmpty(),
            note = word.note,
            pictureFile = if (decks != null) null else (lookup ?: words.latestLookups(word.id).firstOrNull { it.sentence == sentence })
                ?.takeIf { it.manga != null }?.let { pictureOf(ReviewSentences.of(it)) },
        )
    }

    /**
     * The meaning on a card. Normally all the dictionary says; a saved [gloss] that is not a dictionary's first sense was
     * chosen (another sense, the reader's own words or an Anki deck's meaning) and stands alone, as on the review card.
     */
    private fun ownMeaning(gloss: String, found: WordDetails, deck: DeckExtras?): List<List<String>> {
        if (gloss.isNotBlank() && gloss == deck?.card?.gloss?.take(WordRepository.MAX_GLOSS_LENGTH)) return listOf(listOf(gloss))
        val firsts = (listOf(found.senses) + found.glossary.map { it.senses }).mapNotNull { senses -> senses.firstOrNull()?.joinToString("; ")?.take(WordRepository.MAX_GLOSS_LENGTH) }
        return if (found.senses.isNotEmpty() && (gloss.isBlank() || gloss in firsts)) found.senses else listOf(listOf(gloss))
    }

    /** [content] of a lookup, with the meaning the reader chose for the saved word. */
    private suspend fun withOwnMeaning(content: CardContent): CardContent {
        val gloss = words.find(content.expression, content.reading)?.gloss.orEmpty()
        if (gloss.isBlank() || content.senses.isEmpty()) return content
        val found = WordDetails(senses = content.senses, glossary = content.glossary)
        return content.copy(senses = ownMeaning(gloss, found, ofDeck(content.expression, content.reading)))
    }

    /** The deck's recording of the sentence, if the card shows the deck's sentence. */
    private fun DeckExtras.sentenceOf(content: CardContent): File? =
        sentenceAudio?.takeIf { it.isFile && content.sentence.isNotBlank() && content.sentence == card.sentence }

    /** Adds a card for [content] and marks the saved word, if there is one, as in Anki. */
    suspend fun add(content: CardContent, deferred: MutableMap<Long, Long>? = null, speak: Boolean = true): AnkiResult =
        insert(withOwnMeaning(content), deferred, speak)

    private suspend fun insert(content: CardContent, deferred: MutableMap<Long, Long>?, speak: Boolean): AnkiResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                addLocked(content, deferred, speak)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // AnkiDroid's provider throws for problems on its side; never let that close the app.
                logWarning("Honmani.anki", "Adding a card failed", e)
                AnkiResult.Failed(FailureReason.of(e))
            }
        }
    }

    /**
     * Whether the reader's own note type ([CardStyle.CUSTOM]) has this word already, also from another app or a computer. The other
     * card types are only Honmani's, which remembers its notes. False if AnkiDroid can't be asked.
     */
    suspend fun hasNote(expression: String, reading: String): Boolean = settings.cardStyle.value == CardStyle.CUSTOM && withContext(Dispatchers.IO) {
        try {
            if (anki.packageName() == null || !anki.hasPermission()) return@withContext false
            val custom = (resolveCustomNoteType(anki, settings) as? CustomResolution.Ready)?.type ?: return@withContext false
            val key = custom.key(expression, reading)
            anki.findNotes(custom.id, custom.wordIndex, key.first).any { custom.key(it.fields) == key }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Honmani.anki", "Asking AnkiDroid for a word failed", e)
            false
        }
    }

    /** Undoes an [add] that ended in [AnkiResult.Added]: the note goes, and the word is Honmani's to review again. False if Anki kept it. */
    suspend fun takeBack(expression: String, reading: String, noteId: Long): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                if (!anki.deleteNote(noteId)) return@withContext false
                words.find(expression, reading)?.takeIf { it.ankiNoteId == noteId }?.let { words.setAnkiNote(it.id, null) }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.anki", "Taking back a card failed", e)
                false
            }
        }
    }

    private suspend fun addLocked(content: CardContent, deferred: MutableMap<Long, Long>?, speak: Boolean): AnkiResult {
        if (anki.packageName() == null) return AnkiResult.NotInstalled
        if (!anki.hasPermission()) return AnkiResult.NoPermission
        val style = settings.cardStyle.value
        val model = style.model
        // The reader's own note type is only ever read: no setup, no new fields, no new card template.
        val custom = if (style == CardStyle.CUSTOM) {
            when (val found = resolveCustomNoteType(anki, settings)) {
                is CustomResolution.Ready -> found.type
                is CustomResolution.Unusable -> return AnkiResult.CustomUnusable(found.name, found.problem)
            }
        } else {
            null
        }
        val noteType = custom?.id ?: noteType(style) ?: return AnkiResult.Refused
        val fieldCount = if (custom == null) fieldCount(noteType, model) else custom.fieldNames.size
        val deck = anki.deck(settings.deck.value) ?: return AnkiResult.Refused
        val existing = if (custom != null) {
            val key = custom.key(content)
            anki.findNotes(noteType, custom.wordIndex, key.first).firstOrNull { custom.key(it.fields) == key }?.id
        } else {
            val plain = model.build(content, "", "")
            anki.findNote(noteType, plain[0], plain[1])
        }
        if (existing != null) {
            markInAnki(content, existing, deferred)
            return AnkiResult.AlreadyInAnki
        }

        var audioProblem: VoiceProblem? = null
        val made = mutableListOf<File>()
        try {
            var wordAudio = ""
            var sentenceAudio = ""
            var picture = ""
            val recorded = ofDeck(content.expression, content.reading)
            // The audiobook's recording needs no voice. No clip (or one AnkiDroid won't take) is not a problem: the voice speaks.
            if (custom == null || custom.usesSentenceAudio) {
                val clip = findClip(content)
                val sentence = clip ?: recorded?.sentenceOf(content)
                if (sentence != null) sentenceAudio = recordingSound(sentence, if (clip != null) clipName(sentence) else recordingName(sentence), made)
            }
            if (custom == null || custom.usesWordAudio) {
                (recorded?.wordAudio?.takeIf { it.isFile } ?: recordingFor(content))?.let { wordAudio = recordingSound(it, recordingName(it), made) }
            }
            if (custom == null || custom.usesPicture) {
                (content.pictureFile ?: recorded?.picture)?.let { picture = pictureHtml(it, made) }
            }
            // A note type of the reader's own may have no audio field: then nothing is spoken.
            val voice = if (!speak) null else settings.voice(phoneVoice)?.takeIf { custom == null || custom.usesWordAudio || custom.usesSentenceAudio }
            if (voice != null) {
                try {
                    if ((custom == null || custom.usesWordAudio) && wordAudio.isEmpty()) {
                        wordAudio = sound(voice, spokenWord(content), made)
                    }
                    // A sentence too long for the voice goes without audio; the card still gets its word.
                    if ((custom == null || custom.usesSentenceAudio) && sentenceAudio.isEmpty() &&
                        content.sentence.isNotBlank() && content.sentence.length <= voice.maxInputLength
                    ) {
                        sentenceAudio = sound(voice, content.sentence, made, settings.sentenceSpeed.value.rate)
                    }
                } catch (e: VoiceException) {
                    audioProblem = e.problem
                }
            }
            val shown = content.withoutHalfQuotes()
            val written = if (custom?.usesSentenceFurigana == true) shown.copy(sentenceFurigana = sentenceFurigana(shown)) else shown
            val fields = custom?.fields(written, wordAudio, sentenceAudio, picture)
                ?: model.build(shown, wordAudio, sentenceAudio, picture).take(fieldCount)
            val noteId = anki.addNote(noteType, deck, fields, settings.tagsFor(content.bookTitle)) ?: return AnkiResult.Refused
            markInAnki(content, noteId, deferred)
            return AnkiResult.Added(noteId, audioProblem)
        } finally {
            made.forEach { it.delete() }
        }
    }

    private suspend fun sentenceFurigana(content: CardContent): String {
        if (content.sentence.isBlank()) return ""
        val from = content.surfaceStart.coerceIn(0, content.sentence.length)
        val surface = content.sentence.substring(from, content.surfaceEnd.coerceIn(from, content.sentence.length))
        val reading = TextReading.readingOf(
            surface, content.expression, content.reading.ifEmpty { content.expression },
            matchedExpression = surface.isNotEmpty() && surface.first() == content.expression.first(),
        )
        return SentenceFurigana.of(content.sentence, content.surfaceStart, content.surfaceEnd, reading, readingAt)
    }

    /** Speaks [text], hands the file to AnkiDroid and returns the field's `[sound:…]`. */
    private suspend fun sound(voice: CardVoice, text: String, made: MutableList<File>, rate: Double = 1.0): String {
        val name = soundName(voice, text, rate)
        val file = File(audioDir, "$name.${voice.extension}")
        made += file
        voice.speak(text, file, rate)
        return anki.addSound(file, name) ?: throw VoiceException(VoiceProblem.FAILED)
    }

    /** The clip for [content]'s sentence if the switch is on and there is one; any failure means none. */
    private suspend fun findClip(content: CardContent): File? {
        if (!settings.audiobookSentences.value || content.sentence.isBlank()) return null
        return try {
            clip(content)?.takeIf { it.isFile }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Honmani.anki", "Finding the sentence recording failed", e)
            null
        }
    }

    /** Hands a recording to AnkiDroid as [name] through a copy in [audioDir]; the `[sound:…]` or "" if that failed. */
    private fun recordingSound(file: File, name: String, made: MutableList<File>): String {
        // AnkiDroid takes the stored extension from the file's MIME type, and Android's table calls .m4a "audio/mpeg":
        // the card then said .mp3 over AAC. .mp4 keeps its name (checked on the 7 Pro).
        val copy = File(audioDir, "$name." + if (file.extension == "m4a") "mp4" else file.extension)
        return try {
            audioDir.mkdirs()
            file.copyTo(copy, overwrite = true)
            made += copy
            anki.addSound(copy, name) ?: ""
        } catch (e: Exception) {
            logWarning("Honmani.anki", "Handing the sentence recording to AnkiDroid failed", e)
            ""
        }
    }

    /** Copies [file] into [audioDir] and hands it to Anki via [AnkiApi.addImage]; returns `<img src="…">` or "". */
    private fun pictureHtml(file: File, made: MutableList<File>): String {
        if (!file.isFile) return ""
        val name = pictureName(file)
        val ext = file.extension.ifBlank { "png" }
        val copy = File(audioDir, "$name.$ext")
        return try {
            audioDir.mkdirs()
            file.copyTo(copy, overwrite = true)
            made += copy
            anki.addImage(copy, name) ?: ""
        } catch (e: Exception) {
            logWarning("Honmani.anki", "Handing the panel picture to Anki failed", e)
            ""
        }
    }

    private fun pictureName(file: File) =
        "honmani_pic_" + shortHash(file.name + "\u0000" + file.length() + "\u0000" + file.lastModified())

    /** The clip's file name says book, audio and range, so the name is unique per clip (Anki keeps the first file of a name). */
    private fun clipName(file: File) = "honmani_" + shortHash(file.nameWithoutExtension)

    /** A deck's files are called 0.mp3, 1.mp3, …: the folder and the size tell them apart. */
    private fun recordingName(file: File) = "honmani_" + shortHash(file.path + "\u0000" + file.length())

    /** The rate is part of the name: Anki keeps the first file of a name. */
    private fun soundName(voice: CardVoice, text: String, rate: Double) =
        "honmani_" + shortHash(text + "\u0000" + voice.id + "\u0000" + rate)

    private fun noteType(style: CardStyle): Long? {
        val model = style.model
        val id = settings.noteTypeId(style)?.takeIf { anki.noteTypeExists(it) && noteTypeMatches(it, model) }
            ?: anki.findNoteType(model)
            ?: anki.addNoteType(
                name = model.name,
                fields = model.fields,
                cardName = model.cardName,
                front = model.front,
                back = model.back,
                css = model.css,
            )
            ?: return null
        settings.setNoteTypeId(style, id)
        checkCard(id, model)
        addMissingFields(id, model)
        return id
    }

    /**
     * Whether [noteType] still has [model]'s exact field list (with or without [NoteModel.addedFields]):
     * if the user deleted, renamed, or reordered fields in AnkiDroid, stop reusing it so cards don't
     * fail with an argument-count error or land in the wrong fields.
     */
    private fun noteTypeMatches(noteType: Long, model: NoteModel): Boolean {
        val present = anki.fieldNames(noteType)
        if (present.isEmpty()) return true
        return (0..model.addedFields.size).any { drop -> present == model.fields.dropLast(drop) }
    }

    /** Note types whose missing fields were already tried once in this run. */
    private val fieldsTried = mutableSetOf<Long>()

    /**
     * A note type from an older Honmani lacks the [NoteModel.addedFields]: adds them, once per run.
     * Anki counts that as a change to the collection, so the next AnkiWeb sync goes one way. If
     * AnkiDroid refuses, the cards go in without the field ([fieldCount]).
     */
    private fun addMissingFields(noteType: Long, model: NoteModel) {
        if (model.addedFields.isEmpty() || !fieldsTried.add(noteType)) return
        try {
            val present = anki.fieldNames(noteType)
            if (present.isEmpty()) return
            for (field in model.addedFields) {
                if (field !in present && !anki.addField(noteType, field)) break
            }
        } catch (e: Exception) {
            logWarning("Honmani.anki", "AnkiDroid did not add the field", e)
        }
    }

    /**
     * How many of [model]'s fields [noteType] takes. One made before the [NoteModel.addedFields] gets
     * its cards without them if AnkiDroid refused to add them, see [addMissingFields].
     */
    private fun fieldCount(noteType: Long, model: NoteModel): Int {
        val present = anki.fieldNames(noteType)
        if (present.isEmpty()) return model.fields.size
        return model.fields.size - model.addedFields.count { it !in present }
    }

    /**
     * Once per note type: if its card doesn't show the sentence (AnkiDroid's placeholder card,
     * left behind when setting the card failed when the note type was made), sets Honmani's card.
     * Later edits in Anki are left alone.
     */
    private fun checkCard(noteType: Long, model: NoteModel) {
        if (settings.checkedNoteTypeId == noteType) return
        val front = anki.cardFront(noteType)
        val fine = front != null && "{{Sentence}}" in front
        if (fine || anki.setCard(noteType, model.cardName, model.front, model.back)) {
            settings.checkedNoteTypeId = noteType
        }
    }

    private suspend fun markInAnki(content: CardContent, noteId: Long, deferred: MutableMap<Long, Long>?) {
        val word = words.find(content.expression, content.reading) ?: return
        if (deferred != null) deferred[word.id] = noteId else words.setAnkiNote(word.id, noteId)
    }

    private fun shortHash(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
}
