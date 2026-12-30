package app.honmani.reader.data.manga

import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.TreeEntry
import app.honmani.reader.data.library.idOf
import java.io.File

/**
 * The files of the chapters on this device: how much room they take, and deleting them, both the app's own and those
 * in a folder of the reader's. Only ever for chapters the reader chose and was asked about; what was read is kept.
 */
class MangaChapterFiles(private val store: MangaLibraryStore, private val openTree: (String) -> DocumentTree?) {
    /** The bytes the files of those chapters take; what cannot be looked up counts as nothing. Reads the folders. */
    fun size(seriesId: String, canonicalChapterKeys: Collection<String>): Long {
        val trees = Trees(keep = true)
        return chapters(seriesId, canonicalChapterKeys).sumOf { chapter ->
            if (chapter.isOwnFile) return@sumOf chapter.fileHandle?.let { File(it).length() } ?: 0L
            val (tree, id) = trees.find(chapter) ?: return@sumOf 0L
            val files = if (chapter.isArchive) {
                tree.children(chapter.sourceFolderId ?: tree.rootId).orEmpty().filter { it.id == id }
            } else {
                pagesOf(tree.children(id).orEmpty())
            }
            files.sumOf { it.size.coerceAtLeast(0L) }
        }
    }

    /** Deletes the files of those chapters. The result is how many could not be deleted; they stay on the shelf. */
    fun delete(seriesId: String, canonicalChapterKeys: Collection<String>): Int {
        val (own, others) = chapters(seriesId, canonicalChapterKeys).partition { it.isOwnFile }
        store.deleteFiles(seriesId, own.map { it.canonicalChapterKey })
        val trees = Trees(keep = false)
        val gone = others.filter { chapter ->
            val (tree, id) = trees.find(chapter) ?: return@filter false
            if (chapter.isArchive) tree.delete(tree.handleOf(id)) else deletePages(tree, id)
        }
        store.filesGone(seriesId, gone.map { it.canonicalChapterKey })
        return others.size - gone.size
    }

    private fun chapters(seriesId: String, keys: Collection<String>) =
        keys.mapNotNull { store.chapterOf(seriesId, it) }.filter { it.isDownloaded && it.fileHandle != null }

    /**
     * Takes the pages out of folder [id], and the folder with them only if nothing else is in it: a document provider
     * deletes a folder with all it holds, and the reader was asked about the chapter alone.
     */
    private fun deletePages(tree: DocumentTree, id: String): Boolean {
        val done = pagesOf(tree.children(id) ?: return false).count { !tree.delete(tree.handleOf(it.id)) } == 0
        if (done && id != tree.rootId && tree.children(id)?.isEmpty() == true) tree.delete(tree.handleOf(id))
        return done
    }

    /** The files of [entries] that make up a chapter. Beside other things a cover is the series', not a page. */
    private fun pagesOf(entries: List<TreeEntry>): List<TreeEntry> {
        val (chapter, rest) = entries.partition {
            !it.isFolder && (MangaArchive.isSupportedImageName(it.name) || MangaArchive.isComicInfoName(it.name) || it.name == NO_MEDIA)
        }
        return if (rest.isEmpty()) chapter else chapter.filter { MangaArchive.isSupportedImageName(it.name) && !MangaArchive.isCoverImageName(it.name) }
    }

    /** The reader's folders, opened once; with [keep] each folder in them is listed only once as well. */
    private inner class Trees(private val keep: Boolean) {
        private val folders = store.watchedFolders().associateBy { it.id }
        private val open = HashMap<String, DocumentTree?>()

        fun find(chapter: MangaChapter): Pair<DocumentTree, String>? {
            val folder = folders[chapter.watchedFolderId] ?: return null
            val tree = open.getOrPut(folder.id) { openTree(folder.treeHandle)?.let { if (keep) Listed(it) else it } } ?: return null
            return tree.idOf(chapter.fileHandle ?: return null, chapter.sourceFolderId)?.let { tree to it }
        }
    }

    private class Listed(private val tree: DocumentTree) : DocumentTree by tree {
        private val known = HashMap<String, List<TreeEntry>?>()
        override fun children(folderId: String) = known.getOrPut(folderId) { tree.children(folderId) }
    }

    private companion object {
        const val NO_MEDIA = ".nomedia"
    }
}
