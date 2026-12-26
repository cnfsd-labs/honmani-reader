package app.honmani.reader.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.HighlightOfTheDay
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.highlights_all
import app.honmani.reader.sharedui.resources.progress_highlight
import app.honmani.reader.sharedui.resources.review_open_in_book
import app.honmani.reader.ui.reader.QuoteCard
import app.honmani.reader.ui.reader.rememberClothLook
import org.jetbrains.compose.resources.stringResource

/** One of the reader's own highlights each day, set like a page; a tap opens the book there. Nothing without highlights. */
@Composable
internal fun HighlightCard(onOpenPlace: (bookId: Long, position: Long) -> Unit) {
    val container = LocalHonmaniContainer.current
    val all by produceState<List<Clipping>>(emptyList(), container) {
        container.highlightDao.observeInLibrary().collect { rows -> value = Clipping.of(rows) { container.bookDao.findByHash(it) } }
    }
    val today = container.dayClock.today()
    val (highlight, book) = remember(all, today) {
        val picked = HighlightOfTheDay.pick(all.map { it.highlight }, today, recent = container.dayClock.start(today.minusDays(FRESH_DAYS)))
        all.find { it.highlight == picked }
    } ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) {
        HighlightsDialog(
            all,
            onOpen = {
                open = false
                onOpenPlace(it.book.id, it.highlight.start)
            },
            onDismiss = { open = false },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.widthIn(max = 640.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.progress_highlight),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
            )
            if (all.size > 1) TextButton(onClick = { open = true }) { Text(stringResource(Res.string.highlights_all, all.size)) }
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.review_open_in_book)) { onOpenPlace(book.id, highlight.start) },
        ) {
            QuoteCard(highlight.text, book.title, rememberClothLook(book), ratio = maxOf(RATIO, maxWidth / HIGHEST), signed = false)
        }
    }
}

/** A highlight of the last days is still remembered. */
private const val FRESH_DAYS = 3L
private const val RATIO = 1.7f

/** On a wide card the page grows no higher, and its letters no larger. */
private val HIGHEST = 250.dp
