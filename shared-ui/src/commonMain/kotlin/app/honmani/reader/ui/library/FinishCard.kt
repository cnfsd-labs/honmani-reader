package app.honmani.reader.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.finish_card_lookups
import app.honmani.reader.sharedui.resources.finish_card_next
import app.honmani.reader.sharedui.resources.finish_card_open
import app.honmani.reader.sharedui.resources.finish_card_stuck
import app.honmani.reader.sharedui.resources.finish_card_time
import app.honmani.reader.sharedui.resources.finish_card_title
import app.honmani.reader.sharedui.resources.finish_card_words
import app.honmani.reader.sharedui.resources.summary_share
import app.honmani.reader.ui.progress.SEAL_PAPER
import app.honmani.reader.ui.progress.SealStamp
import app.honmani.reader.ui.rememberSharePicture
import app.honmani.reader.ui.sharedPicture
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.CelebrationDialog
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionBounce
import app.honmani.reader.ui.theme.rememberHaptics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The end card of a book that just became finished, by reaching its end in the reader or by
 * "Mark as finished" ([marked]: closing the card offers Undo, back to [previousFinishedAt]).
 */
data class FinishCard(
    val bookId: Long,
    val title: String,
    val next: LibraryBook?,
    val marked: Boolean,
    val previousFinishedAt: Long? = null,
    /** The finished book, for its cover. */
    val book: LibraryBook? = null,
)

/** What the end card tells about the book: time read, lookups made and words saved in it. */
data class FinishFacts(val seconds: Long = 0, val lookups: Int = 0, val words: Int = 0, val stuck: List<String> = emptyList())

object NextBook {
    /**
     * The book to suggest after [finishedId]: of the shown, unfinished books, the best fit for
     * the reader's [skill] (as [LibrarySort.BEST_FIT]) when some are graded and the skill is
     * known; else the most recently opened one being read; else the most recent one. [books] are
     * in the library's recent order (last opened, then last added).
     */
    fun choose(books: List<LibraryBook>, finishedId: Long, skill: Int?, difficulty: (LibraryBook) -> Int?): LibraryBook? {
        val candidates = books.filter { it.id != finishedId && !it.hidden && it.status != ReadingStatus.FINISHED }
        if (skill != null && candidates.any { difficulty(it) != null }) {
            return LibrarySort.BEST_FIT.apply(candidates, skill, difficulty).first()
        }
        return candidates.firstOrNull { it.status == ReadingStatus.READING } ?: candidates.firstOrNull()
    }
}

/** The finished book's cover amid petals, what reading it took, and the next book one tap away. */
@Composable
fun FinishCardDialog(card: FinishCard, facts: FinishFacts, onOpenNext: () -> Unit, onClose: () -> Unit) {
    // The cover pops in with a little bounce (it is simply there when animations are off).
    var arrived by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    // Once, with the petals; not again when the screen is rotated.
    var felt by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        arrived = true
        if (!felt) haptics.perform(Haptic.Confirm)
        felt = true
    }
    val pop by animateFloatAsState(if (arrived) 1f else 0.6f, motionBounce(), label = "finished cover")
    val picture = rememberSharePicture()
    CelebrationDialog(onDismiss = onClose) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        ) {
            // What "Share" sends; the paddings give the picture its margins.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .sharedPicture(picture, ground = MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 12.dp),
            ) {
                Box(
                    modifier = Modifier.width(116.dp).graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                    },
                ) {
                    card.book?.let { Cover(it, elevation = 6.dp) }
                    // 読了, "read to the end": stamped on the cover once that has settled.
                    SealStamp(
                        columns = listOf("読了"),
                        round = true,
                        seed = card.bookId.toInt(),
                        fresh = true,
                        paper = SEAL_PAPER.takeIf { card.book != null },
                        delayMillis = 350,
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .then(if (card.book == null) Modifier.align(Alignment.Center) else Modifier.align(Alignment.BottomEnd).offset(24.dp, 18.dp))
                            .size(54.dp),
                    )
                }
                Text(
                    stringResource(Res.string.finish_card_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 24.dp).semantics { heading() },
                )
                Text(
                    card.title,
                    style = MaterialTheme.typography.titleMedium.ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val shown = listOf(
                    duration(facts.seconds) to stringResource(Res.string.finish_card_time),
                    number(facts.lookups.toLong()) to pluralStringResource(Res.plurals.finish_card_lookups, facts.lookups),
                    number(facts.words.toLong()) to pluralStringResource(Res.plurals.finish_card_words, facts.words),
                )
                if (LocalDensity.current.fontScale > 1.4f) {
                    // Large letters have no room side by side.
                    Spacer(Modifier.height(12.dp))
                    for ((value, label) in shown) Fact(value, label, Modifier.padding(top = 8.dp))
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 20.dp).fillMaxWidth().height(IntrinsicSize.Min),
                    ) {
                        shown.forEachIndexed { index, (value, label) ->
                            // "12 h 21 min" is the longest.
                            Fact(value, label, Modifier.weight(if (index == 0) 1.35f else 1f).fillMaxHeight())
                        }
                    }
                }
                if (facts.stuck.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.finish_card_stuck),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Text(
                        facts.stuck.joinToString("　"),
                        style = MaterialTheme.typography.titleMedium.ja(),
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            card.next?.let { NextBookRow(it, onOpenNext) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = { picture.share("book") }) { Text(stringResource(Res.string.summary_share)) }
                Button(onClick = onClose) { Text(stringResource(Res.string.action_close)) }
            }
        }
    }
}

@Composable
private fun Fact(value: String, label: String, modifier: Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The suggested next book; the whole row opens it. */
@Composable
private fun NextBookRow(next: LibraryBook, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Box(Modifier.width(36.dp)) { Cover(next, corner = 4.dp) }
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.finish_card_next), style = MaterialTheme.typography.labelMedium)
                BookTitle(next.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(Res.string.finish_card_open))
        }
    }
}
