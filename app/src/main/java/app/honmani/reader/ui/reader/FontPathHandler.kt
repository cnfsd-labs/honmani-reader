package app.honmani.reader.ui.reader

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import app.honmani.reader.data.fonts.FontCatalog
import app.honmani.reader.data.fonts.OwnFont
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Serves downloaded reader fonts at [TtuLibrary.FONT_FILES_PATH] on the reader origin, where
 * ttu's `@font-face` rules for them point. Only catalog fonts and those the reader added are served.
 */
class FontPathHandler(private val fontsDir: File) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse {
        val file = path.takeIf { FontCatalog.byFileName(it) != null || OwnFont.isFileName(it) }?.let { File(fontsDir, it) }
        if (file == null || !file.isFile) {
            return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", BookPathHandler.NOSNIFF, ByteArrayInputStream(ByteArray(0)))
        }
        return WebResourceResponse("font/ttf", null, 200, "OK", BookPathHandler.NOSNIFF, file.inputStream())
    }
}
