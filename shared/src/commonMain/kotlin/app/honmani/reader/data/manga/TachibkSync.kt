package app.honmani.reader.data.manga

import app.honmani.reader.platform.KeyValueStore
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Type of ahead-only change proposed from a Mihon `.tachibk` backup. */
enum class TachibkChangeKind {
    /** Marks an existing Honmani chapter as completed because Mihon already finished it. */
    MARK_COMPLETED,

    /** Advances a non-completed Honmani chapter to a strictly greater page number from Mihon. */
    ADVANCE_PAGE,

    /** Records a completed chapter that Mihon already auto-deleted before Honmani ever saw it. */
    ADD_COMPLETED_NOT_ON_DEVICE,
}

/** One ahead-only chapter update computed by [TachibkSync.computeAheadOnlyDiff]. */
data class TachibkChapterUpdate(
    val seriesId: String,
    val seriesTitle: String,
    val altTitles: List<String>,
    val sourceName: String?,
    val canonicalChapterKey: String,
    val chapterTitle: String,
    val chapterNumber: Float?,
    val volume: String?,
    val kind: TachibkChangeKind,
    val newStatus: MangaReadStatus,
    val newLastPage: Int,
    val lastReadAt: Long,
)

/** Summary of strictly ahead-only updates found in a `.tachibk` backup. */
data class TachibkDiff(
    val updates: List<TachibkChapterUpdate>,
    val matchedSeriesCount: Int,
) {
    val isEmpty: Boolean get() = updates.isEmpty()
    val chapterCount: Int get() = updates.size

    /** Those read to their end, and those only begun. */
    val readCount: Int get() = updates.count { it.newStatus == MangaReadStatus.COMPLETED }
    val begunCount: Int get() = chapterCount - readCount

    /** What is still further than [library], which may have caught up since. */
    fun remaining(library: MangaLibrarySnapshot): TachibkDiff {
        val here = library.chapters.associateBy { it.seriesId to it.canonicalChapterKey }
        return copy(
            updates = updates.filter { update ->
                val chapter = here[update.seriesId to update.canonicalChapterKey] ?: return@filter true
                chapter.status != MangaReadStatus.COMPLETED &&
                    (update.newStatus == MangaReadStatus.COMPLETED || update.newLastPage > chapter.lastPage)
            },
        )
    }
}

/** Pending user confirmation prompt for a newer `.tachibk` backup with ahead progress. */
data class TachibkPromptCandidate(
    val file: ScannedTachibk,
    val fingerprint: String,
    val diff: TachibkDiff,
)

/**
 * Strictly ahead-only progress sync from Mihon `.tachibk` backups into [MangaLibraryStore].
 *
 * Guarantees:
 * - Never rewinds Honmani progress (a completed chapter stays completed; a further page stays).
 * - Preserves chapters Mihon auto-deleted before Honmani ever scanned them as
 *   `isDownloaded = false, status = COMPLETED` rows.
 * - Prompts the user at most once per newer backup file using a `fileName:size:modified`
 *   fingerprint stored in `deviceStore`.
 * - Respects the user-configurable `mihon_tachibk_auto_apply` preference (default `false`).
 */
class TachibkSync(
    private val libraryStore: MangaLibraryStore,
    private val deviceStore: KeyValueStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _autoApply = MutableStateFlow(deviceStore.getBoolean(KEY_AUTO_APPLY, false))

    /** Whether newer `.tachibk` backups apply ahead-only progress automatically without prompting. */
    val autoApply: StateFlow<Boolean> = _autoApply.asStateFlow()

    /** Updates the persisted auto-apply preference. */
    fun setAutoApply(enabled: Boolean) {
        deviceStore.edit { putBoolean(KEY_AUTO_APPLY, enabled) }
        _autoApply.value = enabled
    }

    /** Stable fingerprint identifying one backup file version (`fileName:size:modified`). */
    fun fingerprintOf(fileName: String, size: Long, modified: Long): String =
        "$fileName:$size:$modified"

    fun fingerprintOf(file: ScannedTachibk): String =
        fingerprintOf(file.name, file.size, file.modified)

    /** True if the user has already been prompted (or auto-synced) for [fingerprint]. */
    fun hasPromptedFor(fingerprint: String): Boolean = fingerprint in promptedFingerprints()

    /** The newest last. Several, as each watched folder can hold its own newest backup. */
    private fun promptedFingerprints(): List<String> =
        deviceStore.getString(KEY_LAST_PROMPTED_FINGERPRINT, null).orEmpty().split('\n').filter { it.isNotEmpty() }

    /** Records [fingerprint] so this backup version will not prompt again. */
    fun markPrompted(fingerprint: String) {
        val kept = (promptedFingerprints() - fingerprint + fingerprint).takeLast(MAX_PROMPTED_FINGERPRINTS)
        deviceStore.edit { putString(KEY_LAST_PROMPTED_FINGERPRINT, kept.joinToString("\n")) }
    }

    /**
     * Computes all strictly ahead-only chapter updates from [backup] relative to [library].
     * Never rewinds Honmani progress.
     */
    fun computeAheadOnlyDiff(
        backup: TachibkBackup,
        library: MangaLibrarySnapshot = libraryStore.state.value,
    ): TachibkDiff {
        val sourcesById = backup.sources.associate { it.sourceId to it.name }
        val findSeries = seriesFinder(library)
        val chaptersByKey = library.chapters.associateBy { it.seriesId to it.canonicalChapterKey }

        val updates = ArrayList<TachibkChapterUpdate>()
        val matchedSeriesIds = HashSet<String>()

        for (manga in backup.manga) {
            if (manga.title.isBlank()) continue
            val directId = MangaSeriesId.of(manga.title)
            val existingSeries = findSeries(manga)

            val targetSeriesId = existingSeries?.seriesId ?: directId
            val sourceName = sourcesById[manga.source]?.takeIf { it.isNotBlank() }
            val historyByUrl = manga.history.associate { it.url to it.lastRead }

            // Deduplicate chapters sharing a canonical key (e.g. multiple scanlators): keep furthest state.
            val bestByCanonicalKey = LinkedHashMap<String, Pair<TachibkChapter, Float?>>()
            for (ch in manga.chapters) {
                if (!ch.read && ch.lastPageRead <= 0) continue
                val num = resolveChapterNumber(ch)
                val canonicalKey = canonicalKeyOf(ch)
                val prev = bestByCanonicalKey[canonicalKey]?.first
                if (prev == null || isFurther(ch, prev)) {
                    bestByCanonicalKey[canonicalKey] = ch to num
                }
            }

            for ((canonicalKey, pair) in bestByCanonicalKey) {
                val (ch, num) = pair
                val existing = chaptersByKey[targetSeriesId to canonicalKey]
                val readAt = historyByUrl[ch.url]?.takeIf { it > 0L } ?: 0L
                val chapterTitle = ch.name.ifBlank { canonicalKey }

                if (existing != null) {
                    if (existing.status == MangaReadStatus.COMPLETED) {
                        // Never rewind a chapter Honmani has already completed.
                        continue
                    }
                    if (ch.read) {
                        matchedSeriesIds.add(targetSeriesId)
                        updates.add(
                            TachibkChapterUpdate(
                                seriesId = targetSeriesId,
                                seriesTitle = existingSeries?.title ?: manga.title,
                                altTitles = manga.altTitles,
                                sourceName = sourceName,
                                canonicalChapterKey = canonicalKey,
                                chapterTitle = chapterTitle,
                                chapterNumber = num ?: existing.chapterNumber,
                                volume = ch.volume ?: existing.volume,
                                kind = TachibkChangeKind.MARK_COMPLETED,
                                newStatus = MangaReadStatus.COMPLETED,
                                newLastPage = maxOf(existing.lastPage, ch.lastPageRead.coerceAtLeast(0)),
                                lastReadAt = readAt,
                            ),
                        )
                    } else if (ch.lastPageRead > existing.lastPage) {
                        matchedSeriesIds.add(targetSeriesId)
                        updates.add(
                            TachibkChapterUpdate(
                                seriesId = targetSeriesId,
                                seriesTitle = existingSeries?.title ?: manga.title,
                                altTitles = manga.altTitles,
                                sourceName = sourceName,
                                canonicalChapterKey = canonicalKey,
                                chapterTitle = chapterTitle,
                                chapterNumber = num ?: existing.chapterNumber,
                                volume = ch.volume ?: existing.volume,
                                kind = TachibkChangeKind.ADVANCE_PAGE,
                                newStatus = MangaReadStatus.IN_PROGRESS,
                                newLastPage = ch.lastPageRead,
                                lastReadAt = readAt,
                            ),
                        )
                    }
                } else {
                    if (ch.read) {
                        // Chapter Mihon already finished (and may have auto-deleted before Honmani saw it).
                        matchedSeriesIds.add(targetSeriesId)
                        updates.add(
                            TachibkChapterUpdate(
                                seriesId = targetSeriesId,
                                seriesTitle = existingSeries?.title ?: manga.title,
                                altTitles = manga.altTitles,
                                sourceName = sourceName,
                                canonicalChapterKey = canonicalKey,
                                chapterTitle = chapterTitle,
                                chapterNumber = num,
                                volume = ch.volume,
                                kind = TachibkChangeKind.ADD_COMPLETED_NOT_ON_DEVICE,
                                newStatus = MangaReadStatus.COMPLETED,
                                newLastPage = ch.lastPageRead.coerceAtLeast(0),
                                lastReadAt = readAt,
                            ),
                        )
                    } else if (existingSeries != null && ch.lastPageRead > 0) {
                        matchedSeriesIds.add(targetSeriesId)
                        updates.add(
                            TachibkChapterUpdate(
                                seriesId = targetSeriesId,
                                seriesTitle = existingSeries.title,
                                altTitles = manga.altTitles,
                                sourceName = sourceName,
                                canonicalChapterKey = canonicalKey,
                                chapterTitle = chapterTitle,
                                chapterNumber = num,
                                volume = ch.volume,
                                kind = TachibkChangeKind.ADVANCE_PAGE,
                                newStatus = MangaReadStatus.IN_PROGRESS,
                                newLastPage = ch.lastPageRead,
                                lastReadAt = readAt,
                            ),
                        )
                    }
                }
            }
        }

        return TachibkDiff(
            updates = onePerChapter(updates),
            matchedSeriesCount = matchedSeriesIds.size,
        )
    }

    /** The reader's categories in [backup], for the series this device knows. */
    internal fun categoriesOf(backup: TachibkBackup): Map<String, List<String>> {
        val names = backup.categories.filter { it.name.isNotBlank() }.associate { it.order to it.name }
        if (names.isEmpty()) return emptyMap()
        val found = LinkedHashMap<String, List<String>>()
        for (manga in backup.manga) {
            val own = manga.categories.mapNotNull(names::get)
            if (own.isEmpty() || manga.title.isBlank()) continue
            val series = libraryStore.findSeriesByTitleOrAlt(manga.title, manga.altTitles) ?: continue
            found[series.seriesId] = (found[series.seriesId].orEmpty() + own).distinct()
        }
        return found
    }

    /** The same series from two sources in one backup: the update that is further along. */
    private fun onePerChapter(updates: List<TachibkChapterUpdate>): List<TachibkChapterUpdate> =
        updates.groupBy { it.seriesId to it.canonicalChapterKey }.values.map { same ->
            same.maxWith(compareBy({ it.newStatus == MangaReadStatus.COMPLETED }, { it.newLastPage }))
        }

    /** Applies [diff] atomically to [MangaLibraryStore] and returns the count of applied chapter updates. */
    fun applyDiff(diff: TachibkDiff): Int = libraryStore.applyTachibkUpdates(diff.updates)

    /**
     * Inspects the newest `.tachibk` in [files]. Returns a [TachibkPromptCandidate] if it has not
     * yet been prompted and contains ahead-only updates while [autoApply] is `false`. If
     * [autoApply] is `true`, applies the updates silently, records the fingerprint, and returns null.
     */
    fun evaluateLatestBackup(
        files: List<ScannedTachibk>,
        openFile: (ScannedTachibk) -> InputStream?,
    ): TachibkPromptCandidate? {
        val latest = files.maxWithOrNull(
            compareBy<ScannedTachibk> { it.modified }.thenBy { it.name },
        ) ?: return null

        val fingerprint = fingerprintOf(latest)
        if (hasPromptedFor(fingerprint)) return null

        val stream = openFile(latest) ?: return null
        val backup = stream.use { TachibkParser.parse(it) }
        libraryStore.adoptCategories(categoriesOf(backup))
        val diff = computeAheadOnlyDiff(backup)
        if (diff.isEmpty) {
            markPrompted(fingerprint)
            return null
        }
        if (_autoApply.value) {
            applyDiff(diff)
            markPrompted(fingerprint)
            return null
        }
        return TachibkPromptCandidate(
            file = latest,
            fingerprint = fingerprint,
            diff = diff,
        )
    }

    private fun isFurther(candidate: TachibkChapter, current: TachibkChapter): Boolean {
        if (candidate.read && !current.read) return true
        if (!candidate.read && current.read) return false
        return candidate.lastPageRead > current.lastPageRead
    }

    companion object {
        /** The series of [library] a manga of a backup is, by its title or another of its titles. */
        internal fun seriesFinder(library: MangaLibrarySnapshot): (TachibkManga) -> MangaSeries? {
            val byId = library.series.associateBy { it.seriesId }
            val byTitle = HashMap<String, MangaSeries>(library.series.size * 2)
            for (series in library.series) {
                byTitle.putIfAbsent(MangaSeriesId.normalizeTitle(series.title), series)
                for (alt in series.altTitles) byTitle.putIfAbsent(MangaSeriesId.normalizeTitle(alt), series)
            }
            return { manga ->
                if (manga.title.isBlank()) {
                    null
                } else {
                    byId[MangaSeriesId.of(manga.title)]
                        ?: byTitle[MangaSeriesId.normalizeTitle(manga.title)]
                        ?: manga.altTitles.firstNotNullOfOrNull { byTitle[MangaSeriesId.normalizeTitle(it)] }
                }
            }
        }

        internal fun canonicalKeyOf(chapter: TachibkChapter): String =
            MangaChapterKeys.canonicalKey(chapter.name.ifBlank { chapter.url }, resolveChapterNumber(chapter))

        private fun resolveChapterNumber(ch: TachibkChapter): Float? {
            if (ch.chapterNumber.isFinite() && ch.chapterNumber >= 0f) {
                return ch.chapterNumber
            }
            return MangaChapterKeys.parseChapterNumber(ch.name, ch.number)
        }

        const val KEY_AUTO_APPLY = "mihon_tachibk_auto_apply"
        private const val MAX_PROMPTED_FINGERPRINTS = 20
        const val KEY_LAST_PROMPTED_FINGERPRINT = "mihon_tachibk_last_prompted_fingerprint"
    }
}
