package app.honmani.reader.desktop

import app.honmani.reader.data.fonts.FontCatalog
import app.honmani.reader.data.fonts.OwnFont
import app.honmani.reader.ui.reader.Navigation
import app.honmani.reader.ui.reader.READER_ORIGIN
import app.honmani.reader.ui.reader.ReaderPolicy
import app.honmani.reader.ui.reader.TtuAssetResolver
import app.honmani.reader.ui.reader.TtuLibrary
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * Pure JVM asset resolver for the desktop reader WebView2 origin (`https://appassets.androidplatform.net`).
 *
 * Mirrors Android's `TtuPathHandler`, `BookPathHandler`, and `FontPathHandler`:
 * - Serves bundled `assets/ttu/...` files from the classpath (`:shared:jvmProcessResources`)
 *   attaching [ReaderPolicy.contentSecurityPolicy] to every HTML document.
 * - Serves hashed library book files at `/honmani-books/<sha256>.(epub|txt)` from [booksDir].
 * - Serves catalog and own reader fonts at `/honmani-fonts/<fileName>` from [fontsDir].
 * - Rejects external origins with 403 and path traversal / null bytes / unknown paths with 404.
 */
class DesktopAssetServer(
    private val booksDir: File,
    private val fontsDir: File,
    private val resourceLoader: (String) -> ByteArray? = ::loadClasspathAsset,
) {
    /** HTTP-like asset reply returned to WebView2's `WebResourceRequested` handler. */
    data class AssetResponse(
        val status: Int,
        val mimeType: String,
        val cspHeader: String?,
        val body: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AssetResponse) return false
            return status == other.status &&
                mimeType == other.mimeType &&
                cspHeader == other.cspHeader &&
                body.contentEquals(other.body)
        }

        override fun hashCode(): Int {
            var result = status
            result = 31 * result + mimeType.hashCode()
            result = 31 * result + (cspHeader?.hashCode() ?: 0)
            result = 31 * result + body.contentHashCode()
            return result
        }
    }

    /** Resolves a full request URL from WebView2 into an [AssetResponse]. */
    fun handleRequest(rawUrl: String): AssetResponse {
        if (rawUrl.isBlank() || '\u0000' in rawUrl || '\\' in rawUrl) {
            return forbiddenResponse()
        }
        val uri = try {
            URI(rawUrl)
        } catch (_: URISyntaxException) {
            return forbiddenResponse()
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT)
        val validPort = uri.port == -1 || uri.port == 443
        if (scheme != "https" || host != ReaderPolicy.DEFAULT_DOMAIN || !validPort || uri.rawUserInfo != null) {
            return forbiddenResponse()
        }

        val rawPath = uri.rawPath.orEmpty()
        if (containsUnsafeTraversal(rawPath)) {
            return notFoundResponse()
        }
        val decodedPath = decodePathStrict(rawPath) ?: return notFoundResponse()
        if (containsUnsafeTraversal(decodedPath)) {
            return notFoundResponse()
        }

        return when {
            decodedPath.startsWith(TtuLibrary.BOOK_FILES_PATH) ->
                serveBook(decodedPath.removePrefix(TtuLibrary.BOOK_FILES_PATH))
            decodedPath.startsWith(TtuLibrary.FONT_FILES_PATH) ->
                serveFont(decodedPath.removePrefix(TtuLibrary.FONT_FILES_PATH))
            else ->
                serveTtuAsset(decodedPath)
        }
    }

    /** Loads all [ReaderPolicy.DOCUMENT_START_SCRIPTS] from the bundled classpath assets. */
    fun loadDocumentStartScripts(): List<String> =
        ReaderPolicy.DOCUMENT_START_SCRIPTS.mapNotNull { relativePath ->
            resourceLoader("assets/$relativePath")?.decodeToString()
        }

    private fun serveBook(relativeName: String): AssetResponse {
        if (!LIBRARY_FILE_NAME.matches(relativeName)) return notFoundResponse()
        val file = resolveStrictlyInside(booksDir, relativeName) ?: return notFoundResponse()
        val bytes = readFileSafely(file) ?: return notFoundResponse()
        return AssetResponse(
            status = 200,
            mimeType = "application/octet-stream",
            cspHeader = null,
            body = bytes,
        )
    }

    private fun serveFont(relativeName: String): AssetResponse {
        if (FontCatalog.byFileName(relativeName) == null && !OwnFont.isFileName(relativeName)) return notFoundResponse()
        val file = resolveStrictlyInside(fontsDir, relativeName) ?: return notFoundResponse()
        val bytes = readFileSafely(file) ?: return notFoundResponse()
        return AssetResponse(
            status = 200,
            mimeType = "font/ttf",
            cspHeader = null,
            body = bytes,
        )
    }

    private fun serveTtuAsset(path: String): AssetResponse {
        val resolved = TtuAssetResolver.resolve(path) ?: return notFoundResponse()
        val bytes = resourceLoader("assets/${resolved.assetPath}") ?: return notFoundResponse()
        val csp = if (resolved.mimeType == "text/html") {
            ReaderPolicy.contentSecurityPolicy(bytes.decodeToString())
        } else {
            null
        }
        val mime = if (resolved.mimeType == "text/html") "text/html; charset=utf-8" else resolved.mimeType
        return AssetResponse(
            status = 200,
            mimeType = mime,
            cspHeader = csp,
            body = bytes,
        )
    }

    private fun resolveStrictlyInside(dir: File, fileName: String): File? {
        if ('/' in fileName || '\\' in fileName || '\u0000' in fileName) return null
        return try {
            val rootCanonical = dir.canonicalFile
            val candidate = File(rootCanonical, fileName).canonicalFile
            if (candidate.parentFile == rootCanonical && candidate.isFile) candidate else null
        } catch (_: IOException) {
            null
        }
    }

    private fun readFileSafely(file: File): ByteArray? = try {
        file.readBytes()
    } catch (_: IOException) {
        null
    }

    companion object {
        const val START_URL = "$READER_ORIGIN/manage"

        private val LIBRARY_FILE_NAME = Regex("^[0-9a-f]{64}\\.(epub|txt)$")

        /** Evaluates a navigation URL against [ReaderPolicy.navigation]. */
        fun navigationDecision(rawUrl: String, isUserInitiated: Boolean): Navigation {
            if (rawUrl.isBlank() || '\u0000' in rawUrl) return Navigation.BLOCK
            val uri = try {
                URI(rawUrl)
            } catch (_: URISyntaxException) {
                return Navigation.BLOCK
            }
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val host = uri.host?.lowercase(Locale.ROOT)
            return ReaderPolicy.navigation(scheme, host, isUserInitiated)
        }

        fun notFoundResponse(): AssetResponse = AssetResponse(
            status = 404,
            mimeType = "text/plain; charset=utf-8",
            cspHeader = null,
            body = ByteArray(0),
        )

        fun forbiddenResponse(): AssetResponse = AssetResponse(
            status = 403,
            mimeType = "text/plain; charset=utf-8",
            cspHeader = null,
            body = ByteArray(0),
        )

        fun loadClasspathAsset(resourcePath: String): ByteArray? {
            val clean = resourcePath.trimStart('/')
            val loader = DesktopAssetServer::class.java.classLoader
                ?: Thread.currentThread().contextClassLoader
                ?: return null
            return loader.getResourceAsStream(clean)?.use { it.readBytes() }
        }

        private fun containsUnsafeTraversal(path: String): Boolean {
            if ('\u0000' in path || '\\' in path) return true
            val lower = path.lowercase(Locale.ROOT)
            if ("%00" in lower || "%5c" in lower || "%2f" in lower) return true
            return path.split('/').any { it == ".." || it == "." }
        }

        private fun decodePathStrict(rawPath: String): String? {
            if ('%' !in rawPath) return rawPath
            val out = ByteArrayOutputStream(rawPath.length)
            var i = 0
            while (i < rawPath.length) {
                val c = rawPath[i]
                if (c == '%') {
                    if (i + 2 >= rawPath.length) return null
                    val hi = rawPath[i + 1].digitToIntOrNull(16) ?: return null
                    val lo = rawPath[i + 2].digitToIntOrNull(16) ?: return null
                    val b = (hi shl 4) or lo
                    if (b == 0 || b == '/'.code || b == '\\'.code) return null
                    out.write(b)
                    i += 3
                } else {
                    out.write(c.toString().toByteArray(Charsets.UTF_8))
                    i++
                }
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
