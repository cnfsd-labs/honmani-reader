package app.honmani.reader.data.library

/**
 * The book's title as a file name with its format's extension. ttu takes a text file's title from
 * its name, and picks its importer by extension.
 */
fun bookFileName(title: String, format: BookFormat): String {
    val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(100)
    return "${safeTitle.ifBlank { "book" }}.${format.extension}"
}
