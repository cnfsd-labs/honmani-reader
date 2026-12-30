package app.honmani.reader.data.library

import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path

/**
 * Pure JVM [DocumentTree] backed by a directory [root] on the local filesystem. Document ids are
 * `/`‑separated paths relative to [root] (`""` for [root] itself), and opaque handles are
 * normalized absolute paths. Rejects path traversal and symlinks that escape [root].
 */
class FileDocumentTree(val root: File) : DocumentTree {
    private val rootPath: Path = root.toPath().toAbsolutePath().normalize()

    override val rootId: String = ""

    override fun children(folderId: String): List<TreeEntry>? {
        val dir = resolveInside(folderId) ?: return null
        if (!Files.isDirectory(dir)) return null
        val realRoot = runCatching { rootPath.toRealPath() }.getOrNull() ?: return null
        val realDir = runCatching { dir.toRealPath() }.getOrNull() ?: return null
        if (!realDir.startsWith(realRoot)) return null
        return try {
            Files.newDirectoryStream(dir).use { stream ->
                buildList {
                    for (entry in stream) {
                        val realEntry = runCatching { entry.toRealPath() }.getOrNull() ?: continue
                        if (!realEntry.startsWith(realRoot)) continue
                        val relative = rootPath.relativize(entry.toAbsolutePath().normalize())
                            .toString()
                            .replace('\\', '/')
                        val isDir = Files.isDirectory(entry)
                        val size = if (isDir) -1L else runCatching { Files.size(entry) }.getOrDefault(-1L)
                        val modified = runCatching { Files.getLastModifiedTime(entry).toMillis() }.getOrDefault(0L)
                        add(
                            TreeEntry(
                                id = relative,
                                name = entry.fileName.toString(),
                                isFolder = isDir,
                                size = size,
                                modified = modified,
                            ),
                        )
                    }
                }
            }
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Could not list a folder", e)
            null
        }
    }

    override fun handleOf(id: String): String {
        val resolved = resolveInside(id) ?: throw IllegalArgumentException("Invalid document id: $id")
        return resolved.toString()
    }

    override fun open(id: String): InputStream? {
        val file = resolveInside(id) ?: return null
        if (!Files.isRegularFile(file)) return null
        val realRoot = runCatching { rootPath.toRealPath() }.getOrNull() ?: return null
        val realFile = runCatching { file.toRealPath() }.getOrNull() ?: return null
        if (!realFile.startsWith(realRoot)) return null
        return try {
            Files.newInputStream(file)
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Could not read a file in the chosen folder", e)
            null
        }
    }

    override fun createFile(folderId: String, mimeType: String, name: String): String? {
        val dir = resolveInside(folderId) ?: return null
        if (!Files.isDirectory(dir)) return null
        val target = resolveChild(dir, name) ?: return null
        val realRoot = runCatching { rootPath.toRealPath() }.getOrNull() ?: return null
        val realDir = runCatching { dir.toRealPath() }.getOrNull() ?: return null
        if (!realDir.startsWith(realRoot)) return null
        return try {
            Files.createFile(target).toString()
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Could not create a file in the chosen folder", e)
            null
        }
    }

    override fun delete(handle: String): Boolean {
        try {
            if (handle.isEmpty() || '\u0000' in handle) return false
            val target = Path.of(handle).toAbsolutePath().normalize()
            if (target == rootPath || !target.startsWith(rootPath)) return false
            if (Files.exists(target)) {
                val realRoot = rootPath.toRealPath()
                val realParent = target.parent?.toRealPath() ?: return false
                if (!realParent.startsWith(realRoot)) return false
            }
            // A folder only if it is empty, else this throws.
            return Files.deleteIfExists(target)
        } catch (_: Exception) {
            return false
        }
    }

    private fun resolveInside(relativeId: String): Path? {
        if (relativeId.isEmpty()) return rootPath
        if ('\u0000' in relativeId || relativeId.startsWith("/") || relativeId.startsWith("\\")) return null
        val normalized = relativeId.replace('\\', '/')
        if (normalized.split('/').any { it == ".." }) return null
        val resolved = runCatching { rootPath.resolve(normalized).normalize() }.getOrNull() ?: return null
        if (!resolved.startsWith(rootPath)) return null
        return resolved
    }

    private fun resolveChild(dir: Path, name: String): Path? {
        if (name.isEmpty() || name == "." || name == ".." ||
            '/' in name || '\\' in name || '\u0000' in name
        ) {
            return null
        }
        val target = runCatching { dir.resolve(name).normalize() }.getOrNull() ?: return null
        if (target.parent != dir || !target.startsWith(rootPath)) return null
        return target
    }

    private companion object {
        const val TAG = "Honmani.library"
    }
}
