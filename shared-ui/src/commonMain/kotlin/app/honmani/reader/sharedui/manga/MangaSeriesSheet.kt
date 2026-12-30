package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.manga.MangaGrader
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaSeriesStatus
import app.honmani.reader.data.manga.MangaShelfEntry
import app.honmani.reader.data.readBytesAtMost
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.book_difficulty
import app.honmani.reader.sharedui.resources.book_start_reading
import app.honmani.reader.sharedui.resources.library_continue_reading
import app.honmani.reader.sharedui.resources.manga_chapters
import app.honmani.reader.sharedui.resources.manga_chapters_on_device
import app.honmani.reader.sharedui.resources.manga_chapters_read
import app.honmani.reader.sharedui.resources.manga_cover_choose
import app.honmani.reader.sharedui.resources.manga_cover_failed
import app.honmani.reader.sharedui.resources.manga_cover_reset
import app.honmani.reader.sharedui.resources.manga_difficulty_none
import app.honmani.reader.sharedui.resources.manga_difficulty_pages
import app.honmani.reader.sharedui.resources.manga_hide
import app.honmani.reader.sharedui.resources.manga_page_of
import app.honmani.reader.sharedui.resources.manga_select_multiple
import app.honmani.reader.sharedui.resources.manga_unhide
import app.honmani.reader.sharedui.resources.stats_book_time
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.difficultyBand
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.theme.ja
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Everything about one series, from a long press on its cover, as a book has it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaSeriesSheet(
    entry: MangaShelfEntry,
    /** All the reader's categories. */
    categories: List<String>,
    grade: StoredDifficulty?,
    dataDir: File,
    /** Opens the chapter to go on with; null if there is none on the device. */
    onContinue: (() -> Unit)?,
    onChapters: () -> Unit,
    /** Starts selecting several, with this one. */
    onSelect: () -> Unit,
    /** Takes it off the shelf, or puts it back. */
    onHide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val store = container.mangaLibraryStore
    val scope = rememberCoroutineScope()
    val series = entry.series
    val days by remember(series.seriesId) { container.readingDao.observeBook(MangaLibraryStore.mangaStatsBookId(series.seriesId)) }
        .collectAsStateWithLifecycle(emptyList())
    var coverFailed by remember(series.seriesId) { mutableStateOf(false) }
    val replacedCover = series.coverThumbPath?.let { MangaLibraryStore.isChosenCover(it) || MangaLibraryStore.isOnlineCover(it) } == true

    fun chooseCover() {
        scope.launch {
            val picked = actions.pickBookFile(listOf("jpg", "jpeg", "png", "webp")) ?: return@launch
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    (picked.openStream() ?: picked.localFile?.inputStream())?.use { it.readBytesAtMost(MangaArchive.MAX_PAGE_BYTES) }
                }.getOrNull()?.let { writeChosenCover(dataDir, series.seriesId, it) }?.also { store.setCover(series.seriesId, it) }
            }
            coverFailed = path == null
        }
    }

    fun resetCover() {
        scope.launch(Dispatchers.IO) {
            store.resetCover(series.seriesId)
            deleteReplacedCovers(dataDir, series.seriesId)
        }
    }

    PullDownSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(modifier = Modifier.width(112.dp)) { MangaCover(series, dataDir, shadow = true) }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(series.title, style = MaterialTheme.typography.titleLarge.ja(), maxLines = 4, overflow = TextOverflow.Ellipsis)
                    series.sourceName?.takeIf { it.isNotBlank() }?.let { Fact(it) }
                    val begun = entry.begun
                    Fact(
                        if (begun != null) {
                            stringResource(Res.string.manga_page_of, begun.lastPage + 1, begun.pageCount)
                        } else {
                            stringResource(Res.string.manga_chapters_read, entry.read, entry.known)
                        },
                    )
                    ProgressBar(progress = { entry.progress }, modifier = Modifier.fillMaxWidth())
                    Fact(stringResource(Res.string.manga_chapters_on_device, entry.downloaded))
                    val seconds = days.sumOf { it.seconds }
                    if (seconds > 0) Fact(stringResource(Res.string.stats_book_time) + ": " + duration(seconds))
                }
            }
            if (onContinue != null) {
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text(
                        text = stringResource(if (entry.status == MangaSeriesStatus.NOT_STARTED) Res.string.book_start_reading else Res.string.library_continue_reading),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            OutlinedButton(onClick = onChapters, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.manga_chapters)) }
            CategoryChooser(categories, series.categories.orEmpty()) { chosen ->
                container.applicationScope.launch(Dispatchers.IO) { store.setCategories(series.seriesId, chosen) }
            }
            val score = grade?.difficulty?.score?.takeIf { it > 0 }
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (grade != null && score != null) {
                        val pages = MangaGrader.pagesOf(grade)
                        Text(stringResource(Res.string.book_difficulty, score), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(difficultyBand(score), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ProgressBar(progress = { score / 100f }, modifier = Modifier.fillMaxWidth())
                        Fact(pluralStringResource(Res.plurals.manga_difficulty_pages, pages, pages))
                    } else {
                        Fact(stringResource(Res.string.manga_difficulty_none))
                    }
                }
            }
            Column {
                TextButton(onClick = onSelect) { Text(stringResource(Res.string.manga_select_multiple)) }
                if (entry.onDevice) {
                    TextButton(onClick = onHide) { Text(stringResource(if (series.hidden) Res.string.manga_unhide else Res.string.manga_hide)) }
                }
                TextButton(onClick = ::chooseCover) { Text(stringResource(Res.string.manga_cover_choose)) }
                if (replacedCover) TextButton(onClick = ::resetCover) { Text(stringResource(Res.string.manga_cover_reset)) }
                if (coverFailed) Text(stringResource(Res.string.manga_cover_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Fact(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
