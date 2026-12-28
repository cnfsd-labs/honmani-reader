package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.picture_drag
import app.honmani.reader.sharedui.resources.picture_only_kept
import app.honmani.reader.sharedui.resources.picture_page
import app.honmani.reader.sharedui.resources.picture_panel
import app.honmani.reader.sharedui.resources.picture_remove
import app.honmani.reader.sharedui.resources.picture_title
import app.honmani.reader.sharedui.resources.picture_unavailable
import app.honmani.reader.ui.theme.MotionSpinner
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The frame around the part of a page that goes onto a card, and how a finger changes it. Everything in shares of the page. */
internal object PictureFrame {
    /** What a drag beginning at a point takes hold of. */
    data class Grip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean, val fresh: Boolean = false) {
        val moves: Boolean get() = left && top && right && bottom
    }

    private const val SMALLEST = 0.05f

    /** [reachX] and [reachY]: how far beside an edge still counts as on it. Outside of the frame a new one begins. */
    fun grip(frame: MangaBox, x: Float, y: Float, reachX: Float, reachY: Float): Grip {
        val within = x in frame.x - reachX..frame.right + reachX && y in frame.y - reachY..frame.bottom + reachY
        if (!within) return Grip(left = false, top = false, right = true, bottom = true, fresh = true)
        // Of a frame smaller than a finger the nearer edge.
        val left = abs(x - frame.x) <= reachX && abs(x - frame.x) <= abs(x - frame.right)
        val right = !left && abs(x - frame.right) <= reachX
        val top = abs(y - frame.y) <= reachY && abs(y - frame.y) <= abs(y - frame.bottom)
        val bottom = !top && abs(y - frame.bottom) <= reachY
        return if (left || right || top || bottom) Grip(left, top, right, bottom) else Grip(left = true, top = true, right = true, bottom = true)
    }

    fun dragged(frame: MangaBox, grip: Grip, dx: Float, dy: Float): MangaBox {
        if (grip.moves) return frame.copy(x = (frame.x + dx).coerceIn(0f, 1f - frame.width), y = (frame.y + dy).coerceIn(0f, 1f - frame.height))
        val left = if (grip.left) (frame.x + dx).coerceIn(0f, frame.right - SMALLEST) else frame.x
        val top = if (grip.top) (frame.y + dy).coerceIn(0f, frame.bottom - SMALLEST) else frame.y
        val right = if (grip.right) (frame.right + dx).coerceIn(minOf(1f, left + SMALLEST), 1f) else frame.right
        val bottom = if (grip.bottom) (frame.bottom + dy).coerceIn(minOf(1f, top + SMALLEST), 1f) else frame.bottom
        return MangaBox(left, top, right - left, bottom - top)
    }

    /** A new frame beginning at a point. */
    fun begun(x: Float, y: Float) = MangaBox(x.coerceIn(0f, 1f - SMALLEST), y.coerceIn(0f, 1f - SMALLEST), SMALLEST, SMALLEST)
}

/** The picture a word from a manga has on its card, large, and a frame to choose another part of the page. */
@Composable
fun MangaPictureEditor(sentence: ReviewSentence, onClose: () -> Unit) {
    val pictures = LocalHonmaniContainer.current.mangaPictures
    val scope = rememberCoroutineScope()
    // null: still loading; then the source, or none.
    val loaded by produceState<Result<MangaPictures.Source?>?>(null, sentence) { value = Result.success(pictures.source(sentence)) }
    val source = loaded?.getOrNull()
    val whole = MangaBox(0f, 0f, 1f, 1f)
    var frame by remember(source) { mutableStateOf(source?.panel ?: whole) }
    fun finish(work: suspend () -> Unit) {
        scope.launch {
            work()
            onClose()
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.picture_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(
                        when {
                            loaded != null && source == null -> Res.string.picture_unavailable
                            source != null && source.panel == null -> Res.string.picture_only_kept
                            else -> Res.string.picture_drag
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (loaded == null) MotionSpinner()
                    if (source != null) FramedPage(source, frame) { frame = it }
                }
                if (source != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        source.panel?.let { panel ->
                            FilterChip(selected = frame == panel, onClick = { frame = panel }, label = { Text(stringResource(Res.string.picture_panel)) })
                            FilterChip(selected = frame == whole, onClick = { frame = whole }, label = { Text(stringResource(Res.string.picture_page)) })
                        }
                        TextButton(onClick = { finish { pictures.chooseNone(sentence) } }) { Text(stringResource(Res.string.picture_remove)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onClick = onClose) { Text(stringResource(Res.string.action_cancel)) }
                    Button(enabled = source != null, onClick = { source?.let { finish { pictures.choose(sentence, it, frame) } } }) {
                        Text(stringResource(Res.string.action_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun FramedPage(source: MangaPictures.Source, frame: MangaBox, onFrame: (MangaBox) -> Unit) {
    val image = source.image
    val current by rememberUpdatedState(frame)
    val change by rememberUpdatedState(onFrame)
    val tint = MaterialTheme.colorScheme.primary
    val description = stringResource(Res.string.picture_title)
    Canvas(
        Modifier
            .aspectRatio(image.width.toFloat() / image.height, matchHeightConstraintsFirst = image.height > image.width)
            .background(Color.White)
            .semantics { contentDescription = description }
            .pointerInput(source) {
                var grip: PictureFrame.Grip? = null
                detectDragGestures(
                    onDragStart = { at ->
                        val x = at.x / size.width
                        val y = at.y / size.height
                        val reach = REACH.toPx()
                        grip = PictureFrame.grip(current, x, y, reach / size.width, reach / size.height).also {
                            if (it.fresh) change(PictureFrame.begun(x, y))
                        }
                    },
                    onDrag = { event, by ->
                        event.consume()
                        grip?.let { change(PictureFrame.dragged(current, it, by.x / size.width, by.y / size.height)) }
                    },
                )
            },
    ) {
        drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        val left = frame.x * size.width
        val top = frame.y * size.height
        val right = frame.right * size.width
        val bottom = frame.bottom * size.height
        val dark = Color.Black.copy(alpha = 0.55f)
        drawRect(dark, size = Size(size.width, top))
        drawRect(dark, Offset(0f, bottom), Size(size.width, size.height - bottom))
        drawRect(dark, Offset(0f, top), Size(left, bottom - top))
        drawRect(dark, Offset(right, top), Size(size.width - right, bottom - top))
        drawRect(tint, Offset(left, top), Size(right - left, bottom - top), style = Stroke(2.dp.toPx()))
        for (x in listOf(left, right)) for (y in listOf(top, bottom)) drawCircle(tint, 7.dp.toPx(), Offset(x, y))
    }
}

/** How far beside an edge a finger still takes hold of it. */
private val REACH = 28.dp
