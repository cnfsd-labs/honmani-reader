package app.honmani.reader.data.backup

import app.honmani.reader.data.library.HIGHLIGHT_NOTE_MAX
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.CardAudio
import app.honmani.reader.anki.CardStyle
import app.honmani.reader.anki.SentenceSpeed
import app.honmani.reader.audio.AmbienceScene
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.decks.DeckStore
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.library.BOOKMARK_NAME_MAX
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookSource
import app.honmani.reader.data.library.BookmarkEntity
import app.honmani.reader.data.library.FOLDER_NAME_MAX
import app.honmani.reader.data.library.FolderEntity
import app.honmani.reader.data.library.HIGHLIGHT_COLORS
import app.honmani.reader.data.library.HIGHLIGHT_TEXT_MAX
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.library.LibrarySort
import app.honmani.reader.data.library.PRONUNCIATION_READING_MAX
import app.honmani.reader.data.library.PRONUNCIATION_TEXT_MAX
import app.honmani.reader.data.library.PronunciationEntity
import app.honmani.reader.data.library.RemovedBookEntity
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.isMangaStatsBookId
import app.honmani.reader.data.merge.TombstoneEntity
import app.honmani.reader.data.opds.OpdsCatalogEntity
import app.honmani.reader.data.review.ReadDayEntity
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewLogEntity
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.AccentRandom
import app.honmani.reader.data.settings.AmbienceSettings
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.data.settings.DaySettings
import app.honmani.reader.data.settings.DownloadSettings
import app.honmani.reader.data.settings.HighlightSettings
import app.honmani.reader.data.settings.ReadAloudSettings
import app.honmani.reader.data.settings.ReadingGoalSettings
import app.honmani.reader.data.settings.ReadingTimeSettings
import app.honmani.reader.data.settings.ReviewAutoPlay
import app.honmani.reader.data.settings.ReviewAutoPlayContent
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.MilestoneStore
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.words.KNOWN_DETAIL_MAX
import app.honmani.reader.data.words.KnownBatchEntity
import app.honmani.reader.data.words.KnownBatchWordEntity
import app.honmani.reader.data.words.KnownSource
import app.honmani.reader.data.words.LookupEventEntity
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.ReadStretchStore
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordProgressStore
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.data.words.WordSort
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.data.words.WordStep
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.platform.inWriteTransaction
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** What a restore brought back. */
data class RestoreSummary(
    /** Books in the library whose progress and statistics were restored. */
    val booksInLibrary: Int,
    /** Books not in the library: their progress comes back when they are added again. */
    val booksWaiting: Int,
    /** Saved words new on this phone. */
    val wordsAdded: Int,
    /** Book servers added; their passwords have to be entered again. */
    val catalogsAdded: Int,
    /** Library books whose reading position moved forward, for ttu ([RestoredBooks.takePosition]). */
    val positions: List<BookEntity> = emptyList(),
)

/** Who writes a sync file: this installation's id and the phone's model. */
data class SyncIdentity(val deviceId: String, val deviceName: String)

/**
 * Makes and restores [BackupFile]s. A restore merges: whatever this phone already has stays, and
 * restoring the same backup twice changes nothing the second time. Per book, day and reading phone the larger
 * reading time and characters count, words are matched by written form and reading, books by
 * content hash. Books not in the library wait in [restored] until the same file is added again
 * ([onBookAdded]).
 */
class Backup(
    private val database: HonmaniDatabase,
    /** The reader's choices (the `settings` preferences; never what is tied to this phone). */
    private val settings: KeyValueStore,
    private val milestones: MilestoneStore,
    private val stretches: ReadStretchStore,
    private val wordProgress: WordProgressStore,
    private val restored: RestoredBooks,
    /** Book grades by content hash. */
    private val grades: () -> Map<String, StoredDifficulty>,
    /** Names this installation in the keys of books known only by their statistics. */
    private val installationId: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
    /** Held while a restore runs; [SyncMerge] waits for it too. */
    private val restoring: Mutex = Mutex(),
    /** This phone's model, named in backups so a restore offer can say which phone made one. */
    private val deviceName: () -> String? = { null },
    /** Optional decoupled manga progress store; null keeps callers backward-compatible. */
    private val mangaLibrary: MangaLibraryStore? = null,
    /** The Anki decks added; null: none are kept. */
    private val decks: DeckStore? = null,
) {
    private val dao = database.backupDao()
    private val wordDao = database.wordDao()
    private val folderDao = database.folderDao()

    /**
     * Everything but the books; [readerSettings] are ttu's, read by the caller (null if it couldn't).
     * With [sync] the file is this phone's sync file instead (see [SyncFolder]): the edit times and
     * deletion markers are in, the reading days carry this phone's id, and nothing that stays on a
     * phone (settings, ttu's settings, book servers, removed catalogue books) is. Waits for a
     * running restore: the waiting books and word progress it writes after the database must not
     * be read half way.
     */
    suspend fun export(readerSettings: Map<String, String?>?, sync: SyncIdentity? = null): BackupFile =
        restoring.withLock { exportNow(readerSettings, sync) }

    private suspend fun exportNow(readerSettings: Map<String, String?>?, sync: SyncIdentity?): BackupFile {
        class Tables(
            val books: List<BookEntity>,
            val folders: Map<Long, String>,
            val days: List<ReadingDayEntity>,
            val events: List<LookupEventEntity>,
            val words: List<WordEntity>,
            val lookups: List<WordLookupEntity>,
            val removed: List<RemovedBookEntity>,
            val finished: List<FinishedBookEntity>,
            val bookmarks: List<BookmarkEntity>,
            val highlights: List<HighlightEntity>,
            val pronunciations: List<PronunciationEntity>,
            val catalogs: List<OpdsCatalogEntity>,
            val cards: Map<Long, ReviewCardEntity>,
            val logs: Map<Long, List<ReviewLogEntity>>,
            val reads: Map<Long, List<ReadDayEntity>>,
            val batches: List<KnownBatchEntity>,
            val batchWords: List<KnownBatchWordEntity>,
            val tombstones: List<TombstoneEntity>,
            val folderTimes: Map<String, Long>,
        )
        val tables = database.inWriteTransaction {
            Tables(dao.books(), folderDao.all().associate { it.id to it.name }, dao.readingDays(), dao.lookupEvents(), dao.words(), dao.wordLookups(), dao.removedBooks(), dao.finishedBooks(), dao.bookmarks(), dao.highlights(), dao.pronunciations(), dao.catalogs(),
                dao.reviewCards().associateBy { it.wordId }, dao.reviewLogs().groupBy { it.wordId }, dao.readDays().groupBy { it.wordId },
                dao.knownBatches(), dao.knownBatchWords(),
                if (sync != null) database.tombstoneDao().all() else emptyList(),
                if (sync != null) folderDao.all().associate { it.name to it.createdAt } else emptyMap(),
            )
        }
        val grades = grades()
        val keys = HashMap<Long, String>()
        val books = ArrayList<BackupBook>()
        for (book in tables.books) {
            keys[book.id] = book.contentHash
            books += BackupBook(book.contentHash, details(book, grades[book.contentHash]?.difficulty?.score ?: 0, book.folderId?.let(tables.folders::get), if (sync != null) book.updatedAt else 0))
        }
        // Another reader's history of a book not added here yet: other phones get it with the book, under the key it has then.
        val untitled = HashSet<Long>()
        for (waiting in restored.waiting()) {
            if (waiting.id in keys) continue
            if (sync != null && TtuHistory.isKey(waiting.key)) {
                untitled += waiting.id
                continue
            }
            keys[waiting.id] = waiting.key
            books += BackupBook(waiting.key, waiting.details)
        }
        // Statistics of books removed from the library: kept under a key of their own.
        fun keyOf(id: Long): String = keys.getOrPut(id) {
            "book:${installationId()}:$id".also { books += BackupBook(it) }
        }
        val readingDays = tables.days.filter { it.bookId !in untitled }.map { BackupReadingDay(keyOf(it.bookId), it.day, it.seconds, it.characters, it.listenSeconds, it.refoldSeconds, it.refoldListenSeconds, if (sync != null && it.deviceId.isEmpty()) sync.deviceId else it.deviceId) }
        val lookupEvents = tables.events.map { BackupLookupEvent(it.lookedUpAt, it.bookId?.let(::keyOf)) }
        val progress = wordProgress.load()
        val lookups = tables.lookups.groupBy { it.wordId }
        val words = tables.words.map { word ->
            BackupWord(
                expression = word.expression,
                reading = word.reading,
                gloss = word.gloss,
                status = word.status.name,
                starred = word.starred,
                ignored = word.ignored,
                lookupCount = word.lookupCount,
                firstLookedUpAt = word.firstLookedUpAt,
                lastLookedUpAt = word.lastLookedUpAt,
                rankKey = word.rankKey,
                lastSentence = word.lastSentence,
                lastSurfaceStart = word.lastSurfaceStart,
                lastSurfaceEnd = word.lastSurfaceEnd,
                lastBookTitle = word.lastBookTitle,
                note = word.note,
                furigana = word.furigana,
                updatedAt = if (sync != null) word.updatedAt else 0,
                learnedAt = word.learnedAt,
                reviewedInAnki = word.scheduler == WordScheduler.ANKI,
                progress = progress[word.id]?.let { BackupWordStep(it.steps, it.reads, it.lookups, it.learned, it.kana) },
                lookups = lookups[word.id].orEmpty().map { lookup ->
                    BackupWordLookup(
                        surface = lookup.surface,
                        sentence = lookup.sentence,
                        surfaceStart = lookup.surfaceStart,
                        surfaceEnd = lookup.surfaceEnd,
                        book = lookup.bookId?.let(::keyOf),
                        bookTitle = lookup.bookTitle,
                        lookedUpAt = lookup.lookedUpAt,
                        origin = lookup.origin.name,
                        position = lookup.position,
                        manga = lookup.manga?.let(BackupMangaPlace::of),
                    )
                },
                card = tables.cards[word.id]?.let { backupCard(it).copy(updatedAt = if (sync != null) it.updatedAt else 0) },
                reviews = tables.logs[word.id].orEmpty().map { BackupReview(it.at, it.grade, it.elapsedDays) },
                reads = tables.reads[word.id].orEmpty().map { BackupReadDay(it.day, it.count) },
            )
        }
        val wordsById = tables.words.associateBy { it.id }
        val batchWords = tables.batchWords.groupBy { it.batchId }
        val knownBatches = tables.batches.map { batch ->
            BackupKnownBatch(
                source = batch.source.name,
                detail = batch.detail,
                createdAt = batch.createdAt,
                count = batch.count,
                words = batchWords[batch.id].orEmpty().mapNotNull { entry ->
                    val word = wordsById[entry.wordId] ?: return@mapNotNull null
                    BackupKnownBatchWord(word.expression, word.reading, entry.created, entry.previousStatus?.name, entry.lookupCount)
                },
            )
        }
        return BackupFile(
            exportedAt = now(),
            settings = if (sync != null) emptyMap() else settings.all().filterKeys { it in SETTING_TYPES }.mapNotNull { (key, value) -> typed(value)?.let { key to it } }.toMap(),
            readerSettings = if (sync != null) null else readerSettings,
            milestones = milestones.seen.value.mapValues { (_, day) -> day.toString() },
            books = books,
            folders = tables.folders.values.toList(),
            stretches = stretches.all().mapValues { (_, steps) -> steps.toList() },
            removedBooks = if (sync != null) emptyList() else tables.removed.map { BackupRemovedBook(it.source.name, it.sourceId, it.removedAt) },
            readingDays = readingDays,
            finishedBooks = tables.finished.map { BackupFinishedBook(it.contentHash, it.title, it.finishedAt) },
            bookmarks = tables.bookmarks.map { BackupBookmark(it.contentHash, it.name, it.characters, it.total, it.createdAt, if (sync != null) it.updatedAt else 0) },
            highlights = tables.highlights.map { BackupHighlight(it.contentHash, it.start, it.end, it.color, it.text, it.total, it.createdAt, if (sync != null) it.updatedAt else 0, it.note) },
            pronunciations = tables.pronunciations.map { BackupPronunciation(it.contentHash, it.text, it.reading, it.createdAt, if (sync != null) it.updatedAt else 0) },
            lookupEvents = lookupEvents,
            words = words,
            knownBatches = knownBatches,
            catalogs = if (sync != null) emptyList() else tables.catalogs.map { BackupCatalog(it.title, it.url, it.username, it.autoImport) },
            syncFormat = sync?.let { SyncFolder.FORMAT },
            installationId = installationId(),
            deviceId = sync?.deviceId,
            deviceName = sync?.deviceName ?: deviceName(),
            tombstones = tables.tombstones.map { BackupTombstone(it.kind, it.key, it.deletedAt) },
            folderTimes = tables.folderTimes,
            mangaProgress = mangaLibrary?.exportProgress().orEmpty(),
            decks = if (sync != null) emptyList() else decks?.backup().orEmpty(),
        )
    }

    /**
     * Merges [backup] into what this phone has; ttu's reader settings are the caller's. A restore
     * that has started finishes even if the caller is cancelled (the screen was left): the data
     * and the files must not end up half merged. A second restore meanwhile (Settings and the
     * new-phone offer each have their own screen) waits for the first: both read the data before
     * merging into it.
     */
    suspend fun restore(backup: BackupFile): RestoreSummary = withContext(NonCancellable) { restoring.withLock { restoreNow(backup) } }

    private suspend fun restoreNow(backup: BackupFile): RestoreSummary {
        val newWaiting = ArrayList<WaitingBook>()
        val positions = ArrayList<BookEntity>()
        val savedAt = HashMap<Long, Long>()
        val progressBefore = wordProgress.load()
        val progress = HashMap<Long, WordStep>()
        var booksInLibrary = 0
        var wordsAdded = 0
        var catalogsAdded = 0
        database.inWriteTransaction {
            // Read inside the transaction, like SyncMerge.mergeBooks: a sync merge (also a transaction)
            // can't add waiting books in between and give two books the same negative id.
            val waitingBefore = restored.waiting().associateBy { it.key }
            val library = dao.books().associateBy { it.contentHash }
            var nextId = minOf(-1L, (waitingBefore.values.minOfOrNull { it.id } ?: 0L) - 1)
            val ids = HashMap<String, Long>()
            for (name in backup.folders) folderId(name)
            val ownPrefix = "book:${installationId()}:"
            val byTitle by lazy { library.values.associateBy { TtuHistory.keyOf(it.title) } }
            fun bookOf(key: String): BookEntity? = library[key] ?: if (TtuHistory.isKey(key)) byTitle[key] else null
            fun idOf(key: String): Long = ids.getOrPut(key) {
                bookOf(key)?.id ?: waitingBefore[key]?.id
                    ?: statsIdOf(key, ownPrefix)
                    ?: (nextId--).also { newWaiting += WaitingBook(key, it) }
            }
            for (entry in backup.books) {
                val book = bookOf(entry.key)
                val details = entry.book
                if (book != null) {
                    ids[entry.key] = book.id
                    if (details == null) continue
                    booksInLibrary++
                    val merged = withFolder(merge(book, details), details)
                    if (merged != book) dao.updateBook(merged)
                    if (merged.characters > book.characters) {
                        positions += merged
                        savedAt[book.id] = details.lastOpenedAt ?: backup.exportedAt
                    }
                } else if (entry.key !in waitingBefore && details != null) {
                    ids[entry.key] = nextId
                    newWaiting += WaitingBook(entry.key, nextId--, details)
                } else if (details != null && waitingBefore[entry.key]?.let { it.details == null || details.characters > it.details.characters } == true) {
                    // A newer backup knows the book further along (or knew only its statistics before).
                    val waiting = waitingBefore.getValue(entry.key)
                    ids[entry.key] = waiting.id
                    newWaiting += waiting.copy(details = details)
                } else {
                    idOf(entry.key)
                }
            }

            val days = dao.readingDays().associateByTo(HashMap()) { Triple(it.bookId, it.day, it.deviceId) }
            // Rows are kept per reading phone, as a sync merge keeps them: the writer's own rows (empty
            // device) under its installation id, and this phone's own rows (back from another phone)
            // as its own, so the same reading meets itself again instead of adding up.
            val own = installationId()
            fun deviceOf(day: BackupReadingDay) = day.device.ifEmpty { backup.installationId.orEmpty() }.takeIf { it != own }.orEmpty()
            // A day that isn't a date would crash every screen that reads the days back.
            val changedDays = backup.readingDays.filter { runCatching { LocalDate.parse(it.day) }.isSuccess }.mapNotNull { day ->
                val id = idOf(day.book)
                val device = deviceOf(day)
                val before = days[Triple(id, day.day, device)]
                val after = ReadingDayEntity(
                    bookId = id,
                    day = day.day,
                    deviceId = device,
                    seconds = maxOf(before?.seconds ?: 0, day.seconds),
                    characters = maxOf(before?.characters ?: 0, day.characters),
                    listenSeconds = maxOf(before?.listenSeconds ?: 0, day.listenSeconds),
                    refoldSeconds = maxOf(before?.refoldSeconds ?: 0, day.refoldSeconds),
                    refoldListenSeconds = maxOf(before?.refoldListenSeconds ?: 0, day.refoldListenSeconds),
                )
                days[Triple(id, day.day, device)] = after
                after.takeIf { it != before }
            }
            if (changedDays.isNotEmpty()) dao.putReadingDays(changedDays)

            // Lookups have no identity of their own: as many per moment and book as either side has.
            val events = dao.lookupEvents().groupingBy { it.lookedUpAt to it.bookId }.eachCount()
            val missing = backup.lookupEvents
                .groupingBy { it.lookedUpAt to it.book?.let(::idOf) }.eachCount()
                .flatMap { (key, count) -> List((count - (events[key] ?: 0)).coerceAtLeast(0)) { LookupEventEntity(lookedUpAt = key.first, bookId = key.second) } }
            if (missing.isNotEmpty()) dao.insertLookupEvents(missing)

            val words = dao.words().associateBy { WordRepository.key(it.expression, it.reading) }
            val lookups = dao.wordLookups().groupBy { it.wordId }
            val cardsBefore = dao.reviewCards().associateBy { it.wordId }
            val logsBefore = dao.reviewLogs().groupBy { it.wordId }
            val readsBefore = dao.readDays().groupBy { it.wordId }
            // Removing a word keeps its review log (statistics); a restored word must not log those answers twice.
            val liveIds = words.values.mapTo(HashSet()) { it.id }
            val orphanLogged = logsBefore.filterKeys { it !in liveIds }.values.flatten().mapTo(HashSet()) { it.at to it.grade }
            val cards = ArrayList<ReviewCardEntity>()
            val newLogs = ArrayList<ReviewLogEntity>()
            val readDays = ArrayList<ReadDayEntity>()
            val seen = HashSet<String>()
            for (word in backup.words) {
                // The same word twice (an edited or merged file) would hit the unique index and fail the restore.
                if (!seen.add(WordRepository.key(word.expression, word.reading))) continue
                val current = words[WordRepository.key(word.expression, word.reading)]
                val id = if (current == null) {
                    wordsAdded++
                    wordDao.insert(newWord(word))
                } else {
                    val merged = merge(current, word)
                    if (merged != current) wordDao.update(merged)
                    current.id
                }
                word.progress?.takeIf { current == null || id !in progressBefore }?.let {
                    progress[id] = WordStep(it.steps, it.reads, it.lookups, it.learned, it.kana)
                }
                val known = lookups[id].orEmpty().mapTo(HashSet()) { Triple(it.lookedUpAt, it.sentence, it.surfaceStart) }
                val added = word.lookups
                    .filter { Triple(it.lookedUpAt, it.sentence, it.surfaceStart) !in known }
                    .map { lookup ->
                        WordLookupEntity(
                            wordId = id,
                            surface = lookup.surface,
                            sentence = lookup.sentence,
                            surfaceStart = lookup.surfaceStart,
                            surfaceEnd = lookup.surfaceEnd,
                            bookId = lookup.book?.let(::idOf),
                            bookTitle = lookup.bookTitle,
                            lookedUpAt = lookup.lookedUpAt,
                            origin = LookupOrigin.entries.firstOrNull { it.name == lookup.origin } ?: LookupOrigin.READER,
                            position = lookup.position,
                            manga = lookup.manga?.toPlace(),
                        )
                    }
                // The backup's card wins: restoring is meant to bring the review memory back as it was.
                word.card?.let { card -> reviewCard(id, card)?.let(cards::add) }
                val loggedAt = logsBefore[id].orEmpty().mapTo(HashSet()) { it.at to it.grade }
                if (current == null) loggedAt.addAll(orphanLogged)
                word.reviews.filter { loggedAt.add(it.at to it.grade) }.mapTo(newLogs) {
                    ReviewLogEntity(wordId = id, at = it.at, grade = it.grade, elapsedDays = it.elapsedDays.takeIf { d -> d.isFinite() } ?: 0.0)
                }
                val readsHere = readsBefore[id].orEmpty().associate { it.day to it.count }
                word.reads.filter { it.count > 0 && it.count > (readsHere[it.day] ?: 0) }.mapTo(readDays) { ReadDayEntity(id, it.day, it.count) }
                if (added.isNotEmpty()) {
                    wordDao.insertLookups(added)
                    wordDao.pruneLookups(id, WordRepository.KEPT_LOOKUPS)
                }
            }

            // A batch this phone has (same source, detail and time) stays; its words are found again by written form and reading.
            val batchesHere = dao.knownBatches().mapTo(HashSet()) { Triple(it.source, it.detail, it.createdAt) }
            val wordIds = dao.words().associate { WordRepository.key(it.expression, it.reading) to it.id }
            for (batch in backup.knownBatches) {
                val source = KnownSource.entries.firstOrNull { it.name == batch.source } ?: continue
                val detail = batch.detail.take(KNOWN_DETAIL_MAX)
                if (!batchesHere.add(Triple(source, detail, batch.createdAt))) continue
                val entries = batch.words.mapNotNull { entry ->
                    val id = wordIds[WordRepository.key(entry.expression, entry.reading)] ?: return@mapNotNull null
                    KnownBatchWordEntity(0, id, entry.created, entry.previousStatus?.let { status(it) }, entry.lookupCount.coerceAtLeast(0))
                }
                if (entries.isEmpty()) continue
                val id = dao.insertKnownBatch(KnownBatchEntity(source = source, detail = detail, createdAt = batch.createdAt, count = entries.size))
                dao.insertKnownBatchWords(entries.map { it.copy(batchId = id) })
            }

            if (cards.isNotEmpty()) dao.putReviewCards(cards)
            if (newLogs.isNotEmpty()) dao.insertReviewLogs(newLogs)
            if (readDays.isNotEmpty()) dao.putReadDays(readDays)

            dao.insertRemovedBooks(
                backup.removedBooks.mapNotNull { removed ->
                    val source = BookSource.entries.firstOrNull { it.name == removed.source } ?: return@mapNotNull null
                    RemovedBookEntity(source, removed.sourceId, removed.removedAt)
                },
            )
            // Merged like the rest: a record this phone has stays, a date fills in where it had none.
            val finished = backup.finishedBooks.filter { it.hash.isNotEmpty() }
            dao.insertFinishedBooks(finished.map { FinishedBookEntity(it.hash, it.title, it.finishedAt) })
            for (book in finished) book.finishedAt?.let { dao.setFinishedDateIfUnknown(book.hash, it) }
            // A place this phone has at the same spot stays (its name may have been edited here).
            val placed = dao.bookmarks().mapTo(HashSet()) { it.contentHash to it.characters }
            dao.insertBookmarks(
                backup.bookmarks
                    .filter { it.hash.isNotEmpty() && it.characters >= 0 && it.total > 0 && placed.add(it.hash to it.characters) }
                    .map { BookmarkEntity(contentHash = it.hash, name = it.name.take(BOOKMARK_NAME_MAX), characters = it.characters, total = it.total, createdAt = it.createdAt) },
            )
            // A passage this phone has at the same range stays (its colour may have been changed here).
            val marked = dao.highlights().mapTo(HashSet()) { Triple(it.contentHash, it.start, it.end) }
            dao.insertHighlights(
                backup.highlights
                    .filter {
                        it.hash.isNotEmpty() && it.start >= 0 && it.end > it.start && it.total > 0 &&
                            it.color in 0 until HIGHLIGHT_COLORS && marked.add(Triple(it.hash, it.start, it.end))
                    }
                    .map {
                        HighlightEntity(
                            contentHash = it.hash, start = it.start, end = it.end, color = it.color,
                            text = it.text.take(HIGHLIGHT_TEXT_MAX), total = it.total, createdAt = it.createdAt,
                            note = it.note.orEmpty().take(HIGHLIGHT_NOTE_MAX),
                        )
                    },
            )
            // A text this phone already has a reading for stays as it is.
            val read = dao.pronunciations().mapTo(HashSet()) { it.contentHash to it.text }
            dao.insertPronunciations(
                backup.pronunciations
                    .filter {
                        it.hash.isNotEmpty() && it.text.isNotEmpty() && it.reading.isNotEmpty() &&
                            it.text.length <= PRONUNCIATION_TEXT_MAX && it.reading.length <= PRONUNCIATION_READING_MAX &&
                            read.add(it.hash to it.text)
                    }
                    .map { PronunciationEntity(contentHash = it.hash, text = it.text, reading = it.reading, createdAt = it.createdAt) },
            )
            val urls = dao.catalogs().mapTo(HashSet()) { it.url }
            for (catalog in backup.catalogs) {
                if (!urls.add(catalog.url)) continue
                dao.insertCatalog(
                    OpdsCatalogEntity(
                        title = catalog.title,
                        url = catalog.url,
                        username = catalog.username,
                        addedAt = now(),
                        autoImport = catalog.autoImport,
                    ),
                )
                catalogsAdded++
            }
            // Still inside the transaction: a kill before the commit loses both, a kill after it
            // can't leave reading days under ids no waiting book knows (a retry reuses these ids).
            restored.addWaiting(newWaiting)
        }
        // The database came first: a failed restore leaves the settings and files as they were.
        // One step failing (a file that can't be written) must not skip the others: the first
        // failure is thrown at the end, and a second restore of the same backup repeats what is missing.
        var failure: Exception? = null
        suspend fun step(name: String, block: suspend () -> Unit) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w("Honmani.backup", "Restore step $name failed", e)
                failure?.addSuppressed(e) ?: run { failure = e }
            }
        }
        step("settings") { restoreSettings(backup.settings) }
        step("milestones") {
            milestones.restore(
                backup.milestones.mapNotNull { (id, day) -> runCatching { id to LocalDate.parse(day) }.getOrNull() }.toMap(),
            )
        }
        step("stretches") { stretches.merge(backup.stretches.mapValues { (_, steps) -> steps.toIntArray() }) }
        for (book in positions) {
            step("position") { restored.setPosition(book.contentHash, position(book, savedAt[book.id] ?: backup.exportedAt)) }
        }
        step("word progress") { wordProgress.restore(progress) }
        step("manga progress") {
            if (backup.mangaProgress.isNotEmpty()) mangaLibrary?.mergeProgress(backup.mangaProgress)
        }
        step("decks") { decks?.restore(backup.decks) }
        failure?.let { throw it }
        return RestoreSummary(
            booksInLibrary = booksInLibrary,
            booksWaiting = newWaiting.count { it.details != null },
            wordsAdded = wordsAdded,
            catalogsAdded = catalogsAdded,
            positions = positions,
        )
    }

    /** The id of the folder called [name], made if this phone has none; null for no name. */
    private suspend fun folderId(name: String?): Long? {
        val clean = name?.trim()?.take(FOLDER_NAME_MAX)?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return folderDao.findByName(clean)?.id ?: folderDao.insert(FolderEntity(name = clean, createdAt = now()))
    }

    /** [book] in the backup's folder, unless it is in one already: a restore never moves a book out of its folder. */
    private suspend fun withFolder(book: BookEntity, details: BackupBookDetails): BookEntity =
        if (book.folderId != null) book else book.copy(folderId = folderId(details.folder))

    /**
     * A book was added to the library: if a restored one was waiting for it, its progress and
     * statistics move to it; the history of another reader waits by the title ([TtuHistory]).
     * Returns the book as it is now.
     */
    suspend fun onBookAdded(book: BookEntity): BookEntity = restoring.withLock {
        // One at a time with a sync, which may have changed the book and what waits for it meanwhile.
        val title = TtuHistory.keyOf(book.title)
        restored.waiting().filter { it.key == book.contentHash || it.key == title }.fold(book) { current, waiting -> join(current, waiting) }
    }

    private suspend fun join(book: BookEntity, waiting: WaitingBook): BookEntity {
        val details = waiting.details
        var before = book
        val merged = database.inWriteTransaction {
            before = dao.book(book.id) ?: book
            // Without details only its statistics were kept (it was removed from this library): they join it again.
            val merged = if (details == null) before else withFolder(merge(before, details), details)
            moveReadingDays(waiting.id, book.id)
            dao.moveLookupEvents(waiting.id, book.id)
            dao.moveWordLookups(waiting.id, book.id)
            if (merged != before) dao.updateBook(merged)
            merged
        }
        // Only now: if the move failed, the book keeps waiting and the next add tries again.
        restored.remove(waiting)
        if (details != null && merged.characters > before.characters) {
            restored.setPosition(book.contentHash, position(merged, details.lastOpenedAt ?: details.addedAt))
        }
        return merged
    }

    /** The reading days of book [from] become [to]'s; a day both have keeps the larger numbers, as in a merge. */
    private suspend fun moveReadingDays(from: Long, to: Long) {
        val moving = dao.readingDaysOf(from)
        if (moving.isEmpty()) return
        val there = dao.readingDaysOf(to).associateBy { it.day to it.deviceId }
        dao.putReadingDays(
            moving.map { day ->
                val other = there[day.day to day.deviceId]
                day.copy(
                    bookId = to,
                    seconds = maxOf(day.seconds, other?.seconds ?: 0),
                    characters = maxOf(day.characters, other?.characters ?: 0),
                    listenSeconds = maxOf(day.listenSeconds, other?.listenSeconds ?: 0),
                    refoldSeconds = maxOf(day.refoldSeconds, other?.refoldSeconds ?: 0),
                    refoldListenSeconds = maxOf(day.refoldListenSeconds, other?.refoldListenSeconds ?: 0),
                )
            },
        )
        dao.deleteReadingDaysOf(from)
    }

    /**
     * Restores the settings Honmani knows ([SETTING_TYPES]) with the type it reads them with: a
     * value of another type would make reading the setting throw at every start.
     */
    private fun restoreSettings(values: Map<String, BackupValue>) {
        if (values.isEmpty()) return
        settings.edit {
            for ((key, typed) in values) {
                if (SETTING_TYPES[key] != typed.type) continue
                if (typed.type == BackupValue.STRING_SET) {
                    (typed.value as? JsonArray)?.let { list -> putStringSet(key, list.mapNotNullTo(HashSet()) { (it as? JsonPrimitive)?.contentOrNull }) }
                    continue
                }
                val value = typed.value as? JsonPrimitive ?: continue
                when (typed.type) {
                    BackupValue.STRING -> value.contentOrNull?.takeIf { validString(key, it) }?.let { putString(key, it) }
                    BackupValue.BOOLEAN -> value.booleanOrNull?.let { putBoolean(key, it) }
                    BackupValue.FLOAT -> value.doubleOrNull?.toFloat()?.takeIf { it.isFinite() }?.let { putFloat(key, it) }
                    BackupValue.INT -> value.intOrNull?.let { putInt(key, it) }
                }
            }
        }
    }

    companion object {
        /**
         * The id the statistics under [key] (`book:<installation>:<id>`) have here, for books outside the library: one removed
         * from this phone's library keeps its id, and a manga series has the same id on every device. Null: not known here.
         */
        internal fun statsIdOf(key: String, ownPrefix: String): Long? {
            if (!key.startsWith("book:")) return null
            val id = key.substringAfterLast(':').toLongOrNull() ?: return null
            return id.takeIf { isMangaStatsBookId(it) || (it > 0 && key.startsWith(ownPrefix)) }
        }

        private fun names(entries: List<Enum<*>>): (String) -> Boolean = { value -> entries.any { it.name == value } }

        /**
         * Text settings that must be one of a few names or not blank; a damaged backup's other value
         * is skipped, so the phone keeps its own.
         */
        private val STRING_CHECKS: Map<String, (String) -> Boolean> = mapOf(
            AppearanceSettings.KEY_ACCENT to names(Accent.entries),
            AppearanceSettings.KEY_MANGA_ACCENT to names(Accent.entries),
            AppearanceSettings.KEY_ACCENT_RANDOM to names(AccentRandom.entries),
            AppearanceSettings.KEY_LIBRARY_SORT to names(LibrarySort.entries),
            AmbienceSettings.KEY_SCENE to names(AmbienceScene.entries),
            AppearanceSettings.KEY_WORDS_SORT_LEARNING to names(WordSort.entries),
            AppearanceSettings.KEY_WORDS_SORT_KNOWN to names(WordSort.entries),
            ReviewSettings.KEY_AUTO_PLAY to names(ReviewAutoPlay.entries),
            ReviewSettings.KEY_AUTO_PLAY_CONTENT to names(ReviewAutoPlayContent.entries),
            AnkiSettings.KEY_AUDIO to names(CardAudio.entries),
            AnkiSettings.KEY_SENTENCE_SPEED to names(SentenceSpeed.entries),
            AnkiSettings.KEY_CARD_STYLE to names(CardStyle.entries),
            AnkiSettings.KEY_GOOGLE_VOICE to { it.isNotBlank() },
            AnkiSettings.KEY_DECK to { it.isNotBlank() },
            AnkiSettings.KEY_CUSTOM_NOTE_TYPE_NAME to { it.isNotBlank() },
        )

        private fun validString(key: String, value: String) = STRING_CHECKS[key]?.invoke(value) ?: true

        /**
         * The `settings` preferences a backup brings back, and their types. Add new settings here. The
         * names are permanent (backups already made carry them): `BackupSettingKeysTest` pins them.
         */
        val SETTING_TYPES = mapOf(
            AppearanceSettings.KEY_ACCENT to BackupValue.STRING,
            AppearanceSettings.KEY_ACCENT_RANDOM to BackupValue.STRING,
            AppearanceSettings.KEY_CUSTOM_HUE to BackupValue.FLOAT,
            AppearanceSettings.KEY_MANGA_ACCENT_ON to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_MANGA_ACCENT to BackupValue.STRING,
            AppearanceSettings.KEY_MANGA_CUSTOM_HUE to BackupValue.FLOAT,
            AppearanceSettings.KEY_SHOW_DIFFICULTY to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_LIBRARY_SORT to BackupValue.STRING,
            AppearanceSettings.KEY_HIDE_FINISHED to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_SHELF_AS_LIST to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_COVER_SIZE to BackupValue.STRING,
            AppearanceSettings.KEY_SHELF_STACKS to BackupValue.STRING,
            AppearanceSettings.KEY_SERIES_APART to BackupValue.STRING_SET,
            AppearanceSettings.KEY_WORDS_SORT_LEARNING to BackupValue.STRING,
            AppearanceSettings.KEY_WORDS_SORT_KNOWN to BackupValue.STRING,
            AppearanceSettings.KEY_SHOW_PREVIOUS_SENTENCE to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_SHOW_WORD_FREQUENCY to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_SHOW_EXAMPLES to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_SHOW_PITCH to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_SHOW_BOOK_COUNT to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_FULL_MEANINGS to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_LOW_PANEL to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_LOOKUP_TEXT_PERCENT to BackupValue.INT,
            AppearanceSettings.KEY_SOUNDS to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_ANIMATIONS to BackupValue.BOOLEAN,
            AppearanceSettings.KEY_LOOKUP_ANIMATION to BackupValue.BOOLEAN,
            HighlightSettings.KEY_EXTENT to BackupValue.STRING,
            AmbienceSettings.KEY_SCENE to BackupValue.STRING,
            AmbienceSettings.KEY_VOLUME to BackupValue.INT,
            ReadAloudSettings.KEY_RATE to BackupValue.FLOAT,
            ReadAloudSettings.KEY_KEEP_PLAYING to BackupValue.BOOLEAN,
            ReviewSettings.KEY_NEW_PER_DAY to BackupValue.INT,
            ReviewSettings.KEY_REVIEWS_PER_DAY to BackupValue.INT,
            ReviewSettings.KEY_SENTENCE to BackupValue.BOOLEAN,
            ReviewSettings.KEY_SPEAKERS to BackupValue.BOOLEAN,
            ReviewSettings.KEY_AUTO_PLAY to BackupValue.STRING,
            ReviewSettings.KEY_AUTO_PLAY_CONTENT to BackupValue.STRING,
            ReviewSettings.KEY_KNOWN_AFTER to BackupValue.INT,
            ReviewSettings.KEY_RETENTION to BackupValue.INT,
            ReviewSettings.KEY_PARAMETERS to BackupValue.STRING,
            ReviewSettings.KEY_LONGEST_GAP to BackupValue.INT,
            ReviewSettings.KEY_RETIRES to BackupValue.BOOLEAN,
            ReviewSettings.KEY_MANGA_PICTURE to BackupValue.BOOLEAN,
            ReviewSettings.KEY_REVIEW_IN_PANEL to BackupValue.BOOLEAN,
            ReviewSettings.KEY_SWIPE_BEFORE_REVEAL to BackupValue.BOOLEAN,
            ReviewSettings.KEY_NEW_STARRED_ONLY to BackupValue.BOOLEAN,
            ReviewSettings.KEY_NEW_TWICE to BackupValue.BOOLEAN,
            ReviewSettings.KEY_NEW_ORDER to BackupValue.STRING,
            DaySettings.KEY_START_HOUR to BackupValue.INT,
            DownloadSettings.KEY_OVER_MOBILE_DATA to BackupValue.BOOLEAN,
            ReadingGoalSettings.KEY_ENABLED to BackupValue.BOOLEAN,
            ReadingGoalSettings.KEY_MINUTES to BackupValue.INT,
            ReadingTimeSettings.KEY_COUNT_DURING_LOOKUP to BackupValue.BOOLEAN,
            AnkiSettings.KEY_ENABLED to BackupValue.BOOLEAN,
            AnkiSettings.KEY_AUDIO to BackupValue.STRING,
            AnkiSettings.KEY_SENTENCE_SPEED to BackupValue.STRING,
            AnkiSettings.KEY_RECORDINGS_ADDRESS to BackupValue.STRING,
            AnkiSettings.KEY_AUDIOBOOK_SENTENCES to BackupValue.BOOLEAN,
            AnkiSettings.KEY_GOOGLE_VOICE to BackupValue.STRING,
            AnkiSettings.KEY_DECK to BackupValue.STRING,
            AnkiSettings.KEY_CARD_STYLE to BackupValue.STRING,
            AnkiSettings.KEY_CUSTOM_NOTE_TYPE_NAME to BackupValue.STRING,
            AnkiSettings.KEY_FIELD_MAPPINGS to BackupValue.STRING,
            AnkiSettings.KEY_SENTENCE_ENDS to BackupValue.STRING,
            AnkiSettings.KEY_TAGS to BackupValue.STRING,
            AnkiSettings.KEY_BOOK_TAG to BackupValue.BOOLEAN,
        )

        fun typed(value: Any?): BackupValue? = when (value) {
            is String -> BackupValue(BackupValue.STRING, JsonPrimitive(value))
            is Boolean -> BackupValue(BackupValue.BOOLEAN, JsonPrimitive(value))
            is Int -> BackupValue(BackupValue.INT, JsonPrimitive(value))
            is Long -> BackupValue(BackupValue.LONG, JsonPrimitive(value))
            is Float -> BackupValue(BackupValue.FLOAT, JsonPrimitive(value))
            is Set<*> -> BackupValue(BackupValue.STRING_SET, JsonArray(value.filterIsInstance<String>().sorted().map(::JsonPrimitive)))
            else -> null
        }

        /**
         * [book]'s reading position, read at about [savedAt]: the last time the book was opened
         * on the phone backed up. Its pages were read after that, and so were the positions it
         * sent to a sync server then: a sync server with a position from that reading or later
         * wins when the book opens; one only from before it doesn't.
         */
        fun position(book: BookEntity, savedAt: Long) = RestoredPosition(book.characters, book.progress, savedAt)

        fun details(book: BookEntity, score: Int, folder: String? = null, updatedAt: Long = 0) = BackupBookDetails(
            title = book.title,
            author = book.author,
            format = book.format.name,
            source = book.source.name,
            sourceId = book.sourceId,
            addedAt = book.addedAt,
            lastOpenedAt = book.lastOpenedAt,
            progress = book.progress,
            characters = book.characters,
            finishedAt = book.finishedAt,
            hidden = book.hidden,
            folder = folder,
            score = score,
            updatedAt = updatedAt,
        )

        /** [book] with what the backup knew of it: the further reading position, the first dates. */
        fun merge(book: BookEntity, details: BackupBookDetails): BookEntity {
            val further = details.characters > book.characters
            return book.copy(
                progress = if (further) details.progress.takeUnless { it.isNaN() }?.coerceIn(0f, 1f) ?: 0f else book.progress,
                characters = if (further) details.characters else book.characters,
                finishedAt = book.finishedAt ?: details.finishedAt,
                lastOpenedAt = listOfNotNull(book.lastOpenedAt, details.lastOpenedAt).maxOrNull(),
                hidden = book.hidden || details.hidden,
                addedAt = minOf(book.addedAt, details.addedAt),
            )
        }

        fun backupCard(card: ReviewCardEntity) = BackupCard(
            state = card.state.name,
            due = card.due,
            stability = card.stability,
            difficulty = card.difficulty,
            reps = card.reps,
            lapses = card.lapses,
            passedReviews = card.passedReviews,
            lastGrade = card.lastGrade,
            lastReviewAt = card.lastReviewAt,
            reviewStability = card.reviewStability,
            buriedUntil = card.buriedUntil,
            addedAt = card.addedAt,
        )

        /** The card of word [wordId] as the backup has it; null for a state this version doesn't know. */
        fun reviewCard(wordId: Long, card: BackupCard): ReviewCardEntity? {
            val state = ReviewState.entries.firstOrNull { it.name == card.state } ?: return null
            // A hand-edited NaN would poison every later scheduling of the card.
            fun finite(value: Double) = value.takeIf { it.isFinite() && it >= 0 } ?: 0.0
            return ReviewCardEntity(
                wordId = wordId,
                state = state,
                due = card.due,
                stability = finite(card.stability),
                difficulty = finite(card.difficulty),
                reps = card.reps.coerceAtLeast(0),
                lapses = card.lapses.coerceAtLeast(0),
                passedReviews = card.passedReviews.coerceAtLeast(0),
                lastGrade = card.lastGrade,
                lastReviewAt = card.lastReviewAt,
                reviewStability = finite(card.reviewStability),
                buriedUntil = card.buriedUntil,
                addedAt = card.addedAt,
            )
        }

        fun status(name: String) = WordStatus.entries.firstOrNull { it.name == name } ?: WordStatus.LEARNING

        fun newWord(word: BackupWord) = WordEntity(
            expression = word.expression,
            reading = word.reading,
            gloss = word.gloss,
            status = status(word.status),
            starred = word.starred,
            ignored = word.ignored,
            lookupCount = word.lookupCount,
            firstLookedUpAt = word.firstLookedUpAt,
            lastLookedUpAt = word.lastLookedUpAt,
            rankKey = word.rankKey,
            lastSentence = word.lastSentence,
            lastSurfaceStart = word.lastSurfaceStart,
            lastSurfaceEnd = word.lastSurfaceEnd,
            lastBookTitle = word.lastBookTitle,
            note = word.note.take(WordRepository.MAX_NOTE_LENGTH),
            furigana = validFurigana(word),
            learnedAt = word.learnedAt.takeIf { status(word.status) == WordStatus.LEARNED },
            scheduler = if (word.reviewedInAnki) WordScheduler.ANKI else WordScheduler.HONMANI,
        )

        /** The date a merged word was learned: the later of the Known sides' dates; none unless [status] is Known. */
        fun learnedAt(status: WordStatus, word: WordEntity, backup: BackupWord): Long? =
            if (status != WordStatus.LEARNED) {
                null
            } else {
                listOfNotNull(
                    word.learnedAt.takeIf { word.status == WordStatus.LEARNED },
                    backup.learnedAt.takeIf { status(backup.status) == WordStatus.LEARNED },
                ).maxOrNull()
            }

        /** The backup's correction of the furigana, empty unless it still fits the word. */
        fun validFurigana(word: BackupWord): String =
            word.furigana.takeIf { FuriganaOverride.parse(it, word.expression) != null }.orEmpty()

        /**
         * A word saved on both sides: the latest lookup's sentence and status (a lookup takes back
         * "learned"), the larger counts, the first and last dates of both.
         */
        fun merge(word: WordEntity, backup: BackupWord): WordEntity {
            val newer = backup.lastLookedUpAt > word.lastLookedUpAt
            val status = when {
                newer -> status(backup.status)
                backup.lastLookedUpAt < word.lastLookedUpAt -> word.status
                status(backup.status) == WordStatus.LEARNED -> WordStatus.LEARNED
                else -> word.status
            }
            return word.copy(
                gloss = word.gloss.ifEmpty { backup.gloss },
                note = word.note.ifEmpty { backup.note.take(WordRepository.MAX_NOTE_LENGTH) },
                furigana = word.furigana.ifEmpty { validFurigana(backup) },
                status = status,
                learnedAt = learnedAt(status, word, backup),
                starred = word.starred || backup.starred,
                ignored = word.ignored || backup.ignored,
                lookupCount = maxOf(word.lookupCount, backup.lookupCount),
                firstLookedUpAt = firstLookedUpAt(word, backup),
                lastLookedUpAt = maxOf(word.lastLookedUpAt, backup.lastLookedUpAt),
                rankKey = maxOf(word.rankKey, backup.rankKey),
                lastSentence = if (newer) backup.lastSentence else word.lastSentence,
                lastSurfaceStart = if (newer) backup.lastSurfaceStart else word.lastSurfaceStart,
                lastSurfaceEnd = if (newer) backup.lastSurfaceEnd else word.lastSurfaceEnd,
                lastBookTitle = if (newer) backup.lastBookTitle else word.lastBookTitle,
            )
        }

        /**
         * The earlier first lookup of the two copies, but a copy never looked up (a word prepared
         * or marked from a list: lookup count 0) has no first lookup to give unless neither has.
         */
        private fun firstLookedUpAt(word: WordEntity, backup: BackupWord): Long = when {
            word.lookupCount > 0 && backup.lookupCount <= 0 -> word.firstLookedUpAt
            word.lookupCount <= 0 && backup.lookupCount > 0 -> backup.firstLookedUpAt
            else -> minOf(word.firstLookedUpAt, backup.firstLookedUpAt)
        }
    }
}
