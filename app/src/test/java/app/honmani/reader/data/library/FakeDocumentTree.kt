package app.honmani.reader.data.library

/** A tree of folders in memory: [folders] maps a folder id to its entries. */
class FakeDocumentTree(
    private val folders: Map<String, List<TreeEntry>>,
    override val rootId: String = "root",
) : DocumentTree {
    val created = mutableMapOf<String, Pair<String, ByteArray?>>()
    val deleted = mutableListOf<String>()
    val listed = mutableListOf<String>()
    var refuseCreate = false

    /** The bytes of files that can be read, by id. */
    val contents = mutableMapOf<String, ByteArray>()

    override fun children(folderId: String): List<TreeEntry>? {
        listed += folderId
        return folders[folderId]
    }

    override fun handleOf(id: String): String = "content://tree/$id"

    override fun open(id: String): java.io.InputStream? = contents[id]?.inputStream()

    override fun createFile(folderId: String, mimeType: String, name: String): String? {
        if (refuseCreate) return null
        val handle = handleOf("$folderId/$name")
        created[handle] = mimeType to null
        return handle
    }

    override fun delete(handle: String) {
        deleted += handle
    }

    companion object {
        fun file(id: String) = TreeEntry(id, id.substringAfterLast('/'), isFolder = false)

        fun folder(id: String) = TreeEntry(id, id.substringAfterLast('/'), isFolder = true)
    }
}
