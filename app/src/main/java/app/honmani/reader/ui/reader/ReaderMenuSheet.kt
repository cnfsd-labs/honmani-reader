package app.honmani.reader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.audiobook_menu_paired_short
import app.honmani.reader.sharedui.resources.book_time_left
import app.honmani.reader.sharedui.resources.ic_audiobook
import app.honmani.reader.sharedui.resources.ic_bookmark
import app.honmani.reader.sharedui.resources.ic_bookmark_add
import app.honmani.reader.sharedui.resources.ic_bookmark_remove
import app.honmani.reader.sharedui.resources.ic_highlight
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.ic_pronunciations
import app.honmani.reader.sharedui.resources.ic_tune
import app.honmani.reader.sharedui.resources.ic_visible
import app.honmani.reader.sharedui.resources.reader_menu_add_bookmark
import app.honmani.reader.sharedui.resources.reader_menu_audiobook
import app.honmani.reader.sharedui.resources.reader_menu_bookmarks
import app.honmani.reader.sharedui.resources.reader_menu_close_book
import app.honmani.reader.sharedui.resources.reader_menu_contents
import app.honmani.reader.sharedui.resources.reader_menu_highlights
import app.honmani.reader.sharedui.resources.reader_menu_progress
import app.honmani.reader.sharedui.resources.reader_menu_progress_details
import app.honmani.reader.sharedui.resources.reader_menu_pronunciations
import app.honmani.reader.sharedui.resources.reader_menu_pronunciations_count
import app.honmani.reader.sharedui.resources.reader_menu_read_aloud
import app.honmani.reader.sharedui.resources.reader_menu_remove_bookmark
import app.honmani.reader.sharedui.resources.reader_menu_search
import app.honmani.reader.sharedui.resources.reader_menu_settings
import app.honmani.reader.sharedui.resources.reader_menu_slider
import app.honmani.reader.sharedui.resources.reader_menu_slider_label
import app.honmani.reader.sharedui.resources.reader_menu_sync_failed
import app.honmani.reader.sharedui.resources.session_open
import app.honmani.reader.sharedui.resources.session_stats_characters
import app.honmani.reader.sharedui.resources.session_stats_lookups
import app.honmani.reader.sharedui.resources.session_stats_seconds
import app.honmani.reader.sharedui.resources.session_stats_speed
import app.honmani.reader.sharedui.resources.session_stats_title
import app.honmani.reader.sharedui.resources.sync_now
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import java.text.NumberFormat
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The reader's bottom menu, opened by a tap on the footer of the page or a long swipe up anywhere on it (`reader-menu.js`): the
 * table of contents, the search in the book, Honmani's reader settings, the words of this session, leaving the book and
 * the progress counter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderMenuSheet(
    showProgress: Boolean,
    /** Why the last progress sync for this book failed ("server unreachable"); null when it did not. */
    syncFailure: String? = null,
    /** "Sync now" next to [syncFailure]. */
    onSyncNow: () -> Unit = {},
    /** The reading position and the book's length in characters; null while the book is read for the slider. */
    place: MenuPlace? = null,
    /** Live stats for this reading session in the open book; null when unavailable. */
    session: MenuSessionStats? = null,
    /** The text at a place in the book (see [BookPlace.preview]), shown under the slider; null while the book is read. */
    textAt: ((Long) -> String?)? = null,
    /** The slider was let go at this many characters. */
    onJump: (Long) -> Unit = {},
    /** The name of the bookmark on this page, if it has one: the menu offers to remove it instead of adding one. */
    bookmarkHere: String? = null,
    onAddBookmark: () -> Unit = {},
    onRemoveBookmark: () -> Unit = {},
    onBookmarks: () -> Unit = {},
    onHighlights: () -> Unit = {},
    onContents: () -> Unit,
    onSearch: () -> Unit,
    onReadAloud: () -> Unit = {},
    /** How many Read aloud replacements this book has. */
    pronunciationCount: Int = 0,
    onPronunciations: () -> Unit = {},
    /** Whether this book has an audiobook (audio and subtitles) chosen. */
    audiobookPaired: Boolean = false,
    onAudiobook: () -> Unit = {},
    onSettings: () -> Unit,
    onSessionWords: () -> Unit,
    onCloseBook: () -> Unit,
    onSetShowProgress: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    PullDownSheet(onDismiss = onDismiss) {
        val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        Column(modifier = Modifier.navigationBarsPadding().verticalScroll(rememberScrollState(), overscrollEffect = null).padding(bottom = 8.dp)) {
            syncFailure?.let {
                Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.reader_menu_sync_failed, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                    )
                    TextButton(onClick = onSyncNow) { Text(stringResource(Res.string.sync_now)) }
                }
            }
            PlaceSlider(place, textAt, onJump)
            session?.let { SessionStatsCard(it, onClick = if (it.lookups > 0) onSessionWords else null) }
            val bookmarkColors = if (place != null) {
                colors
            } else {
                ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
                    leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_ALPHA),
                )
            }
            if (bookmarkHere != null) {
                ListItem(
                    leadingContent = { Icon(painterResource(Res.drawable.ic_bookmark_remove), contentDescription = null) },
                    headlineContent = { Text(stringResource(Res.string.reader_menu_remove_bookmark)) },
                    supportingContent = {
                        Text(bookmarkHere, style = LocalTextStyle.current.ja(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    colors = colors,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onRemoveBookmark),
                )
            } else {
                ListItem(
                    leadingContent = { Icon(painterResource(Res.drawable.ic_bookmark_add), contentDescription = null) },
                    headlineContent = { Text(stringResource(Res.string.reader_menu_add_bookmark)) },
                    colors = bookmarkColors,
                    modifier = Modifier.clickable(enabled = place != null, role = Role.Button, onClick = onAddBookmark),
                )
            }
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_bookmark), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_bookmarks)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onBookmarks),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_highlight), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_highlights)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onHighlights),
            )
            HorizontalDivider()
            ListItem(
                leadingContent = { Icon(Icons.Filled.Menu, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_contents)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onContents),
            )
            ListItem(
                leadingContent = { Icon(Icons.Filled.Search, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_search)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onSearch),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_listen), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_read_aloud)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onReadAloud),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_pronunciations), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_pronunciations)) },
                supportingContent = if (pronunciationCount > 0) {
                    { Text(pluralStringResource(Res.plurals.reader_menu_pronunciations_count, pronunciationCount, pronunciationCount)) }
                } else {
                    null
                },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onPronunciations),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_audiobook), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_audiobook)) },
                supportingContent = if (audiobookPaired) {
                    { Text(stringResource(Res.string.audiobook_menu_paired_short)) }
                } else {
                    null
                },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onAudiobook),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_tune), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_settings)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onSettings),
            )
            ListItem(
                leadingContent = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.session_open)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onSessionWords),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_visible), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_progress)) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoAction(
                            title = stringResource(Res.string.reader_menu_progress),
                            text = stringResource(Res.string.reader_menu_progress_details),
                        )
                        Switch(checked = showProgress, onCheckedChange = null)
                    }
                },
                colors = colors,
                modifier = Modifier.toggleable(value = showProgress, role = Role.Switch, onValueChange = onSetShowProgress),
            )
            HorizontalDivider()
            ListItem(
                leadingContent = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_close_book)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onCloseBook),
            )
        }
    }
}

/**
 * Where the reader is and how long the book is, in ttu's characters; [charactersPerHour] is the
 * reader's speed from the statistics (null without enough reading), for the time left.
 */
data class MenuPlace(val characters: Long, val total: Int, val charactersPerHour: Long? = null)

/** Live totals for the current reading session, shown in a compact strip at the top of the reader menu. */
data class MenuSessionStats(
    val seconds: Long,
    val characters: Long,
    val charactersPerHour: Long?,
    val lookups: Int,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionStatsCard(stats: MenuSessionStats, onClick: (() -> Unit)?) {
    val eInk = LocalEInk.current
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val timeText = if (stats.seconds in 1 until 60) {
        stringResource(Res.string.session_stats_seconds, stats.seconds.toInt())
    } else {
        duration(stats.seconds)
    }
    val charsText = stringResource(Res.string.session_stats_characters, numbers.format(stats.characters))
    val speedText = stats.charactersPerHour?.let { stringResource(Res.string.session_stats_speed, numbers.format(it)) }
    val lookupsText = pluralStringResource(Res.plurals.session_stats_lookups, stats.lookups, numbers.format(stats.lookups))
    val items = buildList {
        add(timeText)
        add(charsText)
        if (speedText != null) add(speedText)
        add(lookupsText)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (eInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = stringResource(Res.string.session_stats_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.forEachIndexed { index, part ->
                    Text(
                        text = if (index == 0) part else "·  $part",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** " · About 2 h 5 min left" at the reader's speed for [left] characters; empty without a speed or at the end. */
@Composable
private fun timeLeft(place: MenuPlace, left: Long): String {
    val speed = place.charactersPerHour?.takeIf { it > 0 } ?: return ""
    if (left <= 0) return ""
    return " · " + stringResource(Res.string.book_time_left, duration((left * 3_600 / speed).coerceAtLeast(60)))
}

/**
 * A slider over the whole book with its label and the text at its place ([textAt]), which
 * follows the thumb while it is dragged; letting go jumps there.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PlaceSlider(place: MenuPlace?, textAt: ((Long) -> String?)?, onJump: (Long) -> Unit) {
    val total = place?.total ?: 0
    var dragging by remember { mutableStateOf(false) }
    // The slider's own state holds the position: with onValueChange set, the slider leaves updating it to us.
    val slider = remember { SliderState(place?.let { BookPlace.fraction(it.characters, it.total) } ?: 0f) }
    LaunchedEffect(place) {
        if (!dragging) slider.value = place?.let { BookPlace.fraction(it.characters, it.total) } ?: 0f
    }
    val fraction = slider.value
    val characters = BookPlace.charactersAt(fraction, total)
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val label = stringResource(Res.string.reader_menu_slider)
    val preview = remember(textAt, characters, place == null) { if (place == null) null else textAt?.invoke(characters) }
    val haptics = rememberHaptics()
    val placeLabel = if (place == null) label else stringResource(
        Res.string.reader_menu_slider_label,
        BookPlace.percent(characters, total.toLong()),
        numbers.format(characters),
        numbers.format(total),
    ) + timeLeft(place, total - characters)
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(placeLabel, style = MaterialTheme.typography.bodyMedium)
        // Always one line high, so the menu doesn't move when the book's text arrives.
        Text(
            preview.orEmpty(),
            style = MaterialTheme.typography.bodyMedium.ja(),
            color = if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            minLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Slider(
            state = slider,
            onValueChange = { next ->
                val prevPct = BookPlace.percent(BookPlace.charactersAt(slider.value, total), total.toLong())
                val nextPct = BookPlace.percent(BookPlace.charactersAt(next, total), total.toLong())
                if (nextPct != prevPct) haptics.perform(Haptic.Tick)
                dragging = true
                slider.value = next
            },
            onValueChangeFinished = {
                dragging = false
                onJump(BookPlace.charactersAt(slider.value, total))
            },
            enabled = place != null && total > 0,
            // No dot at the end of the track.
            track = { state -> SliderDefaults.Track(sliderState = state, enabled = place != null && total > 0, drawStopIndicator = null) },
            // TalkBack says where the slider is and the text there, as the lines above show it.
            modifier = Modifier.semantics {
                contentDescription = label
                if (place != null) stateDescription = listOfNotNull(placeLabel, preview).joinToString("\n")
            },
        )
    }
}

private const val DISABLED_ALPHA = 0.38f
