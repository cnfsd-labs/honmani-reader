package app.honmani.reader.ui.settings

import java.util.Locale
import org.jetbrains.compose.resources.StringResource

/**
 * Finds settings by what the person types. Every word typed has to match something about the setting,
 * and a match in the title beats one in the details or the hidden search words.
 */
object SettingsSearch {
    private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

    /** The lower-case words of [text], apostrophes dropped so "book's" is "books". */
    fun words(text: String): List<String> =
        text.lowercase(Locale.ROOT).replace("'", "").replace("’", "").split(NOT_WORD).filter { it.isNotEmpty() }

    /**
     * The [entries] that match [query], best first (ties keep the order of [entries]). [text] turns a string
     * resource into its text. A blank query matches nothing.
     */
    fun search(
        query: String,
        text: (StringResource) -> String,
        entries: List<SettingsEntry> = SettingsEntry.entries,
    ): List<SettingsEntry> {
        val tokens = words(query)
        if (tokens.isEmpty()) return emptyList()
        return entries
            .mapNotNull { entry -> score(tokens, entry, text)?.let { entry to it } }
            .sortedBy { it.second } // stable: equal scores stay in the order of the list
            .map { it.first }
    }

    /** Lower is better; null when a word of the query matches nothing. */
    private fun score(tokens: List<String>, entry: SettingsEntry, text: (StringResource) -> String): Int? {
        val title = words(text(entry.title))
        val keywords = entry.keywords?.let { words(text(it)) }.orEmpty()
        val trail = entry.page.trail().flatMap { words(text(it.title)) }
        val summary = entry.summary?.let { words(text(it)) }.orEmpty()
        var total = 0
        for (token in tokens) {
            // "decks" finds "deck".
            val forms = if (token.length > 3 && token.endsWith("s")) listOf(token, token.dropLast(1)) else listOf(token)
            total += tier(forms, title, keywords, trail, summary) ?: return null
        }
        return total
    }

    private fun tier(forms: List<String>, title: List<String>, keywords: List<String>, trail: List<String>, summary: List<String>): Int? {
        fun starts(words: List<String>) = words.any { word -> forms.any { word.startsWith(it) } }
        // Inside a word only from three letters on: "ru" would find half the list.
        fun inside(words: List<String>) = words.any { word -> forms.any { it.length >= 3 && it in word } }
        return when {
            starts(title) -> 0
            inside(title) -> 1
            starts(keywords) -> 2
            starts(trail) -> 3
            starts(summary) -> 4
            inside(keywords) || inside(summary) -> 5
            else -> null
        }
    }
}
