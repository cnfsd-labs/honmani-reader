package app.honmani.reader.platform

import java.io.InputStream

/** [input] unpacked from Zstandard, which newer Anki deck files are packed with. Closing it closes [input]. */
expect fun zstdStream(input: InputStream): InputStream
