package app.honmani.reader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.lookup.Commonness
import app.honmani.reader.lookup.Frequency
import app.honmani.reader.lookup.Furigana
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.PitchAccent
import app.honmani.reader.lookup.PitchMora
import app.honmani.reader.lookup.RubySegment
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.lookup_frequency_rare
import app.honmani.reader.sharedui.resources.lookup_frequency_less_common
import app.honmani.reader.sharedui.resources.lookup_frequency_common
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.lookup_frequency_badge
import app.honmani.reader.sharedui.resources.lookup_frequency_count_explained
import app.honmani.reader.sharedui.resources.lookup_frequency_explained
import app.honmani.reader.sharedui.resources.lookup_pitch_explained
import app.honmani.reader.sharedui.resources.lookup_pitch_or
import app.honmani.reader.sharedui.resources.lookup_pitch_title
import app.honmani.reader.sharedui.resources.lookup_show_kanji
import app.honmani.reader.sharedui.resources.lookup_written
import app.honmani.reader.sharedui.resources.word_starred
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The word with furigana over its kanji, so it can be read at a glance. Kanji in [tappable]
 * are underlined in the accent colour and open their entry through [onKanji]. TalkBack reads the
 * word and its reading once ([headwordSpeech]), not character by character; a tappable kanji
 * stays a button of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Headword(
    segments: List<RubySegment>,
    tappable: Set<String> = emptySet(),
    onKanji: (String) -> Unit = {},
    /** A size up: the answer of a review card. */
    large: Boolean = false,
    /** Off where the reading stands beside the word: once is enough. */
    showRuby: Boolean = true,
) {
    // Every segment reserves the ruby line, so kana and kanji share one baseline.
    val rubyStyle = (if (large) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp))
        .copy(fontWeight = FontWeight.Normal).ja()
    val headwordStyle = (if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall).ja()
    val hasTappable = tappable.isNotEmpty()
    val showKanji = if (hasTappable) stringResource(Res.string.lookup_show_kanji) else ""
    val currentOnKanji by rememberUpdatedState(onKanji)
    val spoken = remember(segments) { headwordSpeech(segments) }
    if (!hasTappable && segments.size == 1) {
        // Single-segment headword without tappable kanji (most folded rows and kana words):
        // skip FlowRow multi-pass measurement for pixel-identical layout.
        val segment = segments[0]
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.semantics { contentDescription = spoken },
        ) {
            if (showRuby) {
                Text(
                    text = segment.ruby.orEmpty(),
                    style = rubyStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            Text(
                text = segment.text,
                style = headwordStyle,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        return
    }
    val underline = if (hasTappable) MaterialTheme.colorScheme.primary else Color.Unspecified
    val stroke = if (hasTappable) with(LocalDensity.current) { 1.5.dp.toPx() } else 0f
    FlowRow(itemVerticalAlignment = Alignment.Bottom, modifier = Modifier.semantics { contentDescription = spoken }) {
        segments.forEach { segment ->
            val chars = if (hasTappable) remember(segment.text) { characters(segment.text) } else emptyList()
            val tappableChars = if (hasTappable) remember(chars, tappable) { chars.filter { it in tappable } } else emptyList()
            if (tappableChars.isEmpty()) {
                // Fast path for folded rows, kana segments, and words without kanji info: one Text
                // per segment instead of per-character Texts, Rows, and onGloballyPositioned nodes.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (showRuby) {
                        Text(
                            text = segment.ruby.orEmpty(),
                            style = rubyStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                    Text(
                        text = segment.text,
                        style = headwordStyle,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                return@forEach
            }
            val singleTappable = tappableChars.singleOrNull().takeIf { chars.size == 1 }
            // For multi-kanji segments, remember each kanji's horizontal centre in the Column's
            // coordinate space (rowLeft + positionInParent) so wide furigana doesn't skew hits.
            val centers = remember(chars, tappable) { mutableMapOf<Int, Float>() }
            var rowLeft by remember(chars, tappable) { mutableFloatStateOf(0f) }
            val segmentModifier = if (singleTappable != null) {
                Modifier.clickable(onClickLabel = showKanji, role = Role.Button) { currentOnKanji(singleTappable) }
            } else {
                Modifier.pointerInput(chars, tappable) {
                    detectTapGestures { offset ->
                        val nearest = centers.minByOrNull { (_, cx) -> kotlin.math.abs((rowLeft + cx) - offset.x) }?.key
                        val target = nearest?.let { chars.getOrNull(it) } ?: tappableChars.first()
                        currentOnKanji(target)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = segmentModifier) {
                if (showRuby) {
                    Text(
                        text = segment.ruby.orEmpty(),
                        style = rubyStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                Row(modifier = Modifier.onGloballyPositioned { rowLeft = it.positionInParent().x }) {
                    chars.forEachIndexed { index, character ->
                        val isTappable = character in tappable
                        Text(
                            text = character,
                            style = headwordStyle,
                            modifier = if (isTappable) {
                                Modifier
                                    .onGloballyPositioned { coords ->
                                        centers[index] = coords.positionInParent().x + coords.size.width / 2f
                                    }
                                    // Padding the glyph to 48 dp would push the word apart; single-kanji
                                    // segments put clickable on the full ruby+kanji Column above.
                                    .then(
                                        if (singleTappable == null) {
                                            Modifier.clickable(onClickLabel = showKanji, role = Role.Button) { currentOnKanji(character) }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .drawBehind {
                                        val y = size.height - stroke
                                        drawLine(underline, Offset(size.width * 0.1f, y), Offset(size.width * 0.9f, y), stroke)
                                    }
                            } else {
                                // Read as part of the whole word (see spoken above).
                                Modifier.clearAndSetSemantics {}
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * What TalkBack says for a headword of [segments]: the word, then its reading when that differs
 * ("食べる, たべる"); a kana word once.
 */
fun headwordSpeech(segments: List<RubySegment>): String {
    val written = segments.joinToString("") { it.text }
    val reading = segments.joinToString("") { it.ruby ?: it.text }
    return if (reading == written) written else "$written, $reading"
}

/**
 * The word, and its reading with the pitch accent drawn over it beside the word when there is
 * room (below it otherwise). A kana word written as its reading gets the accent over the word
 * itself instead ([PitchAccent.fitsHeadword]); further accents stay beside it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeadwordWithPitch(
    group: LookupGroup,
    furigana: String,
    tappableKanji: Set<String> = emptySet(),
    onKanji: (String) -> Unit = {},
    starred: Boolean = false,
    /** Only the word (and its star): a folded result. */
    plain: Boolean = false,
) {
    val segments = remember(group.expression, group.reading, furigana) {
        Furigana.shown(group.expression, group.reading, furigana)
    }
    if (plain && !starred) {
        Headword(segments)
        return
    }
    val reading = group.reading.ifEmpty { group.expression }
    // The reader's own furigana stays in sight, and an accent of another reading is none of it.
    val corrected = remember(group.expression, furigana) { FuriganaOverride.parse(furigana, group.expression) != null }
    val patterns = if (plain || corrected && segments.joinToString("") { it.ruby ?: it.text } != reading) {
        emptyList()
    } else {
        remember(reading, group.pitches) {
            group.pitches.map { PitchAccent.pattern(reading, it) }.filter { it.isNotEmpty() }
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        // A kana word written as its reading carries the (first) accent itself, not a copy beside it.
        val pitchOnHeadword = !plain && LocalShowPitch.current && patterns.isNotEmpty() &&
            PitchAccent.fitsHeadword(segments, reading)
        if (pitchOnHeadword) {
            PitchHeadword(group.expression, patterns.first())
        } else {
            Headword(segments, tappableKanji, onKanji, showRuby = corrected || !LocalShowPitch.current || patterns.isEmpty())
        }
        if (starred) {
            Icon(
                Icons.Filled.Star,
                contentDescription = stringResource(Res.string.word_starred),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 6.dp).size(16.dp),
            )
        }
        if (plain) return@FlowRow
        if (LocalShowPitch.current) {
            // Silent for TalkBack: the headword says its reading once, these would be read mora by mora.
            var explaining by remember(group) { mutableStateOf(false) }
            patterns.forEachIndexed { i, pattern ->
                if (i == 0 && pitchOnHeadword) return@forEachIndexed
                // The same kana twice would look like a misprint.
                if (i > 0) {
                    Text(
                        stringResource(Res.string.lookup_pitch_or),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp).clearAndSetSemantics {},
                    )
                }
                PitchReading(
                    pattern,
                    Modifier
                        .padding(bottom = 4.dp)
                        // The usual accent first; the others step back.
                        .alpha(if (i == 0) 1f else 0.6f)
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) { detectTapGestures { explaining = true } },
                )
            }
            if (explaining) {
                InfoDialog(stringResource(Res.string.lookup_pitch_title), stringResource(Res.string.lookup_pitch_explained), onDismiss = { explaining = false })
            }
        }
        // Readings merged into this entry (same meanings), after the main one.
        if (group.otherReadings.isNotEmpty()) {
            Text(
                text = group.otherReadings.joinToString("・"),
                style = MaterialTheme.typography.bodyMedium.ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }
}

/** [text] split into characters (code points, so rare kanji outside the BMP stay whole). */
private fun characters(text: String): List<String> =
    text.codePoints().toArray().map { String(Character.toChars(it)) }

/**
 * How common the word is ("Rank 727"), from the first frequency dictionary. Tapping it explains
 * the number. [quiet] is plain small text, for under a headword with buttons beside it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FrequencyBadge(frequency: Frequency, quiet: Boolean = false) {
    // Only instantiate TooltipBox once tapped, avoiding tooltip state/position setup on every lookup.
    var tooltipRequested by remember(frequency) { mutableStateOf(false) }
    val description = stringResource(Res.string.lookup_frequency_badge, frequency.badge)
    val label = when (frequency.commonness) {
        null -> frequency.badge
        Commonness.COMMON -> stringResource(Res.string.lookup_frequency_common, frequency.plainDisplay)
        Commonness.LESS_COMMON -> stringResource(Res.string.lookup_frequency_less_common, frequency.plainDisplay)
        Commonness.RARE -> stringResource(Res.string.lookup_frequency_rare, frequency.plainDisplay)
    }
    val badge: @Composable (onClick: () -> Unit) -> Unit = { onClick ->
        if (quiet) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .semantics { contentDescription = description }
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(end = 8.dp, top = 6.dp, bottom = 6.dp),
            )
        } else {
            Surface(
                onClick = onClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = description },
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
    if (!tooltipRequested) {
        badge { tooltipRequested = true }
        return
    }
    val tooltip = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    LaunchedEffect(tooltip) { tooltip.show() }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                Text(
                    if (frequency.rank != null) {
                        stringResource(Res.string.lookup_frequency_explained, frequency.dictionaryTitle, frequency.plainDisplay)
                    } else {
                        stringResource(Res.string.lookup_frequency_count_explained, frequency.dictionaryTitle, frequency.plainDisplay)
                    },
                )
            }
        },
        state = tooltip,
    ) {
        badge { scope.launch { tooltip.show() } }
    }
}

/** What was undone from the tapped form to the word ("te-form · teiru") and what the word does in the sentence. */
@Composable
internal fun InflectionLabels(group: LookupGroup) {
    // 勧まない with すす over it opens 進む, which no dictionary writes with 勧: said, or it looks like a wrong word.
    if (LookupGroups.otherKanji(group)) {
        Text(
            text = stringResource(Res.string.lookup_written, group.source),
            style = MaterialTheme.typography.bodySmall.ja(),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    group.note?.let {
        Text(text = stringResource(it.labelRes()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
    val inflections = LookupGroups.visibleInflections(group.inflections)
    if (inflections.isEmpty()) return
    Text(
        text = inflections.map { stringResource(it.labelRes()) }.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A kana headword with its accent drawn over it, laid out like [Headword] (an empty ruby line
 * above) so it sits on the same baseline. TalkBack reads the word once, not mora by mora.
 */
@Composable
private fun PitchHeadword(word: String, pattern: List<PitchMora>) {
    Column {
        Text(
            text = "",
            style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp),
            maxLines = 1,
        )
        PitchReading(
            pattern,
            Modifier.clearAndSetSemantics { contentDescription = word },
            MaterialTheme.typography.headlineSmall.ja(),
        )
    }
}

/** A word's reading with its accent, looked up here; empty while there is none (no pitch dictionary, the setting off, an unknown word). */
@Composable
internal fun rememberPitch(expression: String, reading: String, /** The downstep an Anki deck gives, which goes before the dictionaries': it is of the very word it teaches. */ ofDeck: Int? = null): List<PitchMora> {
    val container = LocalHonmaniContainer.current
    val wanted by container.appearanceSettings.showPitch.collectAsStateWithLifecycle()
    val kana = reading.ifEmpty { expression }
    val pattern by produceState(emptyList<PitchMora>(), expression, kana, wanted, ofDeck) {
        value = if (!wanted) {
            emptyList()
        } else {
            (listOfNotNull(ofDeck) + container.dictionaryLookup.pitches(expression, kana)).firstNotNullOfOrNull { step ->
                PitchAccent.pattern(kana, step).takeIf { it.isNotEmpty() }
            }.orEmpty()
        }
    }
    return pattern
}

/** Kana with a line above the high morae and a step down after the downstep. */
@Composable
internal fun PitchReading(
    pattern: List<PitchMora>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    val color = MaterialTheme.colorScheme.primary
    val stroke = with(LocalDensity.current) { 1.5.dp.toPx() }
    Row(modifier = modifier.padding(top = 3.dp)) {
        pattern.forEachIndexed { i, mora ->
            val rises = mora.high && i > 0 && !pattern[i - 1].high
            Text(
                text = mora.text,
                style = style.ja(),
                modifier = Modifier.drawBehind {
                    val top = -stroke
                    if (mora.high) drawLine(color, Offset(0f, top), Offset(size.width, top), stroke)
                    if (rises) drawLine(color, Offset(0f, top), Offset(0f, size.height * 0.4f), stroke)
                    if (mora.dropsAfter) {
                        drawLine(color, Offset(size.width, top), Offset(size.width, size.height * 0.4f), stroke)
                    }
                },
            )
        }
    }
}
