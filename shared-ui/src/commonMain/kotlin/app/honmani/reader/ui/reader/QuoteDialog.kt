package app.honmani.reader.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.highlight_one
import app.honmani.reader.sharedui.resources.quote_cloth
import app.honmani.reader.sharedui.resources.quote_night
import app.honmani.reader.sharedui.resources.quote_paper
import app.honmani.reader.sharedui.resources.quote_share
import app.honmani.reader.sharedui.resources.quote_title
import app.honmani.reader.sharedui.resources.review_open_in_book
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.library.CoverCache
import app.honmani.reader.ui.library.CoverTitle
import app.honmani.reader.ui.rememberSharePicture
import app.honmani.reader.ui.sharedPicture
import app.honmani.reader.ui.theme.ja
import kotlin.random.Random
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What a quote picture is made of: paper and ink colours, the seal's colour and the name it goes by. */
internal class QuoteLook(val name: StringResource, val paper: Color, val ink: Color, val seal: Color)

/**
 * A highlighted passage as a picture to share: set like a page of a Japanese book, from top to
 * bottom and right to left, on paper, on a night sky or on the cloth of the book's cover.
 * [onOpenInBook]: opened to read the passage, from the wall of highlights: on the cloth it has there, with the way into the book.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteDialog(text: String, book: BookEntity?, onOpenInBook: (() -> Unit)? = null, note: String = "", onDismiss: () -> Unit) {
    val title = book?.title
    val picture = rememberSharePicture()
    val clothLook = rememberClothLook(book)
    val looks = remember(clothLook) {
        listOf(
            QuoteLook(Res.string.quote_paper, Color(0xFFF6F0E1), Color(0xFF2A2620), SEAL),
            QuoteLook(Res.string.quote_night, Color(0xFF14161F), Color(0xFFE9E4D6), SEAL),
            clothLook,
        )
    }
    var chosen by rememberSaveable { mutableIntStateOf(if (onOpenInBook == null) 0 else looks.lastIndex) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(if (onOpenInBook == null) Res.string.quote_title else Res.string.highlight_one), onBack = onDismiss) }) { padding ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Box(
                    Modifier
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(12.dp))
                        // What is shared: recorded as it is drawn.
                        .sharedPicture(picture),
                ) { QuoteCard(text, title, looks[chosen]) }
                // The reader's own words: seen here, not in the picture that is shared.
                if (note.isNotBlank()) HighlightNote(note, Modifier.widthIn(max = 420.dp).fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
                    looks.forEachIndexed { index, look -> Swatch(look, selected = index == chosen) { chosen = index } }
                }
                Button(
                    onClick = { picture.share("quote") },
                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                    Text(stringResource(Res.string.quote_share))
                }
                if (onOpenInBook != null) {
                    TextButton(onClick = onOpenInBook) { Text(stringResource(Res.string.review_open_in_book)) }
                }
            }
        }
    }
}

/** The cloth [book] is bound in: its cover's colour, or the one Honmani gives a book without a cover. */
@Composable
internal fun rememberClothLook(book: BookEntity?): QuoteLook {
    val container = LocalHonmaniContainer.current
    val coverColor by produceState<Color?>(null, book) {
        value = book?.let { CoverCache.averageColor(container.bookImporter.coverFile(it)) }
    }
    return remember(book?.title, coverColor) {
        QuoteLook(Res.string.quote_cloth, coverColor?.let(::clothOf) ?: CoverTitle.binding(book?.title.orEmpty()), Color(0xFFF7F1E3), Color(0xFFF2EAD3))
    }
}

/** A cover's average colour as cloth: a little stronger, and dark enough for the light ink on it. */
internal fun clothOf(cover: Color): Color {
    val most = maxOf(cover.red, cover.green, cover.blue)
    val least = minOf(cover.red, cover.green, cover.blue)
    if (most == 0f) return cover
    val scale = minOf(1f, CLOTH_BRIGHTEST / most)
    // Away from grey by a third, the brightest part staying where it is.
    fun part(value: Float) = (most - (most - value) * minOf(1.33f, if (most > least) most / (most - least) else 1f)) * scale
    return Color(part(cover.red), part(cover.green), part(cover.blue))
}

private const val CLOTH_BRIGHTEST = 0.55f

@Composable
private fun Swatch(look: QuoteLook, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(look.name)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        Box(
            Modifier
                .size(if (selected) 40.dp else 32.dp)
                .background(look.paper, CircleShape)
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

/**
 * The passage as a page. [ratio]: its width by its height; [signed]: with the app's seal, for a picture that leaves
 * the app; [small]: one of several beside each other; [ribbon]: the colour of a bookmark that hangs over its edge.
 */
@Composable
internal fun QuoteCard(text: String, title: String?, look: QuoteLook, ratio: Float = CARD_RATIO, signed: Boolean = true, small: Boolean = false, ribbon: Color? = null) {
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val soft = look.ink.copy(alpha = 0.72f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .background(Brush.verticalGradient(listOf(lerp(look.paper, Color.White, 0.04f), lerp(look.paper, Color.Black, 0.05f))))
            .drawWithContent {
                drawFibres(look.ink)
                drawContent()
                if (ribbon != null) drawRibbon(ribbon)
            }
            .padding(if (small) PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp) else PaddingValues(start = 28.dp, end = 28.dp, top = 32.dp, bottom = 22.dp)),
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (CoverTitle.isVertical(text)) {
                val page = remember(text, maxWidth, maxHeight, small) {
                    VerticalText.fit(text, maxWidth.value, maxHeight.value, if (small) SMALL_SIZES else SIZES)
                }
                val style = TextStyle(
                    color = look.ink,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                ).ja()
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = text }) { drawColumns(page, measurer, style) }
            } else {
                Text(
                    text,
                    style = (if (small) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall).copy(fontFamily = FontFamily.Serif, color = look.ink),
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = if (small) 8.dp else 20.dp).fillMaxWidth(),
        ) {
            Text(
                title?.trim()?.takeIf { it.isNotEmpty() }?.let { if (CoverTitle.isVertical(it)) "『$it』" else it }.orEmpty(),
                style = (if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium).copy(fontFamily = FontFamily.Serif, color = soft).ja(),
                maxLines = if (small) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // The app's name as a seal, as an artist signs a picture.
            if (signed) Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(30.dp).background(look.seal, RoundedCornerShape(5.dp)).semantics { contentDescription = "Honmani" },
            ) {
                Text(
                    "本",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        color = if (look.seal == SEAL) Color(0xFFFBF3E4) else look.paper,
                    ).ja(),
                )
            }
        }
    }
}

/** The columns of [page], centred, the first on the right; every character centred in its square. */
private fun DrawScope.drawColumns(page: VerticalText.Page, measurer: TextMeasurer, style: TextStyle) {
    if (page.columns.isEmpty()) return
    val cell = page.size.dp.toPx()
    val pitch = cell * VerticalText.COLUMN_PITCH
    val glyphStyle = style.copy(fontSize = cell.toSp(), lineHeight = cell.toSp())
    val wide = pitch * (page.columns.size - 1) + cell
    val tall = page.columns.maxOf { it.size } * cell
    val right = (size.width + wide) / 2 - cell
    val top = ((size.height - tall) / 2).coerceAtLeast(0f)
    page.columns.forEachIndexed { column, cells ->
        cells.forEachIndexed { row, item ->
            val glyph = measurer.measure(item.glyph, glyphStyle, softWrap = false, maxLines = 1)
            // Small kana sit in the upper right of their square when set vertically.
            val shift = if (item.small) cell * 0.12f else 0f
            drawText(
                glyph,
                topLeft = Offset(
                    right - column * pitch + (cell - glyph.size.width) / 2 + shift,
                    top + row * cell + (cell - glyph.size.height) / 2 - shift,
                ),
            )
        }
    }
}

/** A few faint fibres, as in handmade paper; always the same ones. */
private fun DrawScope.drawFibres(ink: Color) {
    val random = Random(7)
    repeat(46) {
        val x = random.nextFloat() * size.width
        val y = random.nextFloat() * size.height
        val length = (4f + random.nextFloat() * 12f).dp.toPx()
        val lean = (random.nextFloat() - 0.5f) * length
        drawLine(ink.copy(alpha = 0.05f + random.nextFloat() * 0.05f), Offset(x, y), Offset(x + lean, y + length * 0.4f), strokeWidth = 0.8.dp.toPx())
    }
    val inset = 10.dp.toPx()
    drawRoundRect(
        ink.copy(alpha = 0.22f),
        topLeft = Offset(inset, inset),
        size = Size(size.width - 2 * inset, size.height - 2 * inset),
        cornerRadius = CornerRadius(4.dp.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
    )
}

/** A bookmark's ribbon over the page's upper left edge, its end cut in a notch. */
private fun DrawScope.drawRibbon(color: Color) {
    val left = 14.dp.toPx()
    val right = left + 9.dp.toPx()
    val end = 25.dp.toPx()
    val notch = 4.dp.toPx()
    val shape = Path().apply {
        moveTo(left, 0f)
        lineTo(right, 0f)
        lineTo(right, end)
        lineTo((left + right) / 2, end - notch)
        lineTo(left, end)
        close()
    }
    translate(1.dp.toPx(), 1.dp.toPx()) { drawPath(shape, Color.Black.copy(alpha = 0.25f)) }
    drawPath(shape, color)
}

private const val CARD_RATIO = 4f / 5f
private val SEAL = Color(0xFFB83A2E)

/** Character sizes of the passage, in dp: as large as it fits. */
private val SMALL_SIZES = listOf(20f, 18f, 16f, 14.5f, 13f, 12f, 11f)
private val SIZES = listOf(34f, 30f, 27f, 24f, 22f, 20f, 18f, 16f, 14.5f, 13f, 12f, 11f, 10f)
