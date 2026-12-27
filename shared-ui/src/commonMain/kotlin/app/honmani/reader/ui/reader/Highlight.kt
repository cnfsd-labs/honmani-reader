package app.honmani.reader.ui.reader

/** A mark of [length] characters from the tap ([fromRubyBase]: from the start of the tapped ruby base; [back]: from so many characters
 * before it; [learning]: mark as Learning right away). */
data class Highlight(
    val lookupId: Long,
    val length: Int,
    val tapNumber: Int = 0,
    val fromRubyBase: Boolean = false,
    val learning: Boolean = false,
    val back: Int = 0,
)
