package app.honmani.reader.data.decks

import kotlinx.coroutines.NonCancellable
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.writeAtomically
import app.honmani.reader.diagnostics.logWarning
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A word of a deck. The names of its [picture], [wordAudio] and [sentenceAudio] are files of the deck's `media` folder; empty if none. */
@Serializable
data class DeckCard(
    val expression: String,
    val reading: String,
    val gloss: String,
    val sentence: String = "",
    /** The word's place in [sentence]; 0 to 0 if it was not found. */
    val start: Int = 0,
    val end: Int = 0,
    val sentenceMeaning: String = "",
    val picture: String = "",
    val wordAudio: String = "",
    val sentenceAudio: String = "",
    /** What the deck adds about the word; it becomes the word's note. */
    val note: String = "",
    /** The word's accent as its downstep. */
    val pitch: Int? = null,
    /** The number of its note in Anki; null for decks added before it was kept. */
    val ankiNote: Long? = null,
) {
    val key: String get() = WordRepository.key(expression, reading)
}

@Serializable
data class DeckContent(val name: String, val addedAt: Long, val cards: List<DeckCard>)

/** What the reader chose about a deck. */
@Serializable
data class DeckOptions(
    /** No new words are taken from it. */
    val paused: Boolean = false,
    /** At most so many new words a day from it, within the day's limit for all; null: only that one. */
    val newPerDay: Int? = null,
)

/** A deck in a backup: its text, not its sound and pictures, which only its file has. */
@Serializable
data class DeckBackup(val content: DeckContent, val started: List<String> = emptyList(), val options: DeckOptions = DeckOptions())

/** A deck on this device. */
class StudyDeck(val id: String, val dir: File, val content: DeckContent, val started: Set<String>, val options: DeckOptions = DeckOptions()) {
    val paused: Boolean get() = options.paused
    val name: String get() = content.name
    val cards: List<DeckCard> get() = content.cards

    private val byKey: Map<String, DeckCard> by lazy { cards.associateBy { it.key } }
    private val places: Map<String, Int> by lazy { HashMap<String, Int>().apply { cards.forEachIndexed { i, card -> putIfAbsent(card.expression, i) } } }

    fun card(key: String): DeckCard? = byKey[key]

    /** Where a word stands in the deck, by how it is written. */
    fun place(expression: String): Int? = places[expression]

    fun file(name: String): File? = name.takeIf { it.isNotEmpty() }?.let { File(File(dir, DeckStore.MEDIA), it) }?.takeIf { it.isFile }

    fun withStarted(keys: Set<String>) = StudyDeck(id, dir, content, keys, options)
}

/** What the decks know about a word for its review card. */
class DeckExtras(val deck: String, val card: DeckCard, val picture: File?, val wordAudio: File?, val sentenceAudio: File?)

/**
 * The Anki decks added to Honmani, as files: `<id>/deck.json` (its words), `<id>/media/` and `<id>/started.json` (the
 * words that went into the reader's own once, so that one deleted there does not come back as new); `<id>/options.json`
 * holds the [DeckOptions]. A deck's other words are no words of the reader yet and stay out of the word list and the
 * book's marks. Backups have the decks without media ([backup]); adding the deck's file again brings those.
 */
class DeckStore(private val root: File, private val now: () -> Long = System::currentTimeMillis) {
    private val lock = Mutex()
    private val loaded = MutableStateFlow<List<StudyDeck>?>(null)

    /** The decks in the order they were added. */
    val decks: Flow<List<StudyDeck>> = loaded.filterNotNull().onStart { all() }

    suspend fun all(): List<StudyDeck> = loaded.value ?: lock.withLock { loadLocked() }

    /** The first deck that has the word. */
    suspend fun extras(expression: String, reading: String): DeckExtras? {
        val key = WordRepository.key(expression, reading)
        for (deck in all()) {
            val card = deck.card(key) ?: continue
            return DeckExtras(deck.name, card, deck.file(card.picture), deck.file(card.wordAudio), deck.file(card.sentenceAudio))
        }
        return null
    }

    /** Remembers that the words with [keys] were taken from the deck. */
    suspend fun markStarted(id: String, keys: Collection<String>) {
        if (keys.isEmpty()) return
        lock.withLock {
            val decks = loadLocked()
            val deck = decks.firstOrNull { it.id == id } ?: return@withLock
            val started = deck.started + keys
            if (started.size == deck.started.size) return@withLock
            withContext(Dispatchers.IO) { writeAtomically(File(deck.dir, STARTED)) { it.writeText(JSON.encodeToString(started.toList())) } }
            loaded.value = decks.map { if (it.id == id) it.withStarted(started) else it }
        }
    }

    /**
     * Adds a deck: [fill] makes its cards and puts their media into the folder it is given. Nothing of it stays if
     * [fill] fails or is cancelled. A deck of the same name is replaced and keeps which words were started.
     */
    suspend fun add(name: String, fill: suspend (media: File) -> List<DeckCard>): StudyDeck {
        // Several restored at once may share the millisecond.
        val id = generateSequence(now()) { it + 1 }.map { "d$it" }.first { !File(root, it).exists() && !File(root, "$BUILDING$it").exists() }
        val building = File(root, "$BUILDING$id")
        try {
            val media = File(building, MEDIA)
            withContext(Dispatchers.IO) { if (!media.mkdirs()) throw IOException("No folder for the deck") }
            val cards = fill(media)
            return lock.withLock {
                val before = loadLocked()
                val replaced = before.firstOrNull { it.name == name }
                withContext(Dispatchers.IO) {
                    val content = DeckContent(name, replaced?.content?.addedAt ?: now(), cards)
                    File(building, DECK).writeText(JSON.encodeToString(content))
                    if (replaced != null) File(building, STARTED).writeText(JSON.encodeToString(replaced.started.toList()))
                    if (replaced != null) writeOptions(building, replaced.options)
                    val dir = File(root, id)
                    if (!building.renameTo(dir)) throw IOException("The deck's folder can't be moved")
                    replaced?.dir?.deleteRecursively()
                    val deck = StudyDeck(id, dir, content, replaced?.started.orEmpty(), replaced?.options ?: DeckOptions())
                    loaded.value = (before.filter { it.id != replaced?.id } + deck).sortedBy { it.content.addedAt }
                    deck
                }
            }
        } finally {
            // Thousands of files after a cancelled import, and the caller is on the main thread.
            withContext(NonCancellable + Dispatchers.IO) { building.deleteRecursively() }
        }
    }

    /** Stops new words from the deck, or takes them again; those in review already go on. */
    suspend fun setPaused(id: String, paused: Boolean) = change(id) { it.copy(paused = paused) }

    /** At most [count] new words a day from the deck; null: as many as the day allows. */
    suspend fun setNewPerDay(id: String, count: Int?) = change(id) { it.copy(newPerDay = count) }

    private suspend fun change(id: String, transform: (DeckOptions) -> DeckOptions) = lock.withLock {
        val decks = loadLocked()
        val deck = decks.firstOrNull { it.id == id } ?: return@withLock
        val options = transform(deck.options)
        withContext(Dispatchers.IO) { writeOptions(deck.dir, options) }
        loaded.value = decks.map { if (it.id == id) StudyDeck(it.id, it.dir, it.content, it.started, options) else it }
    }

    private fun writeOptions(dir: File, options: DeckOptions) {
        writeAtomically(File(dir, OPTIONS)) { it.writeText(JSON.encodeToString(options)) }
        // As decks paused in 0.1.0-18 and before were marked.
        File(dir, PAUSED).delete()
    }

    private fun readOptions(dir: File): DeckOptions = File(dir, OPTIONS).takeIf { it.isFile }?.let { JSON.decodeFromString<DeckOptions>(it.readText()) }
        ?: DeckOptions(paused = File(dir, PAUSED).exists())

    /** The decks for a backup. */
    suspend fun backup(): List<DeckBackup> = all().map { DeckBackup(it.content, it.started.sorted(), it.options) }

    /** Brings back the decks of a backup; one that is here already stays and learns what else was started. */
    suspend fun restore(saved: List<DeckBackup>) {
        for (deck in saved) {
            val here = all().firstOrNull { it.name == deck.content.name }
            if (here != null) {
                markStarted(here.id, deck.started)
                continue
            }
            val added = add(deck.content.name) { deck.content.cards }
            markStarted(added.id, deck.started)
            change(added.id) { deck.options }
        }
    }

    /** Removes the deck with its media; words taken from it stay the reader's. */
    suspend fun remove(id: String) = lock.withLock {
        val decks = loadLocked()
        val deck = decks.firstOrNull { it.id == id } ?: return@withLock
        loaded.value = decks - deck
        withContext(Dispatchers.IO) { deck.dir.deleteRecursively() }
        Unit
    }

    private suspend fun loadLocked(): List<StudyDeck> = loaded.value ?: withContext(Dispatchers.IO) {
        val found = root.listFiles()?.filter { it.isDirectory }.orEmpty()
        found.mapNotNull { dir ->
            // Left over from an app that ended while a deck was added; one being added now has not loaded yet.
            if (dir.name.startsWith(BUILDING)) {
                if (now() - dir.lastModified() > STALE_MS) dir.deleteRecursively()
                return@mapNotNull null
            }
            try {
                val content = JSON.decodeFromString<DeckContent>(File(dir, DECK).readText())
                val started = File(dir, STARTED).takeIf { it.isFile }?.let { JSON.decodeFromString<List<String>>(it.readText()).toSet() }.orEmpty()
                StudyDeck(dir.name, dir, content, started, readOptions(dir))
            } catch (e: Exception) {
                logWarning(TAG, "A deck can't be read", e)
                null
            }
        }.sortedBy { it.content.addedAt }
    }.also { loaded.value = it }

    companion object {
        internal const val MEDIA = "media"
        private const val DECK = "deck.json"
        private const val STARTED = "started.json"
        private const val OPTIONS = "options.json"
        private const val PAUSED = "paused"
        private const val BUILDING = "adding-"
        private const val STALE_MS = 24 * 3_600_000L
        private const val TAG = "Honmani.decks"
        private val JSON = Json { ignoreUnknownKeys = true }
    }
}
