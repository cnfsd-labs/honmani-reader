package app.honmani.reader.ui.settings

import androidx.annotation.StringRes
import app.honmani.reader.R

/**
 * The page Settings shows: the main list, a group of settings under it, or a screen under a group.
 * [parent] is where Back goes; the main list has none.
 *
 * [READER_SETTINGS] and [DICTIONARIES] are screens the caller of Settings shows over it: they name
 * where a search result lives, and are never the page Settings itself is on.
 */
enum class SettingsPage(@StringRes val title: Int, val parent: SettingsPage?) {
    MAIN(R.string.nav_settings, null),
    READING(R.string.settings_section_reading, MAIN),
    APPEARANCE(R.string.settings_section_appearance, MAIN),
    FLASHCARDS(R.string.settings_section_flashcards, MAIN),
    GOAL(R.string.settings_section_goal, MAIN),
    BOOKS(R.string.settings_section_books, MAIN),
    BACKUP(R.string.settings_section_data, MAIN),
    HELP(R.string.settings_section_help, MAIN),
    ANKI(R.string.settings_anki, FLASHCARDS),
    VOICE(R.string.settings_voice, FLASHCARDS),
    OCR_MODELS(R.string.settings_ocr_models_title, BOOKS),
    AI_EXPLAIN(R.string.settings_ai_explain_title, READING),
    HOW_IT_WORKS(R.string.how_title, HELP),
    NETWORK(R.string.network_activity_title, HELP),
    ABOUT(R.string.about_title, HELP),
    READER_SETTINGS(R.string.settings_reader, READING),
    DICTIONARIES(R.string.dictionaries_title, MAIN),
    ;

    /** The pages from the first group down to this one, for a path like "Flashcards › Anki"; empty for the main list. */
    fun trail(): List<SettingsPage> {
        val pages = ArrayDeque<SettingsPage>()
        var page: SettingsPage? = this
        while (page != null && page != MAIN) {
            pages.addFirst(page)
            page = page.parent
        }
        return pages
    }
}
