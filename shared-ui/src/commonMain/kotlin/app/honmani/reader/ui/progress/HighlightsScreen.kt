package app.honmani.reader.ui.progress

import app.honmani.reader.ui.reader.HighlightNote
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.highlights_title
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.reader.HIGHLIGHT_NAMES
import app.honmani.reader.ui.reader.HIGHLIGHT_SWATCHES
import app.honmani.reader.ui.reader.QuoteCard
import app.honmani.reader.ui.reader.QuoteDialog
import app.honmani.reader.ui.reader.rememberClothLook
import org.jetbrains.compose.resources.stringResource

/** A highlight with the book it is in. */
internal data class Clipping(val highlight: HighlightEntity, val book: BookEntity) {
    /** Its page is the taller the more there is to read. */
    val ratio: Float get() = if (highlight.text.length <= SHORT) 1f else if (highlight.text.length <= MEDIUM) 0.84f else 0.68f

    /** What fits a small page; the whole passage is one tap away. */
    val excerpt: String get() = highlight.text.trim().let { if (it.length <= LONGEST) it else it.take(LONGEST).trimEnd() + "…" }

    companion object {
        private const val SHORT = 18
        private const val MEDIUM = 40
        private const val LONGEST = 64

        /** [highlights], the newest first, with their books from [book]; those without a book or text are left out. */
        suspend fun of(highlights: List<HighlightEntity>, book: suspend (contentHash: String) -> BookEntity?): List<Clipping> {
            val books = highlights.map { it.contentHash }.distinct().associateWith { book(it) }
            return highlights.filter { it.text.isNotBlank() }.sortedByDescending { it.createdAt }
                .mapNotNull { highlight -> books[highlight.contentHash]?.let { Clipping(highlight, it) } }
        }
    }
}

/** Every highlight of every book as a wall of small pages, each in its book's colour; a tap opens the whole passage. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HighlightsDialog(all: List<Clipping>, onOpen: (Clipping) -> Unit, onDismiss: () -> Unit) {
    var color by rememberSaveable { mutableStateOf<Int?>(null) }
    val counts = remember(all) { all.groupingBy { it.highlight.color.coerceIn(HIGHLIGHT_SWATCHES.indices) }.eachCount().toSortedMap() }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    openId?.let { id -> all.find { it.highlight.id == id } }?.let { clipping ->
        QuoteDialog(clipping.highlight.text, clipping.book, onOpenInBook = { onOpen(clipping) }, note = clipping.highlight.note, onDismiss = { openId = null })
    }
    val shown = remember(all, color) { all.filter { color == null || it.highlight.color == color } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                HonmaniTopAppBar(title = stringResource(Res.string.highlights_title), onBack = onDismiss, backDescription = stringResource(Res.string.action_back))
            },
        ) { padding ->
            Column(Modifier.padding(padding)) {
                // A colour is the reader's own order: "quotes", "grammar", …
                if (counts.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                        for ((index, count) in counts) {
                            val name = stringResource(HIGHLIGHT_NAMES[index])
                            FilterChip(
                                selected = color == index,
                                onClick = { color = if (color == index) null else index },
                                label = { Text(count.toString()) },
                                leadingIcon = { Box(Modifier.size(14.dp).background(HIGHLIGHT_SWATCHES[index], CircleShape)) },
                                modifier = Modifier.semantics { contentDescription = "$name, $count" },
                            )
                        }
                    }
                }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(if (LocalLayoutMode.current == LayoutMode.Expanded) 220.dp else 156.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(shown, key = { it.highlight.id }) { clipping ->
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) { openId = clipping.highlight.id },
                        ) {
                            QuoteCard(clipping.excerpt, clipping.book.title, rememberClothLook(clipping.book), ratio = clipping.ratio, signed = false, small = true, ribbon = if (counts.size > 1) HIGHLIGHT_SWATCHES[clipping.highlight.color.coerceIn(HIGHLIGHT_SWATCHES.indices)] else null)
                            if (clipping.highlight.note.isNotBlank()) HighlightNote(clipping.highlight.note, Modifier.padding(8.dp), maxLines = 3)
                        }
                    }
                }
            }
        }
    }
}
