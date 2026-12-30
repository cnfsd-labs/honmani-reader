package app.honmani.reader.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.platform.AndroidKeyValueStore
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BOOKMARK_NAME_MAX
import app.honmani.reader.data.library.BookmarkEntity
import app.honmani.reader.data.library.HIGHLIGHT_TEXT_MAX
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.library.PronunciationEntity
import app.honmani.reader.data.manga.MangaSeriesId
import app.honmani.reader.data.manga.mangaStatsBookId
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReadDayEntity
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.words.LookupEventEntity
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.WordLookupEntity
import java.time.ZoneId
import kotlinx.coroutines.async
import app.honmani.reader.data.opds.OpdsCatalogEntity
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.MilestoneStore
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.stats.perBookAndDay
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.KnownCandidate
import app.honmani.reader.data.words.KnownSource
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.ReadStretchStore
import app.honmani.reader.data.words.WordProgressStore
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.data.words.WordStep
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    @get:org.junit.Rule
    val fixedUpdateClock = app.honmani.reader.data.merge.FixedUpdateClock()

    @get:Rule
    val folder = TemporaryFolder()

    private val phones = ArrayList<Phone>()
    private val today = LocalDate.of(2026, 10, 22)

    private companion object {
        /** When the book was last opened on the old phone: its position was read after that. */
        const val LAST_OPENED = 1_700_000_000_000L

        val WITH_DEFAULTS = kotlinx.serialization.json.Json { encodeDefaults = true }
    }

    /** [preferences] whose edits throw, as a full or damaged phone does. */
    private fun failingEdits(preferences: android.content.SharedPreferences): android.content.SharedPreferences =
        java.lang.reflect.Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(android.content.SharedPreferences::class.java),
        ) { _, method, args ->
            if (method.name == "edit") throw IllegalStateException("No space left on device")
            try {
                method.invoke(preferences, *(args ?: emptyArray()))
            } catch (e: java.lang.reflect.InvocationTargetException) {
                throw e.targetException
            }
        } as android.content.SharedPreferences

    /** One installation of the app: its database, preferences and files. */
    private inner class Phone(name: String, milestoneFails: Boolean = false, installationId: () -> String = { name }, model: String? = null) {
        private val context = ApplicationProvider.getApplicationContext<Context>()
        val database: HonmaniDatabase = Room.inMemoryDatabaseBuilder(context, HonmaniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = context.getSharedPreferences("$name-settings", Context.MODE_PRIVATE)
        val milestones = MilestoneStore(
            AndroidKeyValueStore(
                context.getSharedPreferences("$name-device", Context.MODE_PRIVATE).let { if (milestoneFails) failingEdits(it) else it },
            ),
        )
        private val files = folder.newFolder(name)
        val stretches = ReadStretchStore(files.resolve("read-stretches.txt"))
        val progress = WordProgressStore(files.resolve("word-progress.json"))
        val restoredFile = files.resolve("restored-books.json")
        val restored = RestoredBooks(restoredFile)
        val words = WordRepository(database, now = { 1_800_000_000_000L })
        val backup = Backup(
            database = database,
            settings = AndroidKeyValueStore(settings),
            milestones = milestones,
            stretches = stretches,
            wordProgress = progress,
            restored = restored,
            grades = { emptyMap() },
            installationId = installationId,
            now = { 1_800_000_000_000L },
            deviceName = { model },
        )

        init {
            phones += this
        }

        suspend fun addBook(hash: String, characters: Long = 0, progress: Float = 0f, lastOpenedAt: Long? = null): BookEntity {
            val book = BookEntity(
                contentHash = hash,
                title = "Book $hash",
                format = BookFormat.EPUB,
                fileName = "$hash.epub",
                addedAt = 1_000,
                characters = characters,
                progress = progress,
                lastOpenedAt = lastOpenedAt,
            )
            return book.copy(id = database.bookDao().insert(book))
        }

        suspend fun read(bookId: Long, day: String, seconds: Long, characters: Long, listenSeconds: Long = 0) {
            database.readingDao().insertIfMissing(ReadingDayEntity(bookId, day))
            database.readingDao().add(bookId, day, seconds, characters, listenSeconds)
        }

        suspend fun days() = database.backupDao().readingDays()

        var clock = 1_800_000_000_000L
        val reviews = ReviewRepository(database, now = { clock }, zone = { ZoneId.of("UTC") })

        /** The cards by how their word is written, ids left out. */
        suspend fun cards() = database.backupDao().reviewCards().associate { card ->
            database.wordDao().find(card.wordId)!!.expression to card.copy(wordId = 0)
        }

        suspend fun logs() = database.backupDao().reviewLogs().map { database.wordDao().find(it.wordId)!!.expression to it.copy(id = 0, wordId = 0) }

        suspend fun snapshot() = listOf(
            database.backupDao().books(),
            database.backupDao().readingDays(),
            database.backupDao().lookupEvents().map { it.lookedUpAt to it.bookId },
            database.backupDao().words().map { it.copy(id = 0) },
            database.backupDao().wordLookups().map { it.copy(id = 0) },
            database.backupDao().catalogs().map { it.copy(id = 0) },
            database.backupDao().removedBooks(),
            restored.waiting(),
            stretches.all().mapValues { it.value.toList() },
            progress.load(),
            database.backupDao().reviewCards(),
            database.backupDao().reviewLogs().map { it.copy(id = 0) },
            database.backupDao().readDays(),
        )
    }

    @After
    fun tearDown() {
        phones.forEach { it.database.close() }
    }

    private fun lookup(expression: String, bookId: Long?) = LookedUpWord(
        expression = expression,
        reading = "よみ",
        gloss = "gloss",
        surface = expression,
        sentence = "${expression}だ。",
        surfaceStart = 0,
        bookId = bookId,
        bookTitle = bookId?.let { "Book" },
    )

    /** Through the file format, as a real backup goes. */
    private fun throughFile(backup: BackupFile): BackupFile {
        val bytes = ByteArrayOutputStream().also { BackupCodec.write(backup, it) }.toByteArray()
        return BackupCodec.read(ByteArrayInputStream(bytes))
    }

    /** A phone with a book read on two days, a removed book's reading, words, settings and more. */
    private suspend fun oldPhone(): Phone = Phone("old").apply {
        val book = addBook("hash-a", characters = 5_000, progress = 0.25f, lastOpenedAt = LAST_OPENED)
        read(book.id, "2026-10-20", seconds = 600, characters = 3_000, listenSeconds = 250)
        read(book.id, "2026-10-21", seconds = 400, characters = 2_000)
        database.readingDao().markRefoldExported(book.id, "2026-10-20", 200, listenSeconds = 100)
        // A book removed from the library: its reading still counts.
        read(99, "2026-10-19", seconds = 300, characters = 1_000)
        words.record(lookup("猫", book.id).copy(position = 1_234))
        words.record(lookup("犬", null))
        val dog = words.find("犬", "よみ")!!
        words.markLearned(dog.id)
        progress.save(mapOf(dog.id to WordStep(9, 4, 1, true)))
        settings.edit().putStringSet("library_series_apart", setOf("狐", "雪")).putString("accent", "TEAL").putBoolean("show_difficulty", false).putBoolean("show_previous_sentence", true).putBoolean("show_word_frequency", false).putBoolean("show_examples", true).putBoolean("show_pitch_accent", false).putInt("lookup_text_percent", 130).putBoolean("ui_sounds", true).putFloat("accent_custom_hue", 120f).putBoolean("daily_goal_enabled", true).putInt("daily_goal_minutes", 75).putBoolean("count_time_during_lookup", false).apply()
        milestones.record(listOf("characters_10000"), today)
        stretches.add("hash-a", 0f, 0.25f)
        database.opdsCatalogDao().insert(
            OpdsCatalogEntity(title = "Home", url = "http://nas/opds", username = "me", passwordCipher = "secret", addedAt = 1),
        )
    }

    @Test
    fun readingDaysOfEachPhoneStayApartAndAddUp() = runTest {
        val old = Phone("old")
        val book = old.addBook("hash-a")
        old.read(book.id, "2026-11-01", 20 * 60, 100)
        old.database.backupDao().putReadingDays(
            listOf(ReadingDayEntity(book.id, "2026-11-01", seconds = 15 * 60, characters = 50, deviceId = "other")),
        )
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")

        new.backup.restore(backup)
        new.backup.restore(backup)

        // The old phone's own reading stays its own, as a sync merge of its file keeps it.
        assertEquals(setOf("old", "other"), new.days().map { it.deviceId }.toSet())
        assertEquals(35 * 60L, new.days().perBookAndDay().single().seconds)
        assertEquals(2, new.days().size)
    }

    @Test
    fun aBackupNamesThePhoneThatMadeIt() = runTest {
        assertEquals("Pixel 7", throughFile(Phone("old", model = "Pixel 7").backup.export(readerSettings = null)).deviceName)
        assertNull(throughFile(Phone("other").backup.export(readerSettings = null)).deviceName)
    }

    @Test
    fun twoRestoresAtOnceMergeLikeOneAfterTheOther() = runTest {
        val old = oldPhone()
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")

        val first = async { new.backup.restore(backup) }
        val second = async { new.backup.restore(backup) }
        first.await()
        second.await()

        val sequential = Phone("sequential")
        sequential.backup.restore(backup)
        sequential.backup.restore(backup)
        assertEquals(sequential.snapshot(), new.snapshot())
    }

    @Test
    fun aNewPhoneGetsEverythingBack_andABookAddedAgainTakesItsProgress() = runTest {
        val old = oldPhone()
        val backup = throughFile(old.backup.export(readerSettings = mapOf("fontSize" to "30", "theme" to null)))
        val new = Phone("new")

        val summary = new.backup.restore(backup)

        assertEquals(0, summary.booksInLibrary)
        assertEquals(1, summary.booksWaiting)
        assertEquals(2, summary.wordsAdded)
        assertEquals(1, summary.catalogsAdded)
        assertEquals(mapOf("fontSize" to "30", "theme" to null), backup.readerSettings)
        assertEquals(6_000L, new.days().sumOf { it.characters })
        assertEquals(1_300L, new.days().sumOf { it.seconds })
        // What the Refold export already handed out is not handed out again.
        assertEquals(200L, new.days().sumOf { it.refoldSeconds })
        assertEquals(100L, new.days().sumOf { it.refoldListenSeconds })
        // Time with audio is restored too.
        assertEquals(250L, new.days().sumOf { it.listenSeconds })
        assertTrue(new.days().all { it.bookId < 0 })
        assertEquals("TEAL", new.settings.getString("accent", null))
        assertEquals(setOf("狐", "雪"), new.settings.getStringSet("library_series_apart", null))
        assertEquals(false, new.settings.getBoolean("show_difficulty", true))
        assertEquals(true, new.settings.getBoolean("show_previous_sentence", false))
        assertEquals(false, new.settings.getBoolean("show_word_frequency", true))
        assertEquals(true, new.settings.getBoolean("show_examples", false))
        assertEquals(false, new.settings.getBoolean("show_pitch_accent", true))
        assertEquals(130, new.settings.getInt("lookup_text_percent", 0))
        assertEquals(true, new.settings.getBoolean("ui_sounds", false))
        assertEquals(120f, new.settings.getFloat("accent_custom_hue", 0f))
        assertEquals(true, new.settings.getBoolean("daily_goal_enabled", false))
        assertEquals(75, new.settings.getInt("daily_goal_minutes", 0))
        assertEquals(false, new.settings.getBoolean("count_time_during_lookup", true))
        assertEquals(mapOf("characters_10000" to today), new.milestones.seen.value)
        assertEquals(listOf(0, 2_500), new.stretches.all()["hash-a"]?.toList())
        val dog = new.words.find("犬", "よみ")!!
        assertEquals(WordStatus.LEARNED, dog.status)
        assertEquals(WordStep(9, 4, 1, true), new.progress.load()[dog.id])
        val catalog = new.database.backupDao().catalogs().single()
        assertEquals("http://nas/opds", catalog.url)
        assertEquals("me", catalog.username)
        assertNull(catalog.passwordCipher)

        // The same file is added again: its reading days, lookups and progress are its own again.
        val added = new.addBook("hash-a")
        val restored = new.backup.onBookAdded(added)

        assertEquals(5_000L, restored.characters)
        assertEquals(0.25f, restored.progress)
        assertEquals(5_000L, new.database.bookDao().find(added.id)?.characters)
        assertEquals(5_000L, new.days().filter { it.bookId == added.id }.sumOf { it.characters })
        assertEquals(1, new.database.wordDao().countLookups(added.id).first())
        // "Open in book" still finds the place the word was looked up.
        assertEquals(1_234L, new.database.backupDao().wordLookups().single { it.bookId == added.id }.position)
        assertEquals(RestoredPosition(5_000, 0.25f, savedAt = LAST_OPENED), new.restored.takePosition("hash-a"))
        assertNull(new.restored.takePosition("hash-a"))
        assertTrue(new.restored.waiting().none { it.key == "hash-a" })
    }

    /** A phone with three words in review: reviewed on different days, one buried, one read, one prepared. */
    private suspend fun reviewingPhone(): Phone = Phone("reviewing").apply {
        val day = 24L * 3_600_000
        words.record(lookup("猫", null))
        words.record(lookup("犬", null))
        words.record(lookup("鳥", null))
        val cat = words.find("猫", "よみ")!!.id
        val dog = words.find("犬", "よみ")!!.id
        val bird = words.find("鳥", "よみ")!!.id
        reviews.introduce(cat)
        reviews.introduce(dog)
        reviews.introduce(bird)
        reviews.record(cat, Grade.GOOD)
        clock += 3 * day
        reviews.record(cat, Grade.GOOD)
        reviews.record(dog, Grade.AGAIN)
        reviews.record(dog, Grade.GOOD)
        reviews.bury(bird)
        database.backupDao().putReadDays(listOf(ReadDayEntity(cat, 20_000, 2), ReadDayEntity(dog, 20_001, 1)))
        database.wordDao().insertLookups(
            listOf(
                WordLookupEntity(
                    wordId = bird, surface = "鳥", sentence = "鳥が飛ぶ。", surfaceStart = 0, surfaceEnd = 1,
                    lookedUpAt = clock, origin = LookupOrigin.PREPARE,
                ),
            ),
        )
        settings.edit().putInt("review_new_per_day", 20).putBoolean("review_show_sentence", false).putInt("review_known_after_days", 30).putBoolean("review_speakers", false)
            .putString("review_auto_play", "ON_REVEAL").putString("review_auto_play_content", "SENTENCE").apply()
    }

    @Test
    fun reviewCardsLogsReadsOriginsAndSettingsComeBackOnANewPhone() = runTest {
        val old = reviewingPhone()
        assertTrue(old.cards().getValue("猫").reviewStability > 0.0)
        assertEquals(4, old.logs().size)
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")

        new.backup.restore(backup)

        assertEquals(old.cards(), new.cards())
        assertEquals(old.logs(), new.logs())
        assertNull(new.cards().getValue("猫").buriedUntil)
        assertTrue(new.cards().getValue("鳥").buriedUntil != null)
        assertEquals(ReviewState.REVIEW, new.cards().getValue("猫").state)
        assertEquals(listOf(20_000L to 2, 20_001L to 1), new.database.backupDao().readDays().map { it.day to it.count })
        assertEquals(
            listOf(LookupOrigin.READER, LookupOrigin.PREPARE),
            new.database.backupDao().wordLookups().filter { it.surface == "鳥" }.map { it.origin }.sortedBy { it.ordinal },
        )
        assertEquals(20, new.settings.getInt("review_new_per_day", 0))
        assertEquals(false, new.settings.getBoolean("review_show_sentence", true))
        assertEquals(30, new.settings.getInt("review_known_after_days", 0))
        assertEquals(false, new.settings.getBoolean("review_speakers", true))
        assertEquals("ON_REVEAL", new.settings.getString("review_auto_play", null))
        assertEquals("SENTENCE", new.settings.getString("review_auto_play_content", null))
    }

    @Test
    fun restoringBringsAnAnsweredCardBackToTheBackupsState_andKeepsNewerLogs() = runTest {
        val phone = reviewingPhone()
        val backup = throughFile(phone.backup.export(readerSettings = null))
        val before = phone.cards()
        val cat = phone.words.find("猫", "よみ")!!.id
        phone.clock += 10 * 24L * 3_600_000
        phone.reviews.record(cat, Grade.AGAIN)
        phone.database.wordDao().delete(phone.words.find("鳥", "よみ")!!.id)
        assertTrue(phone.cards().getValue("猫") != before.getValue("猫"))

        phone.backup.restore(backup)

        assertEquals(before, phone.cards())
        // The review made after the backup is still in the log; the removed word's card is back.
        assertEquals(5, phone.logs().size)
        val again = phone.backup.restore(backup)
        assertEquals(0, again.wordsAdded)
        assertEquals(5, phone.logs().size)
    }

    @Test
    fun knownBatchesComeBackOnceWithTheirWords_andCanBeUndoneThere() = runTest {
        val old = Phone("old")
        old.words.record(lookup("猫", null))
        val oldKnown = KnownBatchRepository(old.database, now = { 5_000 })
        oldKnown.apply(KnownSource.WORD_LIST, "list.txt", listOf(KnownCandidate("猫", "よみ"), KnownCandidate("鳥", "よみ", "bird")))
        val backup = throughFile(old.backup.export(readerSettings = null))
        assertEquals(1, backup.knownBatches.size)
        assertEquals(2, backup.knownBatches.single().words.size)
        val new = Phone("new")

        new.backup.restore(backup)
        new.backup.restore(backup)

        val batches = new.database.backupDao().knownBatches()
        assertEquals(1, batches.size)
        assertEquals(KnownSource.WORD_LIST, batches.single().source)
        assertEquals("list.txt", batches.single().detail)
        assertEquals(5_000L, batches.single().createdAt)
        assertEquals(2, new.database.backupDao().knownBatchWords().size)
        val undo = KnownBatchRepository(new.database).undo(batches.single().id)
        assertEquals(1, undo.removed)
        assertEquals(1, undo.restored)
        assertNull(new.words.find("鳥", "よみ"))
        assertEquals(WordStatus.LEARNING, new.words.find("猫", "よみ")!!.status)
    }

    @Test
    fun aKnownBatchWithALongDetailIsRestoredOnlyOnce() = runTest {
        val old = Phone("old")
        old.words.record(lookup("猫", null))
        KnownBatchRepository(old.database, now = { 5_000 })
            .apply(KnownSource.WORD_LIST, "x".repeat(300), listOf(KnownCandidate("猫", "よみ")))
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")

        new.backup.restore(backup)
        new.backup.restore(backup)

        assertEquals(1, new.database.backupDao().knownBatches().size)
    }

    @Test
    fun finishedBooksRemovedFromTheLibraryComeBackOnceAndKeepTheirDate() = runTest {
        val old = Phone("old")
        old.database.finishedBookDao().record(FinishedBookEntity("gone", "Gone", 5_000))
        old.database.finishedBookDao().record(FinishedBookEntity("both", "Both", null))
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")
        new.database.finishedBookDao().record(FinishedBookEntity("both", "Both", 7_000))

        new.backup.restore(backup)
        new.backup.restore(backup)

        assertEquals(
            listOf(FinishedBookEntity("both", "Both", 7_000), FinishedBookEntity("gone", "Gone", 5_000)),
            new.database.backupDao().finishedBooks(),
        )
    }

    @Test
    fun bookmarksComeBackOnceEvenForBooksNotInTheLibrary_andALocalOneAtTheSameSpotStays() = runTest {
        val old = Phone("old")
        val bookmarks = old.database.bookmarkDao()
        bookmarks.put(BookmarkEntity(contentHash = "h1", name = "Chapter one", characters = 100, total = 1_000, createdAt = 4))
        bookmarks.put(BookmarkEntity(contentHash = "h1", name = "Same spot", characters = 500, total = 1_000, createdAt = 5))
        bookmarks.put(BookmarkEntity(contentHash = "h2", name = "Other book", characters = 7, total = 90, createdAt = 6))
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")
        new.database.bookmarkDao().put(BookmarkEntity(contentHash = "h1", name = "Mine", characters = 500, total = 1_000, createdAt = 9))

        new.backup.restore(backup)
        new.backup.restore(backup)

        assertEquals(
            listOf("Chapter one", "Mine", "Other book"),
            new.database.backupDao().bookmarks().sortedBy { it.contentHash + it.characters }.map { it.name },
        )
        assertEquals(listOf("Chapter one", "Mine"), new.database.bookmarkDao().observe("h1").first().map { it.name })
    }

    @Test
    fun highlightsComeBackOnceEvenForBooksNotInTheLibrary_andALocalOneOnTheSamePassageStays() = runTest {
        val old = Phone("old")
        val marks = old.database.highlightDao()
        marks.put(HighlightEntity(contentHash = "h1", start = 100, end = 130, color = 1, text = "one", total = 1_000, createdAt = 4, note = "a note"))
        marks.put(HighlightEntity(contentHash = "h1", start = 500, end = 520, color = 2, text = "same", total = 1_000, createdAt = 5))
        marks.put(HighlightEntity(contentHash = "h2", start = 7, end = 9, color = 3, text = "other", total = 90, createdAt = 6))
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")
        new.database.highlightDao().put(HighlightEntity(contentHash = "h1", start = 500, end = 520, color = 0, text = "mine", total = 1_000, createdAt = 9))

        new.backup.restore(backup)
        new.backup.restore(backup)

        assertEquals(
            listOf("one", "mine", "other"),
            new.database.backupDao().highlights().sortedBy { it.contentHash + it.start.toString().padStart(5, '0') }.map { it.text },
        )
        val restored = new.database.highlightDao().observe("h1").first()
        assertEquals(listOf(100L to 130L, 500L to 520L), restored.map { it.start to it.end })
        assertEquals(listOf(1, 0), restored.map { it.color })
        assertEquals(listOf("a note", ""), restored.map { it.note })
    }

    @Test
    fun pronunciationsComeBackOnce_aLocalReadingStays_andBrokenOnesAreSkipped() = runTest {
        val old = Phone("old")
        val dao = old.database.pronunciationDao()
        dao.put(PronunciationEntity(contentHash = "h1", text = "雨宮", reading = "あめみや", createdAt = 1))
        dao.put(PronunciationEntity(contentHash = "h1", text = "北", reading = "きた", createdAt = 2))
        dao.put(PronunciationEntity(contentHash = "h2", text = "雨宮", reading = "うみや", createdAt = 3))
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")
        new.database.pronunciationDao().put(PronunciationEntity(contentHash = "h1", text = "北", reading = "ほく", createdAt = 9))

        val withBroken = backup.copy(pronunciations = backup.pronunciations + listOf(BackupPronunciation("", "a", "b"), BackupPronunciation("h1", "c", "")))
        new.backup.restore(withBroken)
        new.backup.restore(withBroken)

        assertEquals(
            listOf("h1:北:ほく", "h1:雨宮:あめみや", "h2:雨宮:うみや"),
            new.database.backupDao().pronunciations().map { "${it.contentHash}:${it.text}:${it.reading}" }.sorted(),
        )
    }

    @Test
    fun brokenHighlightsInABackupAreSkipped_andLongTextCut() = runTest {
        val old = Phone("old")
        val good = BackupHighlight(hash = "h", start = 5, end = 9, color = 3, text = "x".repeat(500), total = 10)
        val backup = throughFile(old.backup.export(readerSettings = null)).copy(
            highlights = listOf(
                good,
                good.copy(hash = ""),
                good.copy(start = -1),
                good.copy(start = 9, end = 9),
                good.copy(start = 20, end = 30, color = 4),
                good.copy(start = 40, end = 50, color = -1),
                good.copy(start = 60, end = 70, total = 0),
            ),
        )
        val new = Phone("new")

        new.backup.restore(backup)

        val kept = new.database.backupDao().highlights().single()
        assertEquals(HIGHLIGHT_TEXT_MAX, kept.text.length)
    }

    @Test
    fun brokenBookmarksInABackupAreSkipped_andLongNamesCut() = runTest {
        val old = Phone("old")
        val good = BackupBookmark(hash = "h", name = "x".repeat(300), characters = 5, total = 10)
        val backup = throughFile(old.backup.export(readerSettings = null)).copy(
            bookmarks = listOf(
                good,
                BackupBookmark(hash = "", name = "no book", characters = 5, total = 10),
                BackupBookmark(hash = "h", name = "negative", characters = -1, total = 10),
                BackupBookmark(hash = "h", name = "empty book", characters = 0, total = 0),
            ),
        )
        val new = Phone("new")

        new.backup.restore(backup)

        val kept = new.database.backupDao().bookmarks().single()
        assertEquals(BOOKMARK_NAME_MAX, kept.name.length)
    }

    @Test
    fun aNoteGoesThroughABackupToANewPhone_andAnOldBackupWithoutOneLoads() = runTest {
        val old = oldPhone()
        old.words.setNote(old.words.find("猫", "よみ")!!.id, "hint\nひんと")
        val backup = throughFile(old.backup.export(readerSettings = null))
        assertEquals("hint\nひんと", backup.words.single { it.expression == "猫" }.note)
        assertEquals("", backup.words.single { it.expression == "犬" }.note)

        val new = Phone("new")
        new.backup.restore(backup)
        assertEquals("hint\nひんと", new.words.find("猫", "よみ")!!.note)
        assertEquals("", new.words.find("犬", "よみ")!!.note)

        // A file made before notes existed has no "note" at all.
        val json = """{"format":"honmani-backup","version":1,"exportedAt":1,"words":[{"expression":"鳥","reading":"とり","gloss":"bird",""" +
            """"status":"LEARNING","lookupCount":1,"firstLookedUpAt":1,"lastLookedUpAt":1,"rankKey":1.0,"lastSentence":"",""" +
            """"lastSurfaceStart":0,"lastSurfaceEnd":0}]}"""
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(BackupCodec.ENTRY))
                zip.write(json.toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val loaded = BackupCodec.read(ByteArrayInputStream(bytes))
        assertEquals("", loaded.words.single().note)
        Phone("other").also {
            it.backup.restore(loaded)
            assertEquals("", it.words.find("鳥", "とり")!!.note)
        }
    }

    @Test
    fun theLearnedDateGoesThroughABackup_andAnOldBackupWithoutOneLoads() = runTest {
        val old = oldPhone()
        val learnedAt = old.words.find("犬", "よみ")!!.learnedAt
        assertNotNull(learnedAt)
        val backup = throughFile(old.backup.export(readerSettings = null))
        assertEquals(learnedAt, backup.words.single { it.expression == "犬" }.learnedAt)
        assertNull(backup.words.single { it.expression == "猫" }.learnedAt)

        val new = Phone("new")
        new.backup.restore(backup)
        assertEquals(learnedAt, new.words.find("犬", "よみ")!!.learnedAt)
        assertNull(new.words.find("猫", "よみ")!!.learnedAt)

        // A file made before learned dates existed: the Known word restores without one.
        val json = """{"format":"honmani-backup","version":1,"exportedAt":1,"words":[{"expression":"鳥","reading":"とり","gloss":"bird",""" +
            """"status":"LEARNED","lookupCount":1,"firstLookedUpAt":1,"lastLookedUpAt":1,"rankKey":1.0,"lastSentence":"",""" +
            """"lastSurfaceStart":0,"lastSurfaceEnd":0}]}"""
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(BackupCodec.ENTRY))
                zip.write(json.toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val loaded = BackupCodec.read(ByteArrayInputStream(bytes))
        assertNull(loaded.words.single().learnedAt)
        Phone("other").also {
            it.backup.restore(loaded)
            val bird = it.words.find("鳥", "とり")!!
            assertEquals(WordStatus.LEARNED, bird.status)
            assertNull(bird.learnedAt)
        }
    }

    @Test
    fun restoringABackupKeepsANoteThePhoneHas_andFillsAnEmptyOne() = runTest {
        val old = oldPhone()
        old.words.setNote(old.words.find("猫", "よみ")!!.id, "from backup")
        val withNote = throughFile(old.backup.export(readerSettings = null))
        val withoutNote = withNote.copy(words = withNote.words.map { it.copy(note = "") })

        val phone = Phone("new")
        phone.words.record(lookup("猫", null))
        // An empty note takes the backup's.
        phone.backup.restore(withNote)
        assertEquals("from backup", phone.words.find("猫", "よみ")!!.note)
        // The phone's own note is kept against a different one and against an old backup without any.
        phone.words.setNote(phone.words.find("猫", "よみ")!!.id, "mine")
        phone.backup.restore(withNote)
        assertEquals("mine", phone.words.find("猫", "よみ")!!.note)
        phone.backup.restore(withoutNote)
        assertEquals("mine", phone.words.find("猫", "よみ")!!.note)
    }

    @Test
    fun aRemovedWordsLogIsNotLoggedTwiceWhenItsRestored() = runTest {
        val phone = reviewingPhone()
        val backup = throughFile(phone.backup.export(readerSettings = null))
        val logsBefore = phone.database.backupDao().reviewLogs().size
        phone.database.wordDao().delete(phone.words.find("犬", "よみ")!!.id)

        phone.backup.restore(backup)

        assertEquals(logsBefore, phone.database.backupDao().reviewLogs().size)
    }

    @Test
    fun aBackupWithoutReviewDataOrWithAnUnknownCardStateRestoresWithoutCards() = runTest {
        val old = oldPhone()
        val plain = throughFile(old.backup.export(readerSettings = null))
        val broken = plain.copy(
            words = plain.words.map { it.copy(card = BackupCard(state = "BOGUS", due = 1, addedAt = 1), reads = listOf(BackupReadDay(5, 0))) },
        )
        val new = Phone("new")

        new.backup.restore(plain)
        Phone("other").backup.restore(broken)

        assertTrue(new.database.backupDao().reviewCards().isEmpty())
        assertTrue(plain.words.all { it.card == null && it.reviews.isEmpty() && it.reads.isEmpty() })
    }

    @Test
    fun onlyTheListedSettingsAreExported() = runTest {
        val old = Phone("old")
        old.settings.edit().putString("accent", "TEAL").putString("refold_last_export", "2026-11-01").putInt("something_else", 3).apply()

        val backup = throughFile(old.backup.export(readerSettings = null))

        assertEquals(setOf("accent"), backup.settings.keys)
    }

    @Test
    fun settingsOfAnotherTypeOrUnknownAreLeftOut() = runTest {
        val backup = throughFile(
            BackupFile(
                exportedAt = 1,
                settings = mapOf(
                    "accent" to BackupValue(BackupValue.INT, JsonPrimitive(3)),
                    "show_difficulty" to BackupValue(BackupValue.STRING, JsonArray(listOf(JsonPrimitive("x")))),
                    "anki_deck" to BackupValue(BackupValue.STRING, JsonPrimitive("Mining")),
                    "something_else" to BackupValue(BackupValue.STRING, JsonPrimitive("x")),
                ),
            ),
        )
        val new = Phone("new")

        new.backup.restore(backup)

        assertEquals(mapOf("anki_deck" to "Mining"), new.settings.all)
    }

    @Test
    fun aBlankDeckOrVoiceOrAnUnknownNameIsSkipped_theLocalValueStays() = runTest {
        fun text(value: String) = BackupValue(BackupValue.STRING, JsonPrimitive(value))
        val backup = throughFile(
            BackupFile(
                exportedAt = 1,
                settings = mapOf(
                    "anki_deck" to text("  "),
                    "anki_google_voice" to text(""),
                    "anki_audio" to text("LOUD"),
                    "anki_card_style" to text("NOPE"),
                    "review_auto_play" to text("SOMETIMES"),
                    "anki_sentence_speed" to text("SLOWER"),
                ),
            ),
        )
        val new = Phone("new")
        new.settings.edit().putString("anki_deck", "Mining").putString("anki_audio", "GOOGLE").apply()

        new.backup.restore(backup)

        assertEquals(
            mapOf("anki_deck" to "Mining", "anki_audio" to "GOOGLE", "anki_sentence_speed" to "SLOWER"),
            new.settings.all,
        )
    }

    @Test
    fun aRestoreThatIsCancelledAfterItStartedStillFinishesItsFileSteps() = runTest {
        val old = oldPhone()
        val backup = throughFile(old.backup.export(readerSettings = null))
        lateinit var job: Job
        val cancelling = Phone("cancelling", installationId = { job.cancel(); "cancelling" })

        job = launch(Dispatchers.Unconfined) { cancelling.backup.restore(backup) }
        job.join()

        // Cancelled inside the database part, yet the steps after it ran.
        assertEquals(old.milestones.seen.value, cancelling.milestones.seen.value)
        assertEquals(old.progress.load(), cancelling.progress.load())
        assertEquals(old.stretches.all().mapValues { it.value.toList() }, cancelling.stretches.all().mapValues { it.value.toList() })
        assertEquals(old.days().sumOf { it.characters }, cancelling.days().sumOf { it.characters })
        assertTrue(cancelling.milestones.seen.value.isNotEmpty())
    }

    @Test
    fun aFileStepThatThrowsDoesNotSkipTheOthers_andTheRestoreFailsAfterwards() = runTest {
        val old = oldPhone()
        val backup = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new", milestoneFails = true)

        assertThrows(IllegalStateException::class.java) { runBlocking { new.backup.restore(backup) } }

        assertEquals(old.progress.load(), new.progress.load())
        assertEquals(old.stretches.all().mapValues { it.value.toList() }, new.stretches.all().mapValues { it.value.toList() })
        assertEquals("TEAL", new.settings.getString("accent", null))
    }

    @Test
    fun theReadAloudSpeedComesBackWithTheSettings() = runTest {
        val backup = throughFile(
            BackupFile(
                exportedAt = 1,
                settings = mapOf("read_aloud_rate" to BackupValue(BackupValue.FLOAT, JsonPrimitive(1.5))),
            ),
        )
        val new = Phone("new")

        new.backup.restore(backup)

        assertEquals(mapOf("read_aloud_rate" to 1.5f), new.settings.all)
    }

    @Test
    fun aNonFiniteNumberInADamagedBackupIsSkipped() = runTest {
        val backup = throughFile(
            BackupFile(
                exportedAt = 1,
                settings = mapOf(
                    "accent_custom_hue" to BackupValue(BackupValue.FLOAT, JsonPrimitive("NaN")),
                    "read_aloud_rate" to BackupValue(BackupValue.FLOAT, JsonPrimitive("Infinity")),
                ),
            ),
        )
        val new = Phone("new")

        new.backup.restore(backup)

        assertEquals(emptyMap<String, Any?>(), new.settings.all)
    }

    @Test
    fun theOwnNoteTypeAndItsMappingsComeBackWithTheSettings_butNotItsId() = runTest {
        val mappings = app.honmani.reader.anki.FieldMapping.toJson(
            mapOf(
                "Lapis \"日本語\"" to app.honmani.reader.anki.FieldMapping(
                    mapOf("Expression" to app.honmani.reader.anki.CardSource.WORD),
                ),
            ),
        )
        val backup = throughFile(
            BackupFile(
                exportedAt = 1,
                settings = mapOf(
                    "anki_card_style" to BackupValue(BackupValue.STRING, JsonPrimitive("CUSTOM")),
                    "anki_custom_note_type_name" to BackupValue(BackupValue.STRING, JsonPrimitive("Lapis \"日本語\"")),
                    "anki_field_mappings" to BackupValue(BackupValue.STRING, JsonPrimitive(mappings)),
                    "anki_custom_note_type" to BackupValue(BackupValue.LONG, JsonPrimitive(5)),
                ),
            ),
        )
        val new = Phone("new")

        new.backup.restore(backup)

        assertEquals(
            mapOf("anki_card_style" to "CUSTOM", "anki_custom_note_type_name" to "Lapis \"日本語\"", "anki_field_mappings" to mappings),
            new.settings.all,
        )
    }

    @Test
    fun anEditedBackupWithABadDayOrTheSameWordTwiceStillRestores() = runTest {
        val good = throughFile(oldPhone().backup.export(readerSettings = null))
        val edited = good.copy(
            readingDays = good.readingDays + good.readingDays.first().copy(day = "2026-1-5"),
            words = good.words + good.words.first(),
        )
        val new = Phone("new")

        val result = new.backup.restore(edited)

        assertEquals(good.words.size, result.wordsAdded)
        assertTrue(new.days().none { it.day == "2026-1-5" })
        assertEquals(good.readingDays.size, new.days().size)
    }

    @Test
    fun restoringTheSameBackupTwiceChangesNothing() = runTest {
        val backup = throughFile(oldPhone().backup.export(readerSettings = null))
        val new = Phone("new")
        new.backup.restore(backup)
        val once = new.snapshot()

        val again = new.backup.restore(backup)

        assertEquals(once, new.snapshot())
        assertEquals(0, again.wordsAdded)
        assertEquals(0, again.booksWaiting)
        assertEquals(0, again.catalogsAdded)
    }

    @Test
    fun aBackupOfARestoredPhoneRestoresLikeTheFirst() = runTest {
        val backup = throughFile(oldPhone().backup.export(readerSettings = null))
        val middle = Phone("middle")
        middle.backup.restore(backup)
        val new = Phone("new")
        new.backup.restore(throughFile(middle.backup.export(readerSettings = null)))
        val once = new.snapshot()

        // The first backup again: the books waiting and the removed book's reading are the same ones.
        new.backup.restore(backup)

        assertEquals(once, new.snapshot())
        assertEquals(6_000L, new.days().sumOf { it.characters })
    }

    @Test
    fun aRestoreKeepsWhatThisPhoneHas_andTakesTheFurtherPosition() = runTest {
        val backup = throughFile(oldPhone().backup.export(readerSettings = null))
        val new = Phone("new")
        val book = new.addBook("hash-a", characters = 1_000, progress = 0.05f)
        new.read(book.id, "2026-10-21", seconds = 900, characters = 500)
        new.read(book.id, "2026-10-22", seconds = 100, characters = 100)
        new.words.record(lookup("猫", book.id))

        val summary = new.backup.restore(backup)

        assertEquals(1, summary.booksInLibrary)
        assertEquals(0, summary.booksWaiting)
        assertEquals(listOf(book.id), summary.positions.map { it.id })
        assertEquals(5_000L, new.database.bookDao().find(book.id)?.characters)
        // Both phones' reading of a day adds up (400 s and 2,000 characters on the old one).
        val days = new.days().filter { it.bookId == book.id }.perBookAndDay().associateBy { it.day }
        assertEquals(600L, days.getValue("2026-10-20").seconds)
        assertEquals(1_300L, days.getValue("2026-10-21").seconds)
        assertEquals(2_500L, days.getValue("2026-10-21").characters)
        assertEquals(100L, days.getValue("2026-10-22").seconds)
        assertEquals(1, new.database.backupDao().words().count { it.expression == "猫" })
        assertEquals(RestoredPosition(5_000, 0.25f, savedAt = LAST_OPENED), new.restored.takePosition("hash-a"))
    }

    @Test
    fun aNewerBackupUpdatesAWaitingBookItKnowsFurtherAlong() = runTest {
        val first = throughFile(oldPhone().backup.export(readerSettings = null))
        val new = Phone("new")
        new.backup.restore(first)
        val key = first.books.first { it.key == "hash-a" }
        val further = first.copy(
            books = first.books.map {
                if (it.key == "hash-a") it.copy(book = it.book!!.copy(characters = 9_000)) else it
            },
        )

        new.backup.restore(further)

        assertEquals(9_000L, new.restored.waiting().first { it.key == "hash-a" }.details?.characters)
        assertEquals(1, new.restored.waiting().count { it.key == "hash-a" })
        assertEquals(key.book!!.characters, 5_000L)
        val book = new.addBook("hash-a")
        val merged = new.backup.onBookAdded(book)
        assertEquals(9_000L, merged.characters)
    }

    @Test
    fun aNonNumberProgressInABackupBecomesZero() = runTest {
        val backup = oldPhone().backup.export(readerSettings = null)
        val new = Phone("new")
        val book = new.addBook("hash-a", characters = 100, progress = 0.5f)
        val nan = backup.copy(
            books = backup.books.map { if (it.key == "hash-a") it.copy(book = it.book!!.copy(progress = Float.NaN)) else it },
        )

        new.backup.restore(nan)

        assertEquals(0f, new.database.bookDao().find(book.id)!!.progress, 0f)
    }

    @Test
    fun restoringOnTheSamePhoneDoesNotCountTheReadingOfRemovedBooksTwice() = runTest {
        val phone = oldPhone()
        // A lookup in the removed book (id 99), too.
        phone.database.backupDao().insertLookupEvents(listOf(LookupEventEntity(lookedUpAt = 5, bookId = 99)))
        val before = phone.snapshot()
        val backup = throughFile(phone.backup.export(readerSettings = null))

        phone.backup.restore(backup)

        assertEquals(6_000L, phone.days().sumOf { it.characters })
        assertTrue(phone.days().none { it.bookId < 0 })
        assertEquals(1, phone.database.backupDao().lookupEvents().count { it.bookId == 99L })
        assertTrue(phone.restored.waiting().isEmpty())
        assertEquals(before, phone.snapshot())
    }

    @Test
    fun mangaReadingIsNotCountedTwice_andStaysWithItsSeriesOnANewPhone() = runTest {
        val series = mangaStatsBookId(MangaSeriesId.of("Yotsuba"))
        val phone = oldPhone()
        phone.read(series, "2026-10-01", seconds = 353, characters = 40)
        val before = phone.days().toSet()
        val backup = throughFile(phone.backup.export(readerSettings = null))
        phone.read(series, "2026-10-02", seconds = 30, characters = 0)

        repeat(2) { phone.backup.restore(backup) }

        assertEquals(before + ReadingDayEntity(series, "2026-10-02", seconds = 30), phone.days().toSet())

        val new = Phone("new")
        repeat(2) { new.backup.restore(backup) }
        assertEquals(353L, new.days().filter { it.bookId == series }.sumOf { it.seconds })
        assertEquals(before.sumOf { it.seconds }, new.days().sumOf { it.seconds })
    }

    @Test
    fun ankiNotesOfAnotherPhoneAreNotTakenOver() = runTest {
        val old = oldPhone()
        old.words.setAnkiNote(old.words.find("猫", "よみ")!!.id, 1234)
        val backup = throughFile(old.backup.export(readerSettings = null))
        val file = BackupCodec.read(ByteArrayInputStream(ByteArrayOutputStream().also { BackupCodec.write(backup, it) }.toByteArray()))
        // A backup from an older version still names the note.
        val withNote = file.copy(words = file.words.map { if (it.expression == "猫") it.copy(ankiNoteId = 1234) else it })
        val new = Phone("new")
        new.backup.restore(throughFile(withNote))

        assertNull(new.words.find("猫", "よみ")!!.ankiNoteId)
        // Still Anki's to review: it does not join the new phone's reviews.
        assertEquals(app.honmani.reader.data.words.WordScheduler.ANKI, new.words.find("猫", "よみ")!!.scheduler)
        // Without Anki on the new phone the reader takes such words over.
        val cat = new.words.find("猫", "よみ")!!.id
        assertEquals("only the words asked for", 0, new.words.reviewHere(listOf(cat + 1_000)))
        assertEquals(1, new.words.reviewHere(listOf(cat)))
        assertEquals(app.honmani.reader.data.words.WordScheduler.HONMANI, new.words.find("猫", "よみ")!!.scheduler)
        assertEquals(0, new.words.reviewHere(listOf(cat)))
        assertNull(old.backup.export(readerSettings = null).words.first { it.expression == "猫" }.ankiNoteId)
    }

    @Test
    fun statisticsDoNotStayUnderIdsOfBooksThatCouldNotBeNoted() = runTest {
        val backup = throughFile(oldPhone().backup.export(readerSettings = null))
        val new = Phone("new")
        // A non-empty directory cannot be replaced by the file, so the write fails.
        new.restoredFile.resolve("inner").mkdirs()

        assertTrue(runCatching { new.backup.restore(backup) }.isFailure)
        assertTrue(new.days().isEmpty())
        assertTrue(new.database.backupDao().words().isEmpty())

        new.restoredFile.deleteRecursively()
        new.backup.restore(backup)
        assertTrue(new.days().isNotEmpty())
        val known = new.restored.waiting().map { it.id }.toSet()
        assertTrue(new.days().all { it.bookId in known })
    }

    @Test
    fun aLongTimeReadersBackupIsWrittenAndReadAgain() {
        // 15,000 looked-up words with 4 sentences each, 10,000 known words, 100,000 counted lookups.
        val sentence = "吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。何でも薄暗いじめじめした所でニャーニャー泣いていた事だけは記憶している。"
        val words = List(25_000) { i ->
            BackupWord(
                expression = "語$i", reading = "ご$i", gloss = "a word, number $i", status = "LEARNING", lookupCount = 4, firstLookedUpAt = i.toLong(),
                lastLookedUpAt = i + 1L, rankKey = i / 3.0, lastSentence = sentence, lastSurfaceStart = 0, lastSurfaceEnd = 2,
                progress = BackupWordStep(3, 4, 5, learned = false),
                lookups = List(if (i < 15_000) 4 else 0) { BackupWordLookup("語$i", "$i.$it $sentence", 0, 2, "hash-a", "吾輩は猫である", 5L * i + it, position = i.toLong()) },
            )
        }
        val backup = BackupFile(exportedAt = 1, words = words, lookupEvents = List(100_000) { BackupLookupEvent(1_700_000_000_000L + it, "hash-a") })
        val bytes = ByteArrayOutputStream().also { BackupCodec.write(backup, it) }.toByteArray()

        // Above the old limit of 32 MB that such a file could be written but not read with.
        assertTrue(BackupCodec.toJson(backup).toByteArray().size > 32 * 1024 * 1024)
        assertTrue(bytes.size < AutoBackup.MAX_BYTES)
        assertEquals(backup, BackupCodec.read(ByteArrayInputStream(bytes)))
    }

    @Test
    fun theFingerprintIgnoresWhenTheBackupWasMade() {
        val backup = BackupFile(exportedAt = 1, folders = listOf("棚"))
        assertEquals(BackupCodec.fingerprint(backup), BackupCodec.fingerprint(backup.copy(exportedAt = 2)))
        assertNotEquals(BackupCodec.fingerprint(backup), BackupCodec.fingerprint(backup.copy(folders = listOf("本"))))
    }

    @Test
    fun aFailedMoveLeavesTheRestoredBookWaiting() = runTest {
        val old = oldPhone()
        val new = Phone("new")
        new.backup.restore(throughFile(old.backup.export(readerSettings = null)))
        val added = new.addBook("hash-a")
        new.database.close()

        runCatching { new.backup.onBookAdded(added) }.also { assertTrue(it.isFailure) }

        assertTrue(new.restored.waiting().any { it.key == "hash-a" })
    }

    @Test
    fun aBookWithoutAnOpeningDateTakesTheBackupsTimeForItsPosition() = runTest {
        val old = Phone("old")
        old.addBook("hash-b", characters = 800, progress = 0.5f)
        val new = Phone("new")
        val book = new.addBook("hash-b", characters = 100, progress = 0.1f)

        new.backup.restore(throughFile(old.backup.export(readerSettings = null)))

        assertEquals(RestoredPosition(800, 0.5f, savedAt = 1_800_000_000_000L), new.restored.takePosition(book.contentHash))
    }

    @Test(expected = BackupFormatException::class)
    fun aZipWithoutABackupIsRefused() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("book.xhtml"))
                zip.write("<html/>".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        BackupCodec.read(ByteArrayInputStream(bytes))
    }

    @Test(expected = BackupFormatException::class)
    fun aBackupFromANewerVersionIsRefused() {
        throughFile(BackupFile(exportedAt = 1, version = BackupFile.VERSION + 1))
    }

    @Test(expected = BackupFormatException::class)
    fun aBackupWhoseDataInflatesBeyondTheLimitIsRefused() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(BackupCodec.ENTRY))
                zip.write(ByteArray(10_000) { ' '.code.toByte() })
                zip.closeEntry()
            }
        }.toByteArray()
        BackupCodec.read(ByteArrayInputStream(bytes), maxJsonBytes = 5_000)
    }

    @Test
    fun aBackupWithoutItsCatalogsAddsNone() = runTest {
        val old = Phone("old")
        old.database.opdsCatalogDao().insert(OpdsCatalogEntity(title = "Home", url = "http://nas/opds", addedAt = 1))
        val file = throughFile(old.backup.export(readerSettings = null))
        val new = Phone("new")

        val summary = new.backup.restore(file.withoutCatalogs())

        assertEquals(0, summary.catalogsAdded)
        assertTrue(new.database.backupDao().catalogs().isEmpty())
    }

    @Test
    fun anIgnoredWordComesBackIgnored_andAnOldBackupWithoutTheFieldRestoresNotIgnored() = runTest {
        val old = Phone("old")
        old.words.record(lookup("猫", null))
        old.words.record(lookup("犬", null))
        old.words.setIgnored("猫", "よみ", true)
        val backup = throughFile(old.backup.export(readerSettings = null))
        assertEquals(mapOf("猫" to true, "犬" to false), backup.words.associate { it.expression to it.ignored })

        val new = Phone("new")
        new.backup.restore(backup)
        assertEquals(true, new.words.find("猫", "よみ")!!.ignored)
        assertEquals(false, new.words.find("犬", "よみ")!!.ignored)

        // Restoring on a phone that ignored it meanwhile (or not) keeps the ignoring.
        val other = Phone("other")
        other.words.record(lookup("猫", null))
        other.backup.restore(backup)
        assertEquals(true, other.words.find("猫", "よみ")!!.ignored)

        val without = Phone("without")
        without.backup.restore(backup.copy(words = backup.words.map { it.copy(ignored = false) }))
        assertEquals(false, without.words.find("猫", "よみ")!!.ignored)
    }

    private suspend fun Phone.folderOf(hash: String): String? {
        val book = database.bookDao().findByHash(hash)!!
        return book.folderId?.let { id -> database.folderDao().all().first { it.id == id }.name }
    }

    private suspend fun Phone.putInFolder(hash: String, name: String) {
        val folders = app.honmani.reader.data.library.Folders(database.folderDao())
        val book = database.bookDao().findByHash(hash)!!
        folders.createFor(book.id, name)
    }

    @Test
    fun foldersGoThroughABackup_emptyOnesToo_andABookWaitingGetsItsFolderWhenAdded() = runTest {
        val old = Phone("old")
        old.addBook("hash-a")
        old.addBook("hash-b")
        old.putInFolder("hash-a", "Novels")
        app.honmani.reader.data.library.Folders(old.database.folderDao()).create("Empty")
        val backup = throughFile(old.backup.export(readerSettings = null))

        assertEquals(setOf("Novels", "Empty"), backup.folders.toSet())
        assertEquals("Novels", backup.books.single { it.key == "hash-a" }.book!!.folder)
        assertNull(backup.books.single { it.key == "hash-b" }.book!!.folder)

        val new = Phone("new")
        new.backup.restore(backup)
        assertEquals(setOf("Novels", "Empty"), new.database.folderDao().all().map { it.name }.toSet())

        // The book is not here yet: it keeps waiting, and takes its folder when it is added.
        val added = new.addBook("hash-a")
        val merged = new.backup.onBookAdded(added)
        new.database.bookDao().find(added.id)!!.let { assertEquals(merged.folderId, it.folderId) }
        assertEquals("Novels", new.folderOf("hash-a"))
        assertEquals(2, new.database.folderDao().all().size)
    }

    @Test
    fun aRestoreReusesAFolderWithTheSameName_andKeepsTheFolderABookIsInAlready() = runTest {
        val old = Phone("old")
        old.addBook("hash-a")
        old.addBook("hash-b")
        old.putInFolder("hash-a", "novels")
        old.putInFolder("hash-b", "Manga")
        val backup = throughFile(old.backup.export(readerSettings = null))

        val new = Phone("new")
        new.addBook("hash-a")
        new.addBook("hash-b")
        new.putInFolder("hash-a", "Novels")
        new.putInFolder("hash-b", "Mine")
        val novelsId = new.database.bookDao().findByHash("hash-a")!!.folderId

        new.backup.restore(backup)
        new.backup.restore(backup)

        // A book in a folder stays there; the folder with the same name (any case) is not made twice.
        assertEquals("Novels", new.folderOf("hash-a"))
        assertEquals(novelsId, new.database.bookDao().findByHash("hash-a")!!.folderId)
        assertEquals("Mine", new.folderOf("hash-b"))
        assertEquals(listOf("Manga", "Mine", "Novels"), new.database.folderDao().all().map { it.name }.sorted())
    }

    @Test
    fun aRestoredBookWithoutAFolderOnThisPhoneTakesTheBackupsFolder_andOnlyThen() = runTest {
        val old = Phone("old")
        old.addBook("hash-a")
        old.putInFolder("hash-a", "Novels")
        val backup = throughFile(old.backup.export(readerSettings = null))

        val new = Phone("new")
        new.addBook("hash-a")
        new.backup.restore(backup)
        assertEquals("Novels", new.folderOf("hash-a"))

        // Taken out of the folder afterwards, a second restore puts it back only because the book has none now.
        new.database.folderDao().setBookFolder(new.database.bookDao().findByHash("hash-a")!!.id, null)
        new.backup.restore(backup)
        assertEquals("Novels", new.folderOf("hash-a"))
    }

    @Test
    fun anOldBackupWithoutFoldersLoads_andTakesNoBookOutOfItsFolder() = runTest {
        val old = Phone("old")
        old.addBook("hash-a")
        val file = throughFile(old.backup.export(readerSettings = null))
        // Written as an app before folders did: no "folders", no "folder" in a book.
        val json = WITH_DEFAULTS.encodeToString(BackupFile.serializer(), file)
            .replace(Regex(""","folders":\[[^\]]*]"""), "")
            .replace(Regex(""","folder":null"""), "")
            .replace(Regex(""","folderTimes":\{}"""), "")
        assertTrue(!json.contains("\"folder"))
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(BackupCodec.ENTRY))
                zip.write(json.toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val loaded = BackupCodec.read(ByteArrayInputStream(bytes))
        assertEquals(emptyList<String>(), loaded.folders)
        assertNull(loaded.books.single().book!!.folder)

        val new = Phone("new")
        new.addBook("hash-a")
        new.putInFolder("hash-a", "Novels")
        new.backup.restore(loaded)
        assertEquals("Novels", new.folderOf("hash-a"))
        assertEquals(1, new.database.folderDao().all().size)
    }

    @Test
    fun aFuriganaOverrideGoesThroughABackup_andAnOldBackupWithoutOneLoads() = runTest {
        val old = oldPhone()
        old.words.setFurigana("猫", "よみ", "猫[ねこ]")
        val backup = throughFile(old.backup.export(readerSettings = null))
        assertEquals("猫[ねこ]", backup.words.single { it.expression == "猫" }.furigana)
        assertEquals("", backup.words.single { it.expression == "犬" }.furigana)

        val new = Phone("new")
        new.backup.restore(backup)
        assertEquals("猫[ねこ]", new.words.find("猫", "よみ")!!.furigana)
        assertEquals("よみ", new.words.find("猫", "よみ")!!.reading)
        assertEquals("", new.words.find("犬", "よみ")!!.furigana)

        // A value that does not fit its word is dropped instead of stored.
        val broken = backup.copy(words = backup.words.map { it.copy(furigana = if (it.expression == "猫") "犬[いぬ" else "") })
        Phone("broken").also {
            it.backup.restore(broken)
            assertEquals("", it.words.find("猫", "よみ")!!.furigana)
        }

        // A file made before the override existed has no "furigana" at all.
        val json = """{"format":"honmani-backup","version":1,"exportedAt":1,"words":[{"expression":"鳥","reading":"とり","gloss":"bird",""" +
            """"status":"LEARNING","lookupCount":1,"firstLookedUpAt":1,"lastLookedUpAt":1,"rankKey":1.0,"lastSentence":"",""" +
            """"lastSurfaceStart":0,"lastSurfaceEnd":0}]}"""
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(BackupCodec.ENTRY))
                zip.write(json.toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val loaded = BackupCodec.read(ByteArrayInputStream(bytes))
        assertEquals("", loaded.words.single().furigana)
    }

    @Test
    fun restoringABackupKeepsAFuriganaOverrideThePhoneHas_andFillsAnEmptyOne() = runTest {
        val old = oldPhone()
        old.words.setFurigana("猫", "よみ", "猫[ねこ]")
        val withOverride = throughFile(old.backup.export(readerSettings = null))
        val without = withOverride.copy(words = withOverride.words.map { it.copy(furigana = "") })

        val phone = Phone("new")
        phone.words.record(lookup("猫", null))
        phone.backup.restore(withOverride)
        assertEquals("猫[ねこ]", phone.words.find("猫", "よみ")!!.furigana)
        // The phone's own correction stays against a different one and against a backup without any.
        phone.words.setFurigana("猫", "よみ", "猫[びょう]")
        phone.backup.restore(withOverride)
        assertEquals("猫[びょう]", phone.words.find("猫", "よみ")!!.furigana)
        phone.backup.restore(without)
        assertEquals("猫[びょう]", phone.words.find("猫", "よみ")!!.furigana)
    }

    @Test
    fun repeatedBookmarksAndHighlightsInABackup_comeBackOnce() = runTest {
        val old = Phone("old")
        val mark = BackupBookmark(hash = "h", name = "first", characters = 5, total = 10)
        val line = BackupHighlight(hash = "h", start = 5, end = 9, color = 1, text = "t", total = 10)
        val backup = throughFile(old.backup.export(readerSettings = null)).copy(
            bookmarks = listOf(mark, mark.copy(name = "again")),
            highlights = listOf(line, line.copy(color = 2)),
        )
        val new = Phone("new")

        new.backup.restore(backup)
        new.backup.restore(backup)

        assertEquals(listOf("first"), new.database.backupDao().bookmarks().map { it.name })
        assertEquals(listOf(1), new.database.backupDao().highlights().map { it.color })
    }

    /** What an export of ッツ or Hoshi Reader makes: books by their title. */
    private fun history(characters: Long = 9_000) = BackupFile(
        exportedAt = 5,
        books = listOf(
            BackupBook("ttu:bookhash-a", BackupBookDetails(title = "Book hash-a", format = "EPUB", source = "LOCAL", addedAt = 1, lastOpenedAt = 3, progress = 0.5f, characters = characters)),
            BackupBook("ttu:bookhash-b", BackupBookDetails(title = "Book hash-b", format = "EPUB", source = "LOCAL", addedAt = 1, lastOpenedAt = 3, progress = 0.1f, characters = 700)),
        ),
        readingDays = listOf(
            BackupReadingDay("ttu:bookhash-a", "2026-01-01", 600, 9_000, device = TtuHistory.DEVICE),
            BackupReadingDay("ttu:bookhash-b", "2026-01-02", 60, 700, device = TtuHistory.DEVICE),
        ),
        history = true,
    )

    @Test
    fun anotherReadersHistoryFindsItsBooksByTitle() = runTest {
        val phone = Phone("new")
        val here = phone.addBook("hash-a")
        phone.read(here.id, "2026-01-01", 100, 1_000)

        val summary = phone.backup.restore(history())
        phone.backup.restore(history())

        assertEquals(1, summary.booksInLibrary)
        assertEquals(1, summary.booksWaiting)
        assertEquals(9_000L, phone.database.bookDao().find(here.id)?.characters)
        assertEquals("beside what was read here, and once", 10_000L, phone.days().filter { it.bookId == here.id }.sumOf { it.characters })
        assertEquals(0L, phone.days().filter { it.bookId == here.id && it.deviceId.isEmpty() }.sumOf { it.characters } - 1_000)

        // Other phones get it with the book, not under a name that changes.
        val synced = phone.backup.export(readerSettings = null, sync = SyncIdentity("device-new", "New"))
        assertTrue(synced.books.none { TtuHistory.isKey(it.key) })
        assertEquals(setOf("hash-a"), synced.readingDays.map { it.book }.toSet())

        val later = phone.addBook("hash-b")
        val joined = phone.backup.onBookAdded(later)
        assertEquals(700L, joined.characters)
        assertEquals(700L, phone.days().single { it.bookId == later.id }.characters)
        assertEquals(RestoredPosition(700, 0.1f, savedAt = 3), phone.restored.takePosition("hash-b"))
        assertTrue(phone.restored.waiting().isEmpty())
        // Imported once more, it meets the book under its file.
        phone.backup.restore(history())
        assertEquals(700L, phone.days().filter { it.bookId == later.id }.sumOf { it.characters })
        assertTrue(phone.restored.waiting().isEmpty())
    }
}
