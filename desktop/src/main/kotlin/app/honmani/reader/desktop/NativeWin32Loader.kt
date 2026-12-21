package app.honmani.reader.desktop

import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

/**
 * Extracts and loads the bundled Windows x64 JNI bridge (`honmani_win32.dll`).
 *
 * Degrades cleanly (`isAvailable = false`) on non-Windows platforms or when the native binary
 * is absent (for example during Linux JVM tests or smoke runs).
 */
object NativeWin32Loader {
    private const val TAG = "Honmani.win32"
    private const val DLL_NAME = "honmani_win32.dll"

    private val RESOURCE_PATHS = listOf(
        "/native/win32-x86-64/$DLL_NAME",
        "/native/win32-x64/$DLL_NAME",
    )

    val isWindows: Boolean = System.getProperty("os.name", "")
        .lowercase(Locale.ROOT)
        .contains("win")

    val isX64: Boolean = System.getProperty("os.arch", "")
        .lowercase(Locale.ROOT)
        .let { it == "amd64" || it == "x86_64" }

    @Volatile
    private var initialized = false

    @Volatile
    var isAvailable: Boolean = false
        private set

    @Volatile
    var unavailableReason: String? = null
        private set

    /** Attempts to load `honmani_win32.dll` once per JVM process. Safe to call repeatedly. */
    @Synchronized
    fun ensureLoaded(): Boolean {
        if (initialized) return isAvailable
        initialized = true

        if (!isWindows) {
            unavailableReason = "Native Win32 bridge is only available on Windows."
            return false
        }
        if (!isX64) {
            unavailableReason = "Native Win32 bridge requires Windows x64."
            return false
        }

        val loaded = tryLoadAdjacent() || tryLoadFromResources()
        if (!loaded) {
            if (unavailableReason == null) {
                unavailableReason = "Bundled $DLL_NAME not found."
            }
            return false
        }

        val initOk = try {
            NativeWin32Bridge.nativeInit()
        } catch (t: Throwable) {
            HonmaniLog.w(TAG, "Native Win32 bridge initialization failed", t)
            unavailableReason = "Native Win32 bridge initialization failed: ${t.message}"
            false
        }
        isAvailable = initOk
        if (!initOk && unavailableReason == null) {
            unavailableReason = "Native Win32 JNI method lookup failed."
        }
        return isAvailable
    }

    private fun tryLoadAdjacent(): Boolean {
        val candidates = buildList {
            System.getProperty("honmani.native.dir")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, DLL_NAME))
            }
            System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, DLL_NAME))
            }
        }
        for (file in candidates) {
            if (!file.isFile) continue
            try {
                System.load(file.absolutePath)
                HonmaniLog.i(TAG, "Loaded native bridge from ${file.absolutePath}")
                return true
            } catch (t: Throwable) {
                HonmaniLog.w(TAG, "Failed loading native bridge from ${file.absolutePath}", t)
                unavailableReason = t.message
            }
        }
        return false
    }

    private fun tryLoadFromResources(): Boolean {
        val loader = NativeWin32Loader::class.java
        val bytes = RESOURCE_PATHS.firstNotNullOfOrNull { path ->
            loader.getResourceAsStream(path)?.use { it.readBytes() }
        } ?: return false

        val expectedSha256 = sha256Hex(bytes)
        val hashPrefix = expectedSha256.take(16)
        val cacheDir = File(resolveNativeCacheRoot(), hashPrefix)
        cacheDir.mkdirs()
        val target = File(cacheDir, DLL_NAME)

        try {
            if (!target.isFile || fileSha256Hex(target) != expectedSha256) {
                val tmp = File.createTempFile("honmani_win32_", ".tmp", cacheDir)
                try {
                    tmp.writeBytes(bytes)
                    try {
                        Files.move(
                            tmp.toPath(),
                            target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE,
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                } finally {
                    if (tmp.exists()) tmp.delete()
                }
            }
            System.load(target.absolutePath)
            HonmaniLog.i(TAG, "Loaded extracted native bridge from ${target.absolutePath}")
            return true
        } catch (t: Throwable) {
            HonmaniLog.w(TAG, "Failed extracting or loading $DLL_NAME", t)
            unavailableReason = t.message
            return false
        }
    }

    private fun resolveNativeCacheRoot(): File {
        val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
        if (localAppData != null) {
            return File(File(localAppData, "Honmani"), "native")
        }
        return File(System.getProperty("java.io.tmpdir"), "honmani-native")
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun fileSha256Hex(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Throwable) {
        null
    }
}
