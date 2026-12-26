package app.honmani.reader.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.library.HighlightOfTheDay
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.progress_highlight
import app.honmani.reader.sharedui.resources.review_open_in_book
import app.honmani.reader.ui.reader.QuoteCard
import app.honmani.reader.ui.reader.rememberClothLook
import org.jetbrains.compose.resources.stringResource

/** One of the reader's own highlights each day, set like a page; a tap opens the book there. Nothing without highlights. */
@Composable
internal fun HighlightCard(onOpenPlace: (bookId: Long, position: Long) -> Unit) {
    val container = LocalHonmaniContainer.current
    val shown by produceState<Pair<HighlightEntity, BookEntity>?>(null, container) {
        container.highlightDao.observeInLibrary().collect { all ->
            val today = container.dayClock.today()
            val picked = HighlightOfTheDay.pick(all, today, recent = container.dayClock.start(today.minusDays(FRESH_DAYS)))
            value = picked?.let { highlight -> container.bookDao.findByHash(highlight.contentHash)?.let { highlight to it } }
        }
    }
    val (highlight, book) = shown ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.progress_highlight),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
        )
        Box(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.review_open_in_book)) { onOpenPlace(book.id, highlight.start) },
        ) {
            QuoteCard(highlight.text, book.title, rememberClothLook(book), ratio = RATIO, signed = false)
        }
    }
}

/** A highlight of the last days is still remembered. */
private const val FRESH_DAYS = 3L
private const val RATIO = 1.45f
