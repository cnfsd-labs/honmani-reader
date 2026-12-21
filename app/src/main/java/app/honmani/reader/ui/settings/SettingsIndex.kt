package app.honmani.reader.ui.settings

import androidx.annotation.StringRes
import app.honmani.reader.R

/**
 * A block of a group page, in the order it has on the page (the order of this list is the page's
 * order: `SettingsContent` shows `entries.filter { it.page == page }` and nothing else). A block is
 * one setting or a few that belong together; a search result jumps to the block that holds it.
 */
enum class SettingsRow(val page: SettingsPage) {
    // Reading
    READER(SettingsPage.READING),
    KEEP_PLAYING(SettingsPage.READING),
    PREVIOUS_SENTENCE(SettingsPage.READING),
    LOOKUP_TEXT_SIZE(SettingsPage.READING),
    LOOKUP_ANIMATION(SettingsPage.READING),
    PITCH(SettingsPage.READING),
    BOOK_COUNT(SettingsPage.READING),
    EXAMPLES(SettingsPage.READING),
    AI_EXPLAIN(SettingsPage.READING),
    SAMPLE_BOOKS(SettingsPage.READING),

    // Appearance
    ACCENT(SettingsPage.APPEARANCE),
    RANDOM_ACCENT(SettingsPage.APPEARANCE),
    SOUNDS(SettingsPage.APPEARANCE),
    ANIMATIONS(SettingsPage.APPEARANCE),
    COVER_DIFFICULTY(SettingsPage.APPEARANCE),
    WORD_FREQUENCY(SettingsPage.APPEARANCE),

    // Flashcards
    REVIEW(SettingsPage.FLASHCARDS),
    ANKI(SettingsPage.FLASHCARDS),
    VOICE(SettingsPage.FLASHCARDS),
    KNOWN_WORDS(SettingsPage.FLASHCARDS),

    // Goal and time
    DAILY_GOAL(SettingsPage.GOAL),
    DAY_START(SettingsPage.GOAL),
    READING_TIME(SettingsPage.GOAL),
    WIDGET(SettingsPage.GOAL),

    // Books and sync
    AUTO_IMPORT(SettingsPage.BOOKS),
    MOBILE_DATA(SettingsPage.BOOKS),
    WATCHED_FOLDER(SettingsPage.BOOKS),
    OCR_MODELS(SettingsPage.BOOKS),
    MANGA_OCR_MODELS(SettingsPage.BOOKS),
    MANGA_FOLDERS(SettingsPage.BOOKS),
    MIHON_AUTO_SYNC(SettingsPage.BOOKS),
    PROGRESS_SYNC(SettingsPage.BOOKS),

    // Backup
    BACKUP(SettingsPage.BACKUP),

    // Help and about
    HOW_IT_WORKS(SettingsPage.HELP),
    DIAGNOSTICS(SettingsPage.HELP),
    NETWORK(SettingsPage.HELP),
    ABOUT(SettingsPage.HELP),
    ;

    /** Book-server settings show only once a server is added. */
    fun isShown(hasCatalogs: Boolean): Boolean = hasCatalogs || (this != AUTO_IMPORT && this != MOBILE_DATA)
}

/**
 * Every setting a person might look for, once: where it lives ([page], and [row] for the block of a group
 * page), what it is called ([title]) and what it says about itself ([summary]). The rows of the screens
 * read their text from here and Settings search reads the same text, so the two cannot drift apart.
 *
 * [summary] is the line under the title, or, with [summaryInInfo], the text behind the row's ⓘ button.
 * [keywords] names a string of extra search words (synonyms, other names for it) that are never shown.
 * When [page] is a screen of its own (Anki, Voice, the reader's settings) the entry opens that screen; otherwise it
 * opens the group page and scrolls to its [row]. A [row] is where the entry is reached from: on the entry's page or on the group above it.
 */
enum class SettingsEntry(
    val page: SettingsPage,
    @StringRes val title: Int,
    @StringRes val summary: Int? = null,
    val row: SettingsRow? = null,
    @StringRes val keywords: Int? = null,
    val summaryInInfo: Boolean = false,
) {
    // Reading
    READER(
        SettingsPage.READER_SETTINGS, R.string.settings_reader, R.string.settings_reader_details,
        SettingsRow.READER, keywords = R.string.search_words_reader,
    ),
    KEEP_PLAYING(
        SettingsPage.READING, R.string.settings_keep_playing, R.string.settings_keep_playing_details,
        SettingsRow.KEEP_PLAYING, R.string.search_words_keep_playing, summaryInInfo = true,
    ),
    PREVIOUS_SENTENCE(
        SettingsPage.READING, R.string.settings_previous_sentence, R.string.settings_previous_sentence_details,
        SettingsRow.PREVIOUS_SENTENCE,
    ),
    LOOKUP_TEXT_SIZE(
        SettingsPage.READING, R.string.settings_lookup_text_size_label, R.string.settings_lookup_text_size_details,
        SettingsRow.LOOKUP_TEXT_SIZE,
    ),
    LOOKUP_ANIMATION(
        SettingsPage.READING, R.string.settings_lookup_animation, R.string.settings_lookup_animation_details,
        SettingsRow.LOOKUP_ANIMATION, summaryInInfo = true,
    ),
    PITCH(
        SettingsPage.READING, R.string.settings_show_pitch, R.string.settings_show_pitch_details,
        SettingsRow.PITCH, R.string.search_words_pitch,
    ),
    BOOK_COUNT(
        SettingsPage.READING, R.string.settings_show_book_count, R.string.settings_show_book_count_details,
        SettingsRow.BOOK_COUNT, summaryInInfo = true,
    ),
    EXAMPLES(
        SettingsPage.READING, R.string.settings_examples, R.string.settings_examples_details,
        SettingsRow.EXAMPLES, R.string.search_words_examples,
    ),
    AI_EXPLAIN(
        SettingsPage.AI_EXPLAIN, R.string.settings_ai_explain_title, R.string.settings_ai_explain_summary,
        SettingsRow.AI_EXPLAIN, R.string.search_words_ai_explain,
    ),
    SAMPLE_BOOKS(
        SettingsPage.READING, R.string.settings_sample_books, R.string.settings_sample_books_details,
        SettingsRow.SAMPLE_BOOKS,
    ),

    // The reader's own settings screen
    READER_COLOURS(SettingsPage.READER_SETTINGS, R.string.reader_settings_theme, keywords = R.string.search_words_colours),
    READER_FONT(SettingsPage.READER_SETTINGS, R.string.reader_settings_font, keywords = R.string.search_words_font),
    READER_BOOK_GOTHIC(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_book_gothic, R.string.reader_settings_book_gothic_details,
    ),
    READER_TEXT_SIZE(SettingsPage.READER_SETTINGS, R.string.settings_index_text_size, keywords = R.string.search_words_text_size),
    READER_LINE_SPACING(
        SettingsPage.READER_SETTINGS, R.string.settings_index_line_spacing, keywords = R.string.search_words_line_spacing,
    ),
    READER_DIRECTION(SettingsPage.READER_SETTINGS, R.string.reader_settings_direction, keywords = R.string.search_words_direction),
    READER_PAGE_TURNS(SettingsPage.READER_SETTINGS, R.string.reader_settings_page_turns, keywords = R.string.search_words_page_turns),
    READER_VERTICAL_PAGE_SNAP(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_vertical_page_snap,
        R.string.reader_settings_vertical_page_snap_details,
    ),
    READER_WORD_MARKS(SettingsPage.READER_SETTINGS, R.string.reader_settings_word_marks, keywords = R.string.search_words_word_marks),
    READER_FURIGANA(SettingsPage.READER_SETTINGS, R.string.reader_settings_furigana, keywords = R.string.search_words_furigana),
    READER_HIDE_KNOWN_FURIGANA(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_hide_known_furigana,
        R.string.reader_settings_hide_known_furigana_details,
    ),
    READER_TINT_ONE_UNKNOWN(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_tint_one_unknown,
        R.string.reader_settings_tint_one_unknown_details,
    ),
    READER_MARK_DUE(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_mark_due, R.string.reader_settings_mark_due_details,
    ),
    READER_PROGRESS(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_progress, R.string.reader_settings_progress_details,
    ),
    READER_PROGRESS_BAR(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_progress_bar, R.string.reader_settings_progress_bar_details,
    ),
    READER_KEEP_SCREEN_ON(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_keep_screen_on, keywords = R.string.search_words_keep_screen_on,
    ),
    READER_VOLUME_KEYS(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_volume_keys, R.string.reader_settings_volume_keys_details,
        keywords = R.string.search_words_volume_keys,
    ),
    READER_IMMERSIVE(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_immersive, R.string.reader_settings_immersive_details,
        keywords = R.string.search_words_immersive,
    ),
    READER_E_INK(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_eink, R.string.reader_settings_eink_details,
        keywords = R.string.search_words_e_ink,
    ),
    READER_EDGE_TAPS(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_edge_taps, R.string.reader_settings_edge_taps_details,
        keywords = R.string.search_words_edge_taps,
    ),
    READER_EDGE_FORWARD(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_edge_forward, R.string.reader_settings_edge_forward_details,
    ),
    READER_SELECTION_LOOKUP(
        SettingsPage.READER_SETTINGS, R.string.reader_settings_selection_lookup,
        R.string.reader_settings_selection_lookup_details,
    ),
    READER_CUSTOM_CSS(SettingsPage.READER_SETTINGS, R.string.reader_settings_custom_css),
    READER_ALL(SettingsPage.READER_SETTINGS, R.string.reader_settings_all, R.string.reader_settings_all_details),

    // Appearance
    ACCENT(SettingsPage.APPEARANCE, R.string.settings_accent, row = SettingsRow.ACCENT, keywords = R.string.search_words_accent),
    RANDOM_ACCENT(
        SettingsPage.APPEARANCE, R.string.settings_accent_random, R.string.settings_accent_random_details,
        SettingsRow.RANDOM_ACCENT, R.string.search_words_random_accent,
    ),
    SOUNDS(
        SettingsPage.APPEARANCE, R.string.settings_sounds, R.string.settings_sounds_details,
        SettingsRow.SOUNDS, R.string.search_words_sounds,
    ),
    ANIMATIONS(
        SettingsPage.APPEARANCE, R.string.settings_animations, R.string.settings_animations_details,
        SettingsRow.ANIMATIONS, R.string.search_words_animations,
    ),
    COVER_DIFFICULTY(
        SettingsPage.APPEARANCE, R.string.settings_cover_difficulty, R.string.settings_cover_difficulty_details,
        SettingsRow.COVER_DIFFICULTY,
    ),
    WORD_FREQUENCY(
        SettingsPage.APPEARANCE, R.string.settings_word_frequency, R.string.settings_word_frequency_details,
        SettingsRow.WORD_FREQUENCY,
    ),

    // Flashcards: the review settings
    NEW_PER_DAY(
        SettingsPage.FLASHCARDS, R.string.review_settings_new_per_day, R.string.review_settings_new_per_day_details,
        SettingsRow.REVIEW, R.string.search_words_new_per_day,
    ),
    REVIEWS_PER_DAY(
        SettingsPage.FLASHCARDS, R.string.review_settings_reviews_per_day, R.string.review_settings_reviews_per_day_details,
        SettingsRow.REVIEW, R.string.search_words_reviews_per_day,
    ),
    CARD_FRONT(SettingsPage.FLASHCARDS, R.string.review_settings_front, row = SettingsRow.REVIEW),
    SPEAKERS(
        SettingsPage.FLASHCARDS, R.string.review_settings_speakers, R.string.review_settings_speakers_details,
        SettingsRow.REVIEW,
    ),
    AUTO_PLAY(
        SettingsPage.FLASHCARDS, R.string.review_settings_auto_play, R.string.review_settings_auto_play_summary,
        SettingsRow.REVIEW,
    ),
    KNOWN_AFTER(
        SettingsPage.FLASHCARDS, R.string.review_settings_known_after, R.string.review_settings_known_after_details,
        SettingsRow.REVIEW, R.string.search_words_known_after,
    ),
    REVIEW_IN_PANEL(
        SettingsPage.FLASHCARDS, R.string.review_settings_in_panel, R.string.review_settings_in_panel_details,
        SettingsRow.REVIEW,
    ),
    SWIPE_BEFORE_REVEAL(
        SettingsPage.FLASHCARDS, R.string.review_settings_swipe_before_reveal,
        R.string.review_settings_swipe_before_reveal_details, SettingsRow.REVIEW,
    ),

    // Flashcards: Anki, voice, known words
    ANKI_CARDS(
        SettingsPage.FLASHCARDS, R.string.settings_anki_cards, R.string.settings_anki_cards_details,
        SettingsRow.ANKI, R.string.search_words_anki_cards,
    ),
    ANKI_DECK(SettingsPage.ANKI, R.string.anki_deck, R.string.anki_deck_details, keywords = R.string.search_words_deck),
    ANKI_CARD_TYPE(SettingsPage.ANKI, R.string.card_style, R.string.card_style_summary),
    ANKI_CUSTOM_NOTE_TYPE(SettingsPage.ANKI, R.string.custom_note_type),
    ANKI_SENTENCE_ENDS(SettingsPage.ANKI, R.string.sentence_ends),
    ANKI_KNOWN_FROM_ANKI(SettingsPage.ANKI, R.string.action_mark_known_from_anki, R.string.anki_known_summary),
    ANKI_AUDIOBOOK_SENTENCES(
        SettingsPage.ANKI, R.string.anki_audiobook_sentences, R.string.anki_audiobook_sentences_details,
    ),
    VOICE(SettingsPage.VOICE, R.string.settings_voice, R.string.settings_voice_details, SettingsRow.VOICE, R.string.search_words_card_audio),
    VOICE_CARD_AUDIO(SettingsPage.VOICE, R.string.settings_card_audio, keywords = R.string.search_words_card_audio),
    VOICE_SENTENCE_SPEED(SettingsPage.VOICE, R.string.sentence_speed, R.string.sentence_speed_details),
    VOICE_GOOGLE_KEY(
        SettingsPage.VOICE, R.string.google_key, R.string.google_key_summary, keywords = R.string.search_words_google_key,
    ),
    KNOWN_WORDS(
        SettingsPage.FLASHCARDS, R.string.known_title, R.string.known_card_details,
        SettingsRow.KNOWN_WORDS, R.string.search_words_known_words,
    ),
    DICTIONARIES(SettingsPage.DICTIONARIES, R.string.dictionaries_title, keywords = R.string.search_words_dictionaries),

    // Goal and time
    DAILY_GOAL(
        SettingsPage.GOAL, R.string.settings_daily_goal, R.string.settings_daily_goal_details,
        SettingsRow.DAILY_GOAL, R.string.search_words_daily_goal,
    ),
    DAY_START(SettingsPage.GOAL, R.string.settings_day_start, R.string.settings_day_start_summary, SettingsRow.DAY_START),
    READING_TIME(
        SettingsPage.GOAL, R.string.settings_count_lookup_time, R.string.settings_count_lookup_time_details,
        SettingsRow.READING_TIME, R.string.search_words_reading_time,
    ),
    WIDGET_HOURLY(
        SettingsPage.GOAL, R.string.settings_widget_hourly, R.string.settings_widget_hourly_details,
        SettingsRow.WIDGET, R.string.search_words_widget, summaryInInfo = true,
    ),

    // Books and sync
    AUTO_IMPORT(
        SettingsPage.BOOKS, R.string.settings_auto_import, R.string.catalog_auto_import_details,
        SettingsRow.AUTO_IMPORT, R.string.search_words_auto_import,
    ),
    MOBILE_DATA(
        SettingsPage.BOOKS, R.string.download_over_mobile_data, R.string.download_over_mobile_data_details,
        SettingsRow.MOBILE_DATA,
    ),
    WATCHED_FOLDER(
        SettingsPage.BOOKS, R.string.settings_watched_title, R.string.settings_watched_none,
        SettingsRow.WATCHED_FOLDER, R.string.search_words_watched_folder,
    ),
    OCR_MODELS(
        SettingsPage.OCR_MODELS, R.string.settings_ocr_models_title, R.string.settings_ocr_models_summary,
        SettingsRow.OCR_MODELS, R.string.search_words_ocr_models,
    ),
    MANGA_OCR_MODELS(
        SettingsPage.OCR_MODELS, R.string.settings_manga_ocr_models_title, R.string.settings_manga_ocr_models_summary,
        SettingsRow.MANGA_OCR_MODELS, R.string.search_words_manga_ocr_models,
    ),
    MANGA_FOLDERS(
        SettingsPage.BOOKS, R.string.settings_manga_folders_title, R.string.settings_manga_folders_summary,
        SettingsRow.MANGA_FOLDERS, R.string.search_words_manga_folders,
    ),
    MIHON_AUTO_SYNC(
        SettingsPage.BOOKS, R.string.settings_mihon_auto_sync_title, R.string.settings_mihon_auto_sync_summary,
        SettingsRow.MIHON_AUTO_SYNC, R.string.search_words_mihon_auto_sync,
    ),
    PROGRESS_SYNC(
        SettingsPage.BOOKS, R.string.sync_title, R.string.sync_summary,
        SettingsRow.PROGRESS_SYNC, R.string.search_words_progress_sync,
    ),

    // Backup
    BACKUP(
        SettingsPage.BACKUP, R.string.backup_title, R.string.backup_details,
        SettingsRow.BACKUP, R.string.search_words_backup,
    ),
    BACKUP_FOLDER(
        SettingsPage.BACKUP, R.string.backup_folder_title, R.string.backup_folder_summary, SettingsRow.BACKUP,
    ),
    SYNC_FOLDER(
        SettingsPage.BACKUP, R.string.sync_folder_title, R.string.sync_folder_summary,
        SettingsRow.BACKUP, R.string.search_words_sync_folder,
    ),
    EXPORT_LIBRARY(
        SettingsPage.BACKUP, R.string.library_export, R.string.library_export_backup_details, SettingsRow.BACKUP,
    ),

    // Help and about
    HOW_IT_WORKS(
        SettingsPage.HOW_IT_WORKS, R.string.how_title, R.string.settings_how_details,
        SettingsRow.HOW_IT_WORKS, keywords = R.string.search_words_how_it_works,
    ),
    DIAGNOSTICS(
        SettingsPage.HELP, R.string.action_share_diagnostics, R.string.settings_diagnostics_details,
        SettingsRow.DIAGNOSTICS, R.string.search_words_diagnostics,
    ),
    NETWORK_ACTIVITY(
        SettingsPage.NETWORK, R.string.network_activity_title, R.string.network_activity_summary,
        SettingsRow.NETWORK, keywords = R.string.search_words_network,
    ),
    ABOUT(SettingsPage.ABOUT, R.string.about_title, row = SettingsRow.ABOUT, keywords = R.string.search_words_about),
    ;

    /** Whether the setting is on screen: the book-server ones only once a server is added. */
    fun isShown(hasCatalogs: Boolean): Boolean = row?.isShown(hasCatalogs) ?: true
}
