package app.honmani.reader.ui.lookup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.bubbleAt
import app.honmani.reader.data.ocr.OcrModelCatalog
import app.honmani.reader.data.ocr.PictureReader
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.picture_download
import app.honmani.reader.sharedui.resources.picture_failed
import app.honmani.reader.sharedui.resources.picture_label
import app.honmani.reader.sharedui.resources.picture_models
import app.honmani.reader.sharedui.resources.picture_no_text
import app.honmani.reader.sharedui.resources.picture_reading
import app.honmani.reader.sharedui.resources.picture_tap
import app.honmani.reader.ui.onboarding.messageRes
import app.honmani.reader.ui.reader.ReaderViewModel
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Reads a shared picture once, also across a rotation; waits for the models if they are missing. */
internal class PictureLookupViewModel(container: HonmaniContainer, load: suspend () -> ByteArray?) : ViewModel() {
    sealed interface State {
        data object Reading : State

        data object NeedsModels : State

        class Ready(val page: MangaPageOcr) : State

        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Reading)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _picture = MutableStateFlow<ImageBitmap?>(null)
    val picture: StateFlow<ImageBitmap?> = _picture.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = try {
                val bytes = withContext(Dispatchers.IO) { load() } ?: error("no picture")
                val picture = withContext(Dispatchers.Default) { decodeImageBitmap(bytes) } ?: error("not a picture")
                _picture.value = picture
                if (!container.ocrModelStore.checkInstalled()) {
                    _state.value = State.NeedsModels
                    container.ocrModelStore.isInstalled.first { it }
                    _state.value = State.Reading
                }
                val pixels = withContext(Dispatchers.Default) { PlatformImages.decode(bytes, longestSide(picture.width, picture.height), MAX_PIXELS) } ?: error("not a picture")
                State.Ready(PictureReader(container.ocrModelStore).read(pixels))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.lookup", "Reading a shared picture failed", e)
                State.Failed
            } catch (e: OutOfMemoryError) {
                // A giant picture on a small phone: said, not a crash.
                logWarning("Honmani.lookup", "A shared picture is too large", e)
                State.Failed
            }
        }
    }

    companion object {
        /** A phone's screenshot at full size; a photo from a camera is made smaller. */
        private const val MAX_SIDE = 2_600

        /** The most a scrolled screenshot may have; it is read in pieces and stays as wide as it is. */
        private const val MAX_LONG_SIDE = 12_000

        /** 64 MB each as a bitmap and as numbers: what a phone with a small heap still has. */
        private const val MAX_PIXELS = 16_000_000L

        private fun longestSide(width: Int, height: Int): Int =
            if (height > width * LONG) MAX_LONG_SIDE else MAX_SIDE

        fun factory(container: HonmaniContainer, load: suspend () -> ByteArray?) = viewModelFactory {
            initializer { PictureLookupViewModel(container, load) }
        }
    }
}

/**
 * A picture from another app (a screenshot of a game, a chat, a manga in another reader) with its
 * text to tap: the word is looked up as in a book. The picture is read on the device and not kept.
 */
@Composable
fun PictureLookupScreen(
    load: suspend () -> ByteArray?,
    onDone: () -> Unit,
    onOpenDictionaries: () -> Unit,
) {
    val container = LocalHonmaniContainer.current
    val reading: PictureLookupViewModel = viewModel(factory = PictureLookupViewModel.factory(container, load))
    val lookups: ReaderViewModel = viewModel(factory = ReaderViewModel.factory(container))
    val state by reading.state.collectAsStateWithLifecycle()
    val picture by reading.picture.collectAsStateWithLifecycle()
    val panel by lookups.panel.collectAsStateWithLifecycle()
    val highlight by lookups.highlight.collectAsStateWithLifecycle()
    var tapped by remember { mutableStateOf<Pair<MangaBubble, Int>?>(null) }
    PlatformBackHandler {
        when {
            lookups.back() -> Unit
            panel != null -> lookups.dismiss()
            else -> onDone()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        picture?.let { image ->
            val word = tapped?.takeIf { panel != null }?.let { (block, at) ->
                block.boxesOf(at until at + maxOf(1, highlight?.length ?: 1))
            }.orEmpty()
            Picture(
                image = image,
                page = (state as? PictureLookupViewModel.State.Ready)?.page,
                word = word,
                onTap = { block, at ->
                    if (block == null) {
                        lookups.dismiss()
                    } else {
                        tapped = block to at
                        lookups.onTap(lookupAt(block.text, at))
                    }
                },
            )
        }
        if (panel == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp)) { Notice(state, container, onDone) }
        }
        LookupPanelArea(
            lookups,
            preview = false,
            onClose = { lookups.dismiss() },
            onOpenDictionaries = onOpenDictionaries,
            dismissBeside = false,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** The picture as large as fits, to zoom with two fingers; [word] is marked, every block of text faintly. */
@Composable
private fun Picture(image: ImageBitmap, page: MangaPageOcr?, word: List<MangaBox>, onTap: (MangaBubble?, Int) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var moved by remember { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val scale = if (area == IntSize.Zero) 0f else minOf(area.width.toFloat() / image.width, area.height.toFloat() / image.height)
    val shown = Size(image.width * scale, image.height * scale)
    val fullWidth = if (shown.width > 0f) area.width / shown.width else 1f
    val transform = rememberTransformableState { change, pan, _ ->
        zoom = (zoom * change).coerceIn(1f, maxOf(MAX_ZOOM, fullWidth * 2))
        val room = Offset(maxOf(0f, shown.width * zoom - area.width) / 2, maxOf(0f, shown.height * zoom - area.height) / 2)
        val next = moved + pan
        moved = Offset(next.x.coerceIn(-room.x, room.x), next.y.coerceIn(-room.y, room.y))
    }
    // A long scrolled screenshot starts at its top, as wide as the screen.
    LaunchedEffect(image, area) {
        if (image.height > image.width * LONG && fullWidth > 1f) {
            zoom = fullWidth
            moved = Offset(0f, (shown.height * zoom - area.height) / 2)
        }
    }
    val tint = MaterialTheme.colorScheme.primary
    val label = stringResource(Res.string.picture_label)
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().transformable(transform).safeDrawingPadding().onSizeChanged { area = it },
    ) {
        val density = LocalDensity.current
        // The panel covers the lower half: a word there moves up beside it.
        val lowest = word.maxOfOrNull { it.bottom } ?: 0f
        val at = with(density) { maxHeight.toPx() } / 2 + (lowest - 0.5f) * shown.height * zoom + moved.y
        val limit = with(density) { maxHeight.toPx() } * CLEAR_OF_PANEL
        val lift by animateFloatAsState(
            targetValue = if (word.isEmpty()) 0f else minOf(0f, limit - at),
            animationSpec = if (LocalMotionEnabled.current) tween(LIFT_MS) else snap(),
        )
        Canvas(
            Modifier
                .size(with(density) { shown.width.toDp() }, with(density) { shown.height.toDp() })
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = moved.x
                    translationY = moved.y + lift
                }
                .semantics { contentDescription = label }
                .pointerInput(page) {
                    if (page == null) return@pointerInput
                    detectTapGestures { tap ->
                        val x = tap.x / size.width
                        val y = tap.y / size.height
                        val block = page.bubbleAt(x, y)
                        onTap(block, block?.characterAt(x, y) ?: 0)
                    }
                },
        ) {
            drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
            // As thin on a picture drawn larger.
            for (block in page?.bubbles.orEmpty()) mark(block.box, tint.copy(alpha = 0.7f), Stroke(1.dp.toPx() / zoom), 4.dp.toPx() / zoom, 6.dp.toPx() / zoom)
            for (box in word) mark(box, tint.copy(alpha = 0.4f), Fill, 1.dp.toPx() / zoom, 4.dp.toPx() / zoom)
        }
    }
}

private fun DrawScope.mark(box: MangaBox, color: Color, style: DrawStyle, around: Float, corner: Float) = drawRoundRect(
    color = color,
    topLeft = Offset(box.x * size.width - around, box.y * size.height - around),
    size = Size(box.width * size.width + 2 * around, box.height * size.height + 2 * around),
    cornerRadius = CornerRadius(corner),
    style = style,
)

/** What is going on while no word is open: reading, what to do, or what is missing. */
@Composable
private fun Notice(state: PictureLookupViewModel.State, container: HonmaniContainer, onClose: () -> Unit) {
    val download by container.ocrModelDownload.state.collectAsStateWithLifecycle()
    val needsModels = state == PictureLookupViewModel.State.NeedsModels
    val megabytes = (OcrModelCatalog.totalSizeBytes / 1_000_000).toInt()
    Surface(
        shape = if (needsModels) MaterialTheme.shapes.extraLarge else CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.widthIn(max = 440.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 20.dp, end = if (needsModels) 20.dp else 4.dp, top = if (needsModels) 20.dp else 4.dp, bottom = if (needsModels) 20.dp else 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state == PictureLookupViewModel.State.Reading) MotionSpinner(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = when (state) {
                        PictureLookupViewModel.State.Reading -> stringResource(Res.string.picture_reading)
                        PictureLookupViewModel.State.NeedsModels -> stringResource(Res.string.picture_models, megabytes)
                        PictureLookupViewModel.State.Failed -> stringResource(Res.string.picture_failed)
                        is PictureLookupViewModel.State.Ready ->
                            stringResource(if (state.page.bubbles.isEmpty()) Res.string.picture_no_text else Res.string.picture_tap)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // Down here, where it covers nothing of the picture.
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_close)) }
            }
            if (needsModels) {
                if (download.running) {
                    LinearProgressIndicator(progress = { download.fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    download.error?.let {
                        Text(stringResource(it.messageRes()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(onClick = container.ocrModelDownload::start) { Text(stringResource(Res.string.picture_download)) }
                }
            }
        }
    }
}

private const val MAX_ZOOM = 5f

/** From this height by width on a picture is a scrolled screenshot, longer than any screen. */
private const val LONG = 2.9f
private const val LIFT_MS = 220

/** A looked-up word is kept above this share of the height; the panel is below. */
private const val CLEAR_OF_PANEL = 0.4f
