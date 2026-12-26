package app.honmani.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformActions
import app.honmani.reader.sharedui.platform.toPng
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.summary_share_failed
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/** What [sharedPicture] draws, to send as a picture ([share]). */
class SharePicture internal constructor(
    internal val layer: GraphicsLayer,
    private val scope: CoroutineScope,
    private val actions: PlatformActions,
    private val container: HonmaniContainer,
) {
    /** Sends the picture as "honmani-[name].png"; says so if that did not work. */
    fun share(name: String) {
        scope.launch {
            try {
                val picture = layer.toImageBitmap()
                val file = withContext(Dispatchers.IO) {
                    File.createTempFile("honmani-$name-", ".png").apply { writeBytes(picture.toPng()) }
                }
                actions.shareOrSaveFile(file, "image/png", "honmani-$name.png")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                container.showMessage(getString(Res.string.summary_share_failed))
            }
        }
    }
}

@Composable
fun rememberSharePicture(): SharePicture {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val actions = LocalPlatformActions.current
    val container = LocalHonmaniContainer.current
    return remember(layer, scope, actions, container) { SharePicture(layer, scope, actions, container) }
}

/**
 * What is inside is what [picture] sends: recorded as it is drawn. [ground] is under it only in the picture, for
 * content that lets the page behind it through.
 */
fun Modifier.sharedPicture(picture: SharePicture, ground: Color? = null): Modifier = drawWithContent {
    picture.layer.record {
        if (ground != null) drawRect(ground)
        this@drawWithContent.drawContent()
    }
    if (ground == null) drawLayer(picture.layer) else drawContent()
}
