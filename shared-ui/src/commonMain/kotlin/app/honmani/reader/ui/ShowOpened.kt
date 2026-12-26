package app.honmani.reader.ui

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import app.honmani.reader.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Scrolls [list] so that the row [opened] (its key) shows its whole content: opened at the foot of the screen, what
 * came out of it was below the edge. It follows the row for a moment, as pictures and sentences arrive after the tap.
 */
@Composable
fun ShowOpened(list: LazyListState, opened: Any?) {
    val motion = LocalMotionEnabled.current
    // One that was open before (coming back to the page) stays where the reader left it.
    val before = remember { opened }
    LaunchedEffect(opened) {
        if (opened == null || opened == before) return@LaunchedEffect
        withTimeoutOrNull(FOLLOW_MS) {
            snapshotFlow { list.layoutInfo }
                .map { info -> info.visibleItemsInfo.find { it.key == opened }?.size }
                .distinctUntilChanged()
                .collectLatest {
                    val info = list.layoutInfo
                    val row = info.visibleItemsInfo.find { it.key == opened } ?: return@collectLatest
                    val by = scrollToShow(row.offset, row.size, info.viewportStartOffset, info.viewportEndOffset - info.afterContentPadding)
                    if (by != 0) if (motion) list.animateScrollBy(by.toFloat()) else list.scrollBy(by.toFloat())
                }
        }
    }
}

/** How far to scroll until a row at [offset] with [size] is between [start] and [end]; its head counts most if it is too long. */
internal fun scrollToShow(offset: Int, size: Int, start: Int, end: Int): Int = when {
    offset < start -> offset - start
    offset + size > end -> minOf(offset + size - end, offset - start)
    else -> 0
}

private const val FOLLOW_MS = 1_200L
