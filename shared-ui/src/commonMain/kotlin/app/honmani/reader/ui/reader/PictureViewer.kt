package app.honmani.reader.ui.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.decodePictureWithin
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.picture_viewer_close
import app.honmani.reader.sharedui.resources.picture_viewer_picture
import app.honmani.reader.ui.keepTaps
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * A picture from the book over the whole reader (a tap on it, `tap-bridge.js`): pinch or turn the wheel to zoom,
 * double tap to zoom in or back, drag to move it. Back or the close button return to the page.
 */
@Composable
fun PictureViewer(bytes: ByteArray, onClose: () -> Unit, modifier: Modifier = Modifier) {
    // Composed after the lookup panel's handler, so back closes the picture first.
    PlatformBackHandler(onBack = onClose)
    var bitmap by remember(bytes) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(bytes) {
        val decoded = withContext(Dispatchers.Default) { decodePicture(bytes) }
        if (decoded == null) onClose() else bitmap = decoded
    }
    var zoom by remember(bytes) { mutableStateOf(Zoom()) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.fillMaxSize().background(Color.Black).keepTaps().onSizeChanged { size = it }) {
        val image = bitmap
        if (image != null && size.width > 0 && size.height > 0) {
            val viewWidth = size.width.toFloat()
            val viewHeight = size.height.toFloat()
            val (contentWidth, contentHeight) = Zoom.fit(image.width.toFloat(), image.height.toFloat(), viewWidth, viewHeight)
            Image(
                bitmap = image,
                contentDescription = stringResource(Res.string.picture_viewer_picture),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    // Before graphicsLayer, so the touches are in screen coordinates.
                    .pointerInput(image, size) {
                        detectTapGestures(
                            onDoubleTap = { tap ->
                                zoom = zoom.doubleTapped(
                                    tap.x - viewWidth / 2f, tap.y - viewHeight / 2f,
                                    viewWidth, viewHeight, contentWidth, contentHeight,
                                )
                            },
                        )
                    }
                    .pointerInput(image, size) {
                        detectTransformGestures { centroid, pan, zoomChange, _ ->
                            zoom = zoom.transformed(
                                zoomChange, centroid.x - viewWidth / 2f, centroid.y - viewHeight / 2f,
                                pan.x, pan.y, viewWidth, viewHeight, contentWidth, contentHeight,
                            )
                        }
                    }
                    .pointerInput(image, size) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Scroll) continue
                                val change = event.changes.first()
                                zoom = zoom.transformed(
                                    WHEEL_ZOOM.pow(-change.scrollDelta.y),
                                    change.position.x - viewWidth / 2f, change.position.y - viewHeight / 2f,
                                    0f, 0f, viewWidth, viewHeight, contentWidth, contentHeight,
                                )
                                change.consume()
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offsetX
                        translationY = zoom.offsetY
                    },
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
        ) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.picture_viewer_close), tint = Color.White)
        }
    }
}

/** How much one step of a mouse wheel zooms. */
private const val WHEEL_ZOOM = 1.2f

/** The longest side the viewer draws: bigger pictures are read at a lower resolution. */
private const val MAX_SIDE = 4096

/** Decoded smaller where it is far bigger than that; an odd size that is in reach is kept whole. */
private fun decodePicture(bytes: ByteArray): ImageBitmap? = decodePictureWithin(bytes, MAX_SIDE)
