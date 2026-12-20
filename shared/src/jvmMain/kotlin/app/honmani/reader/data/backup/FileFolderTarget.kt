package app.honmani.reader.data.backup

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Pure JVM [FolderTarget] backed by a directory [root] on the local filesystem. Compatible with
 * Android's `honmani-sync-<id>.zip` / `.part.zip` atomic replace protocol and rejects path
 * traversal and symlinks that escape [root].
 */
class FileFolderTarget(val root: File) : FolderTarget {
    private val rootPath: Path = root.toPath().toAbsolutePath().normalize()

    override fun grant(folder: String) {
        val dir = resolveFolder(folder)
        if (!Files.isDirectory(dir)) throw IOException("Not a directory: $folder")
        if (!Files.isReadable(dir) || !Files.isWritable(dir)) {
            throw IOException("Folder is not readable and writable: $folder")
        }
    }

    override fun release(folder: String) {
        // Local filesystem directories hold no persisted URI grant to release.
    }

    override fun find(folder: String, name: String): String? {
        val dir = requireDirectory(folder)
        val target = resolveChildName(dir, name)
        return if (Files.isRegularFile(target)) target.toString() else null
    }

    override fun create(folder: String, name: String): String {
        val dir = requireDirectory(folder)
        val initial = resolveChildName(dir, name)
        try {
            return Files.createFile(initial).toString()
        } catch (_: FileAlreadyExistsException) {
            // Like Android's DocumentsContract.createDocument, pick a free sibling name when one exists.
        }
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val suffix = if (dot > 0) name.substring(dot) else ""
        for (index in 1..MAX_UNIQUE_ATTEMPTS) {
            val candidate = resolveChildName(dir, "$stem-$index$suffix")
            try {
                return Files.createFile(candidate).toString()
            } catch (_: FileAlreadyExistsException) {
                continue
            }
        }
        throw IOException("Cannot create $name in $folder")
    }

    override fun open(file: String): OutputStream {
        val target = resolveFile(file)
        if (Files.isDirectory(target)) throw IOException("Cannot write to directory: $file")
        return Files.newOutputStream(
            target,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        )
    }

    override fun delete(file: String): Boolean {
        val target = resolveFile(file)
        if (Files.isDirectory(target)) return false
        Files.deleteIfExists(target)
        return !Files.exists(target)
    }

    override fun list(folder: String): List<FolderFile> {
        val dir = requireDirectory(folder)
        val realRoot = rootPath.toRealPath()
        val files = ArrayList<FolderFile>()
        Files.newDirectoryStream(dir).use { stream ->
            for (entry in stream) {
                if (!Files.isRegularFile(entry)) continue
                val realEntry = runCatching { entry.toRealPath() }.getOrNull() ?: continue
                if (!realEntry.startsWith(realRoot)) continue
                val normalized = entry.toAbsolutePath().normalize()
                files += FolderFile(
                    address = normalized.toString(),
                    name = entry.fileName.toString(),
                    size = Files.size(entry),
                    modified = Files.getLastModifiedTime(entry).toMillis(),
                )
            }
        }
        return files
    }

    override fun read(file: String): InputStream {
        val target = resolveFile(file)
        if (!Files.isRegularFile(target)) throw FileNotFoundException("Not a file: $file")
        return Files.newInputStream(target)
    }

    override fun canRename(file: String): Boolean = try {
        Files.isRegularFile(resolveFile(file))
    } catch (_: IOException) {
        false
    }

    override fun rename(file: String, name: String): String {
        val source = resolveFile(file)
        if (!Files.isRegularFile(source)) throw FileNotFoundException("Not a file: $file")
        val dir = source.parent ?: throw IOException("File has no parent directory: $file")
        val destination = resolveChildName(dir, name)
        if (Files.exists(destination)) throw IOException("Destination already exists: $name")
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination)
        }
        return destination.toString()
    }

    override fun displayName(folder: String): String? =
        runCatching { resolveFolder(folder).fileName?.toString() }.getOrNull()

    private fun requireDirectory(folder: String): Path {
        val dir = resolveFolder(folder)
        if (!Files.isDirectory(dir)) throw IOException("Cannot access folder: $folder")
        return dir
    }

    private fun resolveFolder(folder: String): Path {
        if ('\u0000' in folder) throw IOException("Invalid folder path")
        val candidate = if (folder.isEmpty() || folder == ".") {
            rootPath
        } else {
            val raw = runCatching { Path.of(folder) }.getOrElse { throw IOException("Invalid folder path: $folder", it) }
            (if (raw.isAbsolute) raw else rootPath.resolve(raw)).normalize()
        }
        if (!candidate.startsWith(rootPath)) {
            throw IOException("Folder lies outside target root: $folder")
        }
        if (Files.exists(rootPath) && Files.exists(candidate)) {
            val realRoot = rootPath.toRealPath()
            val realCandidate = candidate.toRealPath()
            if (!realCandidate.startsWith(realRoot)) {
                throw IOException("Folder escapes target root via symlink: $folder")
            }
        }
        return candidate
    }

    private fun resolveChildName(dir: Path, name: String): Path {
        if (name.isEmpty() || name == "." || name == ".." ||
            '/' in name || '\\' in name || '\u0000' in name
        ) {
            throw IOException("Invalid file name: $name")
        }
        val target = runCatching { dir.resolve(name).normalize() }
            .getOrElse { throw IOException("Invalid file name: $name", it) }
        if (target.parent != dir || !target.startsWith(rootPath)) {
            throw IOException("File lies outside folder: $name")
        }
        if (Files.exists(rootPath) && Files.exists(target)) {
            val realRoot = rootPath.toRealPath()
            val realTarget = target.toRealPath()
            if (!realTarget.startsWith(realRoot)) {
                throw IOException("File escapes target root via symlink: $name")
            }
        }
        return target
    }

    private fun resolveFile(file: String): Path {
        if (file.isEmpty() || '\u0000' in file) throw IOException("Invalid file path")
        val raw = runCatching { Path.of(file) }.getOrElse { throw IOException("Invalid file path: $file", it) }
        val candidate = (if (raw.isAbsolute) raw else rootPath.resolve(raw)).normalize()
        if (candidate == rootPath || !candidate.startsWith(rootPath)) {
            throw IOException("File lies outside target root: $file")
        }
        if (Files.exists(rootPath)) {
            val realRoot = rootPath.toRealPath()
            if (Files.exists(candidate)) {
                val realCandidate = candidate.toRealPath()
                if (realCandidate == realRoot || !realCandidate.startsWith(realRoot)) {
                    throw IOException("File escapes target root via symlink: $file")
                }
            } else {
                val parent = candidate.parent
                if (parent != null && Files.exists(parent) && !parent.toRealPath().startsWith(realRoot)) {
                    throw IOException("File parent escapes target root via symlink: $file")
                }
            }
        }
        return candidate
    }

    private companion object {
        const val MAX_UNIQUE_ATTEMPTS = 1_000
    }
}
