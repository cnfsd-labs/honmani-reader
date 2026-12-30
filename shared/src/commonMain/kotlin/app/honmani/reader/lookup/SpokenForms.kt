package app.honmani.reader.lookup

/**
 * Words written as they are spoken that no dictionary lists and no grammar undoes: いちんち (いちにち, one day) in the
 * first line of the sample story. Few and certain ones only: each is looked up as its usual form as well.
 */
object SpokenForms {
    private val USUAL = mapOf("いちんち" to "いちにち")

    /** [text] with a spoken word at its start in its usual form; null if it doesn't start with one. */
    fun usual(text: String): String? =
        USUAL.entries.firstOrNull { text.startsWith(it.key) }?.let { it.value + text.substring(it.key.length) }

    /** Whether [source] is a spoken word or goes on from one: the splitter, which knows none of them, has no say in it. */
    fun covers(source: String): Boolean = USUAL.keys.any(source::startsWith)

    /** Where the spoken word of [text] begins that the character at [index] is inside; null if there is none or it begins there. */
    fun startAround(text: String, index: Int): Int? = USUAL.keys.firstNotNullOfOrNull { word ->
        (index - word.length + 1 until index).firstOrNull { it >= 0 && text.startsWith(word, it) }
    }
}
