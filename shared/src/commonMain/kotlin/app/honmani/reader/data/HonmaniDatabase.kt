package app.honmani.reader.data

import androidx.sqlite.execSQL
import androidx.sqlite.SQLiteConnection
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import app.honmani.reader.data.backup.BackupDao
import app.honmani.reader.data.difficulty.DifficultyDao
import app.honmani.reader.data.dictionary.DictionaryDao
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.GlossaryConverters
import app.honmani.reader.data.dictionary.GlossaryPresetEntity
import app.honmani.reader.data.dictionary.KanjiDao
import app.honmani.reader.data.dictionary.KanjiEntity
import app.honmani.reader.data.dictionary.TagDao
import app.honmani.reader.data.dictionary.TagEntity
import app.honmani.reader.data.dictionary.TermMetaDao
import app.honmani.reader.data.dictionary.TermMetaEntity
import app.honmani.reader.data.dictionary.TermDao
import app.honmani.reader.data.dictionary.TermEntity
import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookmarkDao
import app.honmani.reader.data.library.BookmarkEntity
import app.honmani.reader.data.library.FolderDao
import app.honmani.reader.data.merge.TombstoneDao
import app.honmani.reader.data.merge.TombstoneEntity
import app.honmani.reader.data.library.FolderEntity
import app.honmani.reader.data.library.HighlightDao
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.library.PronunciationDao
import app.honmani.reader.data.library.PronunciationEntity
import app.honmani.reader.data.library.RemovedBookEntity
import app.honmani.reader.data.opds.OpdsCatalogDao
import app.honmani.reader.data.opds.OpdsCatalogEntity
import app.honmani.reader.data.review.ReadDayEntity
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewDao
import app.honmani.reader.data.review.ReviewLogEntity
import app.honmani.reader.data.stats.FinishedBookDao
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.ReadingDao
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.words.WordDao
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.LookupEventEntity
import app.honmani.reader.data.words.KnownBatchDao
import app.honmani.reader.data.words.KnownBatchEntity
import app.honmani.reader.data.words.KnownBatchWordEntity
import app.honmani.reader.data.words.WordLookupEntity

// A version in app/schemas/released.txt is on people's devices and never edited: every change after it needs a new version, a migration in MIGRATIONS and a test in
// DatabaseMigrationTest. Users' data must survive updates.
@Database(
    entities = [
        DictionaryEntity::class,
        TermEntity::class,
        TagEntity::class,
        TermMetaEntity::class,
        KanjiEntity::class,
        FolderEntity::class,
        BookEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class,
        PronunciationEntity::class,
        WordEntity::class,
        WordLookupEntity::class,
        KnownBatchEntity::class,
        KnownBatchWordEntity::class,
        LookupEventEntity::class,
        OpdsCatalogEntity::class,
        RemovedBookEntity::class,
        ReadingDayEntity::class,
        FinishedBookEntity::class,
        GlossaryPresetEntity::class,
        ReviewCardEntity::class,
        ReviewLogEntity::class,
        ReadDayEntity::class,
        TombstoneEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@ConstructedBy(HonmaniDatabaseConstructor::class)
@TypeConverters(GlossaryConverters::class)
abstract class HonmaniDatabase : RoomDatabase() {
    abstract fun dictionaryDao(): DictionaryDao

    abstract fun termDao(): TermDao

    abstract fun tagDao(): TagDao

    abstract fun termMetaDao(): TermMetaDao

    abstract fun kanjiDao(): KanjiDao

    abstract fun bookDao(): BookDao

    abstract fun folderDao(): FolderDao

    abstract fun bookmarkDao(): BookmarkDao
    abstract fun highlightDao(): HighlightDao
    abstract fun pronunciationDao(): PronunciationDao

    abstract fun wordDao(): WordDao

    abstract fun knownBatchDao(): KnownBatchDao

    abstract fun opdsCatalogDao(): OpdsCatalogDao

    abstract fun readingDao(): ReadingDao

    abstract fun finishedBookDao(): FinishedBookDao

    abstract fun reviewDao(): ReviewDao

    /** Deletion markers for the sync merge. */
    abstract fun tombstoneDao(): TombstoneDao

    /** Reads the dictionary tables for book grading; no tables of its own. */
    abstract fun difficultyDao(): DifficultyDao

    /** Whole tables for backups; no tables of its own. */
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "honmani.db"

        /** From one schema version to the next, oldest first; see `app/schemas` for each version. */
        val MIGRATIONS: Array<Migration> = arrayOf(
            // Notes on highlights.
            object : Migration(1, 2) {
                override fun migrate(connection: SQLiteConnection) {
                    connection.execSQL("ALTER TABLE highlight ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                }
            },
        )
    }
}

@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object HonmaniDatabaseConstructor : RoomDatabaseConstructor<HonmaniDatabase> {
    override fun initialize(): HonmaniDatabase
}
