package app.honmani.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.honmani.reader.lookup.GlossItem
import app.honmani.reader.lookup.GlossLine
import app.honmani.reader.lookup.GlossStyle
import app.honmani.reader.lookup.NestedLookup
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja

/**
 * A dictionary's definitions as laid out by [app.honmani.reader.lookup.GlossLayout]: meanings
 * with their labels, example sentences with furigana and the word marked, notes and references.
 * A tap on a referenced word looks it up ([onLookup]); so does a tap on any other Japanese
 * character when [scanTaps] is on, with the text from there on (see [NestedLookup]).
 */
@Composable
fun GlossLines(
    lines: List<GlossLine>,
    onLookup: (String) -> Unit,
    modifier: Modifier = Modifier,
    scanTaps: Boolean = true,
) {
    val gaps = remember(lines) { senseGaps(lines) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lines.forEachIndexed { i, line -> GlossLineRow(line.tagsLast(), onLookup, scanTaps, senseGap = i in gaps) }
    }
}

/**
 * The lines of [lines] that begin a meaning and get more room above them ([SENSE_GAP]): each
 * marked line ("1.", "①") of the outermost marked depth but the first, and only when some meaning
 * runs over more than one line (examples, notes, sub-meanings). Then a meaning and what belongs
 * to it read as one block; a plain numbered list stays compact.
 */
fun senseGaps(lines: List<GlossLine>): Set<Int> {
    val outer = lines.filter { it.marker != null }.minOfOrNull { it.depth } ?: return emptySet()
    val starts = lines.indices.filter { lines[it].marker != null && lines[it].depth == outer }
    if (starts.size < 2 || starts.size == lines.size) return emptySet()
    return starts.filterTo(HashSet()) { it > 0 }
}

@Composable
private fun GlossLineRow(line: GlossLine, onLookup: (String) -> Unit, scanTaps: Boolean, senseGap: Boolean = false) {
    val style = line.style.textStyle(hasRuby = line.hasRuby)
    val color = line.style.color()
    val hasExampleRule = line.style == GlossStyle.EXAMPLE || line.style == GlossStyle.TRANSLATION
    val top = when {
        senseGap -> SENSE_GAP
        line.style == GlossStyle.EXAMPLE -> 4.dp
        else -> 0.dp
    }
    val exampleBarColor = MaterialTheme.colorScheme.outlineVariant
    Row(modifier = Modifier.padding(start = INDENT * maxOf(line.depth - 1, 0), top = top)) {
        line.marker?.let {
            Text(
                text = it,
                style = style,
                // Dimmer than the meaning, as the numbers of plain senses: the meaning is read first.
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(min = MARKER_WIDTH).padding(end = 6.dp),
            )
        }
        // Examples and their paired translations share one quiet left rule under the meaning.
        val inset = if (line.marker == null && line.depth > 0) MARKER_WIDTH else 0.dp
        val contentModifier = Modifier
            .padding(start = inset)
            .then(
                if (hasExampleRule) {
                    Modifier
                        .drawBehind {
                            val stroke = 2.dp.toPx()
                            drawLine(
                                color = exampleBarColor,
                                start = Offset(stroke / 2f, 2.dp.toPx()),
                                end = Offset(stroke / 2f, size.height - 2.dp.toPx()),
                                strokeWidth = stroke,
                            )
                        }
                        .padding(start = 10.dp)
                } else {
                    Modifier
                },
            )
        if (line.hasRuby) {
            RubyFlow(line.items, style, color, onLookup, scanTaps, contentModifier)
        } else {
            ScanText(
                text = annotated(line.items, onLookup),
                style = style,
                color = color,
                onScan = if (scanTaps) onLookup else null,
                modifier = contentModifier,
            )
        }
    }
}

/**
 * Text without furigana: one wrapping text, labels as grey chips (set apart from the meaning
 * and from the accent-coloured references), references as links.
 */
@Composable
private fun annotated(items: List<GlossItem>, onLookup: (String) -> Unit): AnnotatedString {
    val currentOnLookup by rememberUpdatedState(onLookup)
    val surfaceContainerHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val eInk = LocalEInk.current
    return remember(items, surfaceContainerHighest, onSurfaceVariant, primary, eInk) {
        val tag = SpanStyle(
            background = surfaceContainerHighest,
            color = onSurfaceVariant,
            fontSize = 0.8.em,
        )
        val keyword = SpanStyle(
            color = primary,
            fontWeight = FontWeight.Bold,
            textDecoration = if (eInk) TextDecoration.Underline else TextDecoration.None,
        )
        val link = TextLinkStyles(
            SpanStyle(
                color = primary,
                textDecoration = if (eInk) TextDecoration.Underline else TextDecoration.None,
            ),
        )
        buildAnnotatedString {
            var i = 0
            while (i < items.size) {
                when (val item = items[i]) {
                    is GlossItem.Tag -> {
                        // Labels next to each other share one chip; a chip is set off from text by one space.
                        val run = items.drop(i).takeWhile { it is GlossItem.Tag }.filterIsInstance<GlossItem.Tag>()
                        if (i > 0) append(' ')
                        // Thin spaces pad the chip's background without reading as gaps.
                        withStyle(tag) { append("\u202F${GlossItem.Tag.join(run).unbroken()}\u202F") }
                        i += run.size
                        if (i < items.size) append(' ')
                        continue
                    }
                    is GlossItem.Text -> {
                        val styled: AnnotatedString.Builder.() -> Unit = {
                            when {
                                item.keyword -> withStyle(keyword) { append(item.text) }
                                item.bold -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(item.text) }
                                else -> append(item.text)
                            }
                        }
                        val query = item.query
                        if (query != null) {
                            withLink(LinkAnnotation.Clickable(query, link) { currentOnLookup(query) }) { styled() }
                        } else {
                            styled()
                        }
                    }
                    is GlossItem.Ruby -> append(item.base) // only in lines without furigana, so not reached
                }
                i++
            }
        }
    }
}

/**
 * Text with furigana: each kanji group carries its reading above it, and the text between
 * wraps by character, as Japanese does.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RubyFlow(
    items: List<GlossItem>,
    style: TextStyle,
    color: Color,
    onLookup: (String) -> Unit,
    scanTaps: Boolean,
    modifier: Modifier = Modifier,
) {
    val lookUp by rememberUpdatedState(onLookup)
    // The line as plain text, to scan from a tapped character on (a label counts as a space).
    val plain = remember(items) { plainText(items) }
    var position = 0
    val eInk = LocalEInk.current
    val keywordColor = MaterialTheme.colorScheme.primary
    val rubySize = (style.fontSize.value * RUBY_SCALE).coerceAtLeast(MIN_RUBY_SP)
    val rubyStyle = style.copy(fontSize = rubySize.sp, lineHeight = (rubySize * 1.15f).sp)
    FlowRow(modifier = modifier, itemVerticalAlignment = Alignment.Bottom) {
        items.forEach { item ->
            val query = (item as? GlossItem.Text)?.query ?: (item as? GlossItem.Ruby)?.query
            val clickable = if (query != null) Modifier.clickable { onLookup(query) } else Modifier
            // A character without a reference scans the line from itself on.
            fun scanning(at: Int): Modifier {
                val scan = if (scanTaps && query == null) NestedLookup.scanText(plain, at) else null
                return if (scan == null) Modifier else Modifier.pointerInput(scan) { onTapDo { lookUp(scan) } }
            }
            val start = position
            position += when (item) {
                is GlossItem.Ruby -> item.base.length
                is GlossItem.Text -> item.text.length
                is GlossItem.Tag -> 1
            }
            when (item) {
                is GlossItem.Ruby -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = clickable.then(scanning(start))) {
                    Text(item.reading, style = rubyStyle, color = color, maxLines = 1, softWrap = false)
                    Text(
                        item.base,
                        style = style,
                        color = if (item.keyword || query != null) keywordColor else color,
                        fontWeight = if (item.keyword) FontWeight.Bold else null,
                        textDecoration = if (eInk && (item.keyword || query != null)) TextDecoration.Underline else TextDecoration.None,
                    )
                }
                is GlossItem.Text -> tokens(item.text).let { tokens ->
                    var at = start
                    tokens.map { token -> (at to token).also { at += token.length } }
                }.forEach { (tokenStart, token) ->
                    Column(modifier = clickable.then(scanning(tokenStart))) {
                        // An empty ruby line keeps every token on the same baseline.
                        Text("", style = rubyStyle)
                        Text(
                            token,
                            style = style,
                            color = if (item.keyword || query != null) keywordColor else color,
                            fontWeight = if (item.keyword) FontWeight.Bold else if (item.bold) FontWeight.SemiBold else null,
                            textDecoration = if (eInk && (item.keyword || query != null)) TextDecoration.Underline else TextDecoration.None,
                        )
                    }
                }
                is GlossItem.Tag -> Column {
                    Text("", style = rubyStyle)
                    Text(
                        item.text,
                        style = style.copy(fontSize = (style.fontSize.value * 0.8f).sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

/** Short labels stay in one piece, on the next line if need be; a long row of them has to break. */
private fun String.unbroken() = if (length <= 24) replace(' ', '\u00A0') else this

/** The line's text for scanning: a label is one space, so a match never runs across it. */
private fun plainText(items: List<GlossItem>): String = buildString {
    items.forEach { item ->
        when (item) {
            is GlossItem.Ruby -> append(item.base)
            is GlossItem.Text -> append(item.text)
            is GlossItem.Tag -> append(' ')
        }
    }
}

/**
 * Text whose Japanese characters look themselves up on a tap ([onScan] gets the text from the
 * tapped character on); Latin text and links are left alone (a link keeps its own action).
 */
@Composable
internal fun ScanText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color = Color.Unspecified,
    onScan: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val layout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val scan by rememberUpdatedState(onScan)
    Text(
        text = text,
        style = style,
        color = color,
        onTextLayout = { layout[0] = it },
        modifier = if (onScan == null) modifier else modifier.pointerInput(text) {
            onTapAnywhere { position ->
                val result = layout[0] ?: return@onTapAnywhere false
                val offset = result.getOffsetForPosition(position)
                // The offset is the nearest gap between characters: take the one the finger is on.
                val index = listOf(offset, offset - 1).firstOrNull {
                    it in text.text.indices && result.getBoundingBox(it).contains(position)
                } ?: return@onTapAnywhere false
                if (text.getLinkAnnotations(index, index + 1).isNotEmpty()) return@onTapAnywhere false
                val target = NestedLookup.scanText(text.text, index) ?: return@onTapAnywhere false
                scan?.invoke(target)
                true
            }
        },
    )
}

/** A tap that [handle]s itself is consumed; any other passes on to what lies beneath. */
private suspend fun PointerInputScope.onTapAnywhere(handle: (Offset) -> Boolean) {
    awaitEachGesture {
        awaitFirstDown()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        if (handle(up.position)) up.consume()
    }
}

private suspend fun PointerInputScope.onTapDo(action: () -> Unit) = onTapAnywhere { action(); true }

/** Japanese wraps between any two characters; Latin text between words. */
private fun tokens(text: String): List<String> {
    val tokens = mutableListOf<String>()
    val word = StringBuilder()
    var i = 0
    while (i < text.length) {
        val codePoint = text.codePointAt(i)
        val count = Character.charCount(codePoint)
        if (codePoint < 0x3000) {
            word.append(text, i, i + count)
            if (codePoint == ' '.code) {
                tokens += word.toString()
                word.clear()
            }
        } else {
            if (word.isNotEmpty()) {
                tokens += word.toString()
                word.clear()
            }
            tokens += text.substring(i, i + count)
        }
        i += count
    }
    if (word.isNotEmpty()) tokens += word.toString()
    return tokens
}

@Composable
private fun GlossStyle.textStyle(hasRuby: Boolean = false): TextStyle = when (this) {
    GlossStyle.GLOSS -> MaterialTheme.typography.bodyMedium.ja()
    GlossStyle.EXAMPLE -> (if (hasRuby) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyMedium.copy(lineHeight = 1.6.em)).ja()
    GlossStyle.TRANSLATION, GlossStyle.NOTE -> MaterialTheme.typography.bodySmall.ja()
}

@Composable
private fun GlossStyle.color(): Color = when (this) {
    GlossStyle.GLOSS, GlossStyle.EXAMPLE -> MaterialTheme.colorScheme.onSurface
    GlossStyle.TRANSLATION, GlossStyle.NOTE -> MaterialTheme.colorScheme.onSurfaceVariant
}

private val INDENT = 12.dp

/** Room above a meaning that follows one with examples or notes (see [senseGaps]). */
private val SENSE_GAP = 8.dp
private val MARKER_WIDTH = 24.dp
private const val RUBY_SCALE = 0.6f
private const val MIN_RUBY_SP = 9f
