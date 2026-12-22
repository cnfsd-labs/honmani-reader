package app.honmani.reader.ui.settings

import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.about_title
import app.honmani.reader.sharedui.resources.dictionaries_title
import app.honmani.reader.sharedui.resources.how_title
import app.honmani.reader.sharedui.resources.nav_settings
import app.honmani.reader.sharedui.resources.network_activity_title
import app.honmani.reader.sharedui.resources.settings_ai_explain_title
import app.honmani.reader.sharedui.resources.settings_anki
import app.honmani.reader.sharedui.resources.settings_ocr_page_title
import app.honmani.reader.sharedui.resources.settings_reader
import app.honmani.reader.sharedui.resources.settings_section_appearance
import app.honmani.reader.sharedui.resources.settings_section_books
import app.honmani.reader.sharedui.resources.settings_section_data
import app.honmani.reader.sharedui.resources.settings_section_flashcards
import app.honmani.reader.sharedui.resources.settings_section_goal
import app.honmani.reader.sharedui.resources.settings_section_help
import app.honmani.reader.sharedui.resources.settings_section_reading
import app.honmani.reader.sharedui.resources.settings_voice
import org.jetbrains.compose.resources.StringResource

/**
 * The page Settings shows: the main list, a group of settings under it, or a screen under a group.
 * [parent] is where Back goes; the main list has none.
 *
 * [READER_SETTINGS] and [DICTIONARIES] are screens the caller of Settings shows over it: they name
 * where a search result lives, and are never the page Settings itself is on.
 */
enum class SettingsPage(val title: StringResource, val parent: SettingsPage?) {
    MAIN(Res.string.nav_settings, null),
    READING(Res.string.settings_section_reading, MAIN),
    APPEARANCE(Res.string.settings_section_appearance, MAIN),
    FLASHCARDS(Res.string.settings_section_flashcards, MAIN),
    GOAL(Res.string.settings_section_goal, MAIN),
    BOOKS(Res.string.settings_section_books, MAIN),
    BACKUP(Res.string.settings_section_data, MAIN),
    HELP(Res.string.settings_section_help, MAIN),
    ANKI(Res.string.settings_anki, FLASHCARDS),
    VOICE(Res.string.settings_voice, FLASHCARDS),
    OCR_MODELS(Res.string.settings_ocr_page_title, BOOKS),
    AI_EXPLAIN(Res.string.settings_ai_explain_title, READING),
    HOW_IT_WORKS(Res.string.how_title, HELP),
    NETWORK(Res.string.network_activity_title, HELP),
    ABOUT(Res.string.about_title, HELP),
    READER_SETTINGS(Res.string.settings_reader, READING),
    DICTIONARIES(Res.string.dictionaries_title, MAIN),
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
