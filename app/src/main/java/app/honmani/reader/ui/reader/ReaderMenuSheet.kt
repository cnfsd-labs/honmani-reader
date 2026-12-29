package app.honmani.reader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.audiobook_menu_paired_short
import app.honmani.reader.sharedui.resources.book_time_left
import app.honmani.reader.sharedui.resources.ic_ambience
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
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.sharedui.resources.reader_menu_audiobook
import app.honmani.reader.sharedui.resources.reader_menu_book_left
import app.honmani.reader.sharedui.resources.reader_menu_bookmarks
import app.honmani.reader.sharedui.resources.reader_menu_chapter_left
import app.honmani.reader.sharedui.resources.reader_menu_close_book
import app.honmani.reader.sharedui.resources.reader_menu_contents
import app.honmani.reader.sharedui.resources.reader_menu_highlights
import app.honmani.reader.sharedui.resources.reader_menu_progress
import app.honmani.reader.sharedui.resources.reader_menu_progress_details
import app.honmani.reader.sharedui.resources.reader_menu_pronunciations
import app.honmani.reader.sharedui.resources.reader_menu_pronunciations_count
import app.honmani.reader.sharedui.resources.reader_menu_read_aloud
import app.honmani.reader.sharedui.resources.reader_menu_remove_bookmark
import app.honmani.reader.sharedui.resources.reader_menu_search_short
import app.honmani.reader.sharedui.resources.reader_menu_settings
import app.honmani.reader.sharedui.resources.reader_menu_slider
import app.honmani.reader.sharedui.resources.reader_menu_slider_label
import app.honmani.reader.sharedui.resources.reader_menu_sync_failed
import app.honmani.reader.sharedui.resources.reader_menu_way_back
import app.honmani.reader.sharedui.resources.session_open
import app.honmani.reader.sharedui.resources.session_stats_characters
import app.honmani.reader.sharedui.resources.session_stats_lookups
import app.honmani.reader.sharedui.resources.session_stats_seconds
import app.honmani.reader.sharedui.resources.session_stats_speed
import app.honmani.reader.sharedui.resources.session_stats_title
import app.honmani.reader.sharedui.resources.settings_ambience
import app.honmani.reader.sharedui.resources.sync_now
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.settings.AmbienceDialog
import app.honmani.reader.ui.settings.label
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import java.text.NumberFormat
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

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
    /** Where the reader was before the last jump, in percent, until they have read on; null: no way back to offer. */
    wayBackPercent: Int? = null,
    onWayBack: () -> Unit = {},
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
    var choosingAmbience by rememberSaveable { mutableStateOf(false) }
    if (choosingAmbience) AmbienceDialog(onDismiss = { choosingAmbience = false })
    PullDownSheet(onDismiss = onDismiss, maxFraction = MENU_HEIGHT_FRACTION) {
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
            if (wayBackPercent != null) {
                TextButton(onClick = onWayBack, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(Res.string.reader_menu_way_back, wayBackPercent))
                }
            }
            session?.let { SessionStatsCard(it, onClick = if (it.lookups > 0) onSessionWords else null) }
            // What is wanted most often, within one reach of the thumb; the list below holds the rest.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(IntrinsicSize.Max),
            ) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                MenuTile(Icons.Filled.Menu, Res.string.reader_menu_contents, onContents, tile)
                MenuTile(Icons.Filled.Search, Res.string.reader_menu_search_short, onSearch, tile)
                if (bookmarkHere != null) {
                    MenuTile(vectorResource(Res.drawable.ic_bookmark_remove), Res.string.reader_menu_remove_bookmark, onRemoveBookmark, tile)
                } else {
                    MenuTile(vectorResource(Res.drawable.ic_bookmark_add), Res.string.reader_menu_add_bookmark, onAddBookmark, tile, enabled = place != null)
                }
                MenuTile(vectorResource(Res.drawable.ic_listen), Res.string.reader_menu_read_aloud, onReadAloud, tile)
            }
            ListItem(
                leadingContent = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_close_book)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onCloseBook),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_tune), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.reader_menu_settings)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onSettings),
            )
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
            ListItem(
                leadingContent = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.session_open)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onSessionWords),
            )
            HorizontalDivider()
            val ambience by LocalHonmaniContainer.current.ambienceSettings.scene.collectAsStateWithLifecycle()
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_ambience), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.settings_ambience)) },
                supportingContent = { Text(stringResource(ambience.label)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button) { choosingAmbience = true },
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
        }
    }
}

/** One of the menu's quick actions: an icon over its name. */
@Composable
private fun MenuTile(icon: ImageVector, label: StringResource, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true) {
    val eInk = LocalEInk.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (eInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            // The icons stand on one line, also beside a label of two lines.
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp).alpha(if (enabled) 1f else DISABLED_ALPHA),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Where the reader is and how long the book is, in ttu's characters; [charactersPerHour] is the
 * reader's speed from the statistics (null without enough reading), for the time left.
 */
data class MenuPlace(
    val characters: Long,
    val total: Int,
    val charactersPerHour: Long? = null,
    /** Where the chapters begin ([app.honmani.reader.data.library.BookText.chapters]). */
    val chapters: List<Int> = listOf(0),
) {
    /** The characters from [here] to the end of its chapter; null for a book that is one chapter. */
    fun leftInChapter(here: Long): Long? =
        if (chapters.size < 2) null else (chapters.firstOrNull { it > here }?.toLong() ?: total.toLong()) - here
}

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

/** "2 h 5 min" at the reader's speed for [left] characters; null without a speed or at the end. */
@Composable
private fun timeFor(place: MenuPlace, left: Long): String? {
    val speed = place.charactersPerHour?.takeIf { it > 0 } ?: return null
    return if (left <= 0) null else duration((left * 3_600 / speed).coerceAtLeast(60))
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
    val percent = place?.let { stringResource(Res.string.library_progress, BookPlace.percent(characters, total.toLong())) }
    val count = place?.let { stringResource(Res.string.reader_menu_slider_label, numbers.format(characters), numbers.format(total)) }
    val inChapter = place?.leftInChapter(characters)?.let { timeFor(place, it) }?.let { stringResource(Res.string.reader_menu_chapter_left, it) }
    val inBook = place?.let { timeFor(it, total - characters) }?.let {
        stringResource(if (inChapter == null) Res.string.book_time_left else Res.string.reader_menu_book_left, it)
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row {
            Text(
                percent ?: label,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
            Text(
                count.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline(),
            )
        }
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
            // No dot at the end of the track; a notch where a chapter begins.
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    enabled = place != null && total > 0,
                    drawStopIndicator = null,
                    modifier = Modifier.chapterNotches(place, fraction, MaterialTheme.colorScheme.surfaceContainerLow),
                )
            },
            // TalkBack says where the slider is and the text there, as the lines above show it.
            // Its thumb starts at the edge of the screen in a new book, where a swipe means "back".
            modifier = Modifier.systemGestureExclusion().semantics {
                contentDescription = label
                if (place != null) stateDescription = listOfNotNull(percent, count, inChapter, inBook, preview).joinToString("\n")
            },
        )
        if (place?.charactersPerHour != null) {
            // The slider says it (its state); TalkBack would read it twice.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                val style = MaterialTheme.typography.bodySmall
                val color = MaterialTheme.colorScheme.onSurfaceVariant
                if (inChapter != null) Text(inChapter, style = style, color = color, modifier = Modifier.weight(1f))
                Text(inBook.orEmpty(), style = style, color = color, textAlign = if (inChapter != null) TextAlign.End else TextAlign.Start, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Cuts the track where [place]'s chapters begin, unless they are too many to tell apart; none under the thumb. */
private fun Modifier.chapterNotches(place: MenuPlace?, thumb: Float, background: Color): Modifier = drawWithContent {
    drawContent()
    if (place == null || place.total <= 0) return@drawWithContent
    val notches = place.chapters.drop(1).map { it.toFloat() / place.total }
    if (notches.size * 8.dp.toPx() > size.width) return@drawWithContent
    val width = 2.dp.toPx()
    for (at in notches) {
        if (abs(at - thumb) * size.width < 9.dp.toPx()) continue
        drawRect(background, Offset(at * size.width - width / 2, 0f), Size(width, size.height))
    }
}

private const val DISABLED_ALPHA = 0.38f

/** The page stays in sight above the menu, and a tap there closes it without meeting the slider. */
private const val MENU_HEIGHT_FRACTION = 0.8f
