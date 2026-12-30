package app.honmani.reader.ui.settings

import app.honmani.reader.sharedui.resources.search_words_note_type
import app.honmani.reader.sharedui.resources.search_words_retires
import app.honmani.reader.sharedui.resources.review_settings_retires_details
import app.honmani.reader.sharedui.resources.review_settings_retires
import app.honmani.reader.sharedui.resources.reader_settings_chapter_page
import app.honmani.reader.sharedui.resources.reader_settings_chapter_page_details
import app.honmani.reader.sharedui.resources.search_words_page_number
import app.honmani.reader.sharedui.resources.search_words_page_turn
import app.honmani.reader.data.manga.MangaTracking
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.about_title
import app.honmani.reader.sharedui.resources.action_mark_known_from_anki
import app.honmani.reader.sharedui.resources.action_share_diagnostics
import app.honmani.reader.sharedui.resources.anki_answers
import app.honmani.reader.sharedui.resources.anki_answers_details
import app.honmani.reader.sharedui.resources.anki_audiobook_sentences
import app.honmani.reader.sharedui.resources.anki_audiobook_sentences_details
import app.honmani.reader.sharedui.resources.anki_book_tag
import app.honmani.reader.sharedui.resources.anki_book_tag_details
import app.honmani.reader.sharedui.resources.anki_connect_details
import app.honmani.reader.sharedui.resources.anki_connect_title
import app.honmani.reader.sharedui.resources.anki_deck
import app.honmani.reader.sharedui.resources.anki_deck_details
import app.honmani.reader.sharedui.resources.anki_known_summary
import app.honmani.reader.sharedui.resources.anki_tags
import app.honmani.reader.sharedui.resources.anki_tags_details
import app.honmani.reader.sharedui.resources.backup_details
import app.honmani.reader.sharedui.resources.backup_folder_summary
import app.honmani.reader.sharedui.resources.backup_folder_title
import app.honmani.reader.sharedui.resources.backup_title
import app.honmani.reader.sharedui.resources.card_style
import app.honmani.reader.sharedui.resources.card_style_summary
import app.honmani.reader.sharedui.resources.catalog_auto_import_details
import app.honmani.reader.sharedui.resources.custom_note_type
import app.honmani.reader.sharedui.resources.dictionaries_title
import app.honmani.reader.sharedui.resources.download_over_mobile_data
import app.honmani.reader.sharedui.resources.download_over_mobile_data_details
import app.honmani.reader.sharedui.resources.google_key
import app.honmani.reader.sharedui.resources.google_key_summary
import app.honmani.reader.sharedui.resources.how_title
import app.honmani.reader.sharedui.resources.known_card_details
import app.honmani.reader.sharedui.resources.history_import_summary
import app.honmani.reader.sharedui.resources.history_import_title
import app.honmani.reader.sharedui.resources.known_title
import app.honmani.reader.sharedui.resources.library_export
import app.honmani.reader.sharedui.resources.library_export_backup_details
import app.honmani.reader.sharedui.resources.manga_display_title
import app.honmani.reader.sharedui.resources.network_activity_summary
import app.honmani.reader.sharedui.resources.network_activity_title
import app.honmani.reader.sharedui.resources.reader_settings_all
import app.honmani.reader.sharedui.resources.reader_settings_all_details
import app.honmani.reader.sharedui.resources.reader_settings_book_gothic
import app.honmani.reader.sharedui.resources.reader_settings_book_gothic_details
import app.honmani.reader.sharedui.resources.reader_settings_custom_css
import app.honmani.reader.sharedui.resources.reader_settings_direction
import app.honmani.reader.sharedui.resources.reader_settings_edge_forward
import app.honmani.reader.sharedui.resources.reader_settings_edge_forward_details
import app.honmani.reader.sharedui.resources.reader_settings_edge_taps
import app.honmani.reader.sharedui.resources.reader_settings_edge_taps_details
import app.honmani.reader.sharedui.resources.reader_settings_eink
import app.honmani.reader.sharedui.resources.reader_settings_eink_details
import app.honmani.reader.sharedui.resources.reader_settings_font
import app.honmani.reader.sharedui.resources.reader_settings_furigana
import app.honmani.reader.sharedui.resources.reader_settings_hide_known_furigana
import app.honmani.reader.sharedui.resources.reader_settings_hide_known_furigana_details
import app.honmani.reader.sharedui.resources.reader_settings_immersive
import app.honmani.reader.sharedui.resources.reader_settings_immersive_details
import app.honmani.reader.sharedui.resources.reader_settings_keep_screen_on
import app.honmani.reader.sharedui.resources.reader_settings_mark_due
import app.honmani.reader.sharedui.resources.reader_settings_mark_due_details
import app.honmani.reader.sharedui.resources.reader_settings_page_turn
import app.honmani.reader.sharedui.resources.reader_settings_page_turn_details
import app.honmani.reader.sharedui.resources.reader_settings_page_turns
import app.honmani.reader.sharedui.resources.reader_settings_progress
import app.honmani.reader.sharedui.resources.reader_settings_progress_bar
import app.honmani.reader.sharedui.resources.reader_settings_progress_bar_details
import app.honmani.reader.sharedui.resources.reader_settings_progress_details
import app.honmani.reader.sharedui.resources.reader_settings_selection_lookup
import app.honmani.reader.sharedui.resources.reader_settings_selection_lookup_details
import app.honmani.reader.sharedui.resources.reader_settings_theme
import app.honmani.reader.sharedui.resources.reader_settings_tint_one_unknown
import app.honmani.reader.sharedui.resources.reader_settings_tint_one_unknown_details
import app.honmani.reader.sharedui.resources.reader_settings_vertical_page_snap
import app.honmani.reader.sharedui.resources.reader_settings_vertical_page_snap_details
import app.honmani.reader.sharedui.resources.reader_settings_volume_keys
import app.honmani.reader.sharedui.resources.reader_settings_volume_keys_details
import app.honmani.reader.sharedui.resources.reader_settings_word_marks
import app.honmani.reader.sharedui.resources.recordings_pack_details
import app.honmani.reader.sharedui.resources.recordings_title
import app.honmani.reader.sharedui.resources.review_reminder
import app.honmani.reader.sharedui.resources.review_reminder_details
import app.honmani.reader.sharedui.resources.review_settings_auto_play
import app.honmani.reader.sharedui.resources.review_settings_auto_play_summary
import app.honmani.reader.sharedui.resources.review_settings_front
import app.honmani.reader.sharedui.resources.review_settings_in_panel
import app.honmani.reader.sharedui.resources.review_settings_in_panel_details
import app.honmani.reader.sharedui.resources.review_settings_known_after
import app.honmani.reader.sharedui.resources.review_settings_known_after_details
import app.honmani.reader.sharedui.resources.review_settings_manga_picture
import app.honmani.reader.sharedui.resources.review_settings_manga_picture_details
import app.honmani.reader.sharedui.resources.review_settings_new_order
import app.honmani.reader.sharedui.resources.review_settings_new_order_details
import app.honmani.reader.sharedui.resources.review_settings_new_per_day
import app.honmani.reader.sharedui.resources.review_settings_new_per_day_details
import app.honmani.reader.sharedui.resources.review_settings_new_starred_only
import app.honmani.reader.sharedui.resources.review_settings_new_starred_only_details
import app.honmani.reader.sharedui.resources.review_settings_new_twice
import app.honmani.reader.sharedui.resources.review_settings_new_twice_details
import app.honmani.reader.sharedui.resources.review_settings_reviews_per_day
import app.honmani.reader.sharedui.resources.review_settings_reviews_per_day_details
import app.honmani.reader.sharedui.resources.review_settings_speakers
import app.honmani.reader.sharedui.resources.review_settings_speakers_details
import app.honmani.reader.sharedui.resources.review_settings_swipe_before_reveal
import app.honmani.reader.sharedui.resources.review_settings_swipe_before_reveal_details
import app.honmani.reader.sharedui.resources.review_suspend
import app.honmani.reader.sharedui.resources.search_words_about
import app.honmani.reader.sharedui.resources.search_words_accent
import app.honmani.reader.sharedui.resources.search_words_accent_icon
import app.honmani.reader.sharedui.resources.search_words_ai_explain
import app.honmani.reader.sharedui.resources.search_words_ambience
import app.honmani.reader.sharedui.resources.search_words_animations
import app.honmani.reader.sharedui.resources.search_words_anki_answers
import app.honmani.reader.sharedui.resources.search_words_anki_cards
import app.honmani.reader.sharedui.resources.search_words_anki_tags
import app.honmani.reader.sharedui.resources.search_words_auto_import
import app.honmani.reader.sharedui.resources.search_words_backup
import app.honmani.reader.sharedui.resources.search_words_card_audio
import app.honmani.reader.sharedui.resources.search_words_card_front
import app.honmani.reader.sharedui.resources.search_words_colours
import app.honmani.reader.sharedui.resources.search_words_daily_goal
import app.honmani.reader.sharedui.resources.search_words_deck
import app.honmani.reader.sharedui.resources.search_words_diagnostics
import app.honmani.reader.sharedui.resources.search_words_dictionaries
import app.honmani.reader.sharedui.resources.search_words_direction
import app.honmani.reader.sharedui.resources.search_words_e_ink
import app.honmani.reader.sharedui.resources.search_words_edge_taps
import app.honmani.reader.sharedui.resources.search_words_examples
import app.honmani.reader.sharedui.resources.search_words_font
import app.honmani.reader.sharedui.resources.search_words_furigana
import app.honmani.reader.sharedui.resources.search_words_google_key
import app.honmani.reader.sharedui.resources.search_words_history_import
import app.honmani.reader.sharedui.resources.search_words_how_it_works
import app.honmani.reader.sharedui.resources.search_words_immersive
import app.honmani.reader.sharedui.resources.search_words_keep_playing
import app.honmani.reader.sharedui.resources.search_words_keep_screen_on
import app.honmani.reader.sharedui.resources.search_words_known_after
import app.honmani.reader.sharedui.resources.search_words_known_words
import app.honmani.reader.sharedui.resources.search_words_leave_out
import app.honmani.reader.sharedui.resources.search_words_line_spacing
import app.honmani.reader.sharedui.resources.search_words_manga_accent
import app.honmani.reader.sharedui.resources.search_words_manga_display
import app.honmani.reader.sharedui.resources.search_words_manga_folders
import app.honmani.reader.sharedui.resources.search_words_manga_ocr_models
import app.honmani.reader.sharedui.resources.search_words_manga_online_covers
import app.honmani.reader.sharedui.resources.search_words_manga_read_ahead
import app.honmani.reader.sharedui.resources.search_words_manga_server_places
import app.honmani.reader.sharedui.resources.search_words_manga_tracking
import app.honmani.reader.sharedui.resources.search_words_margins
import app.honmani.reader.sharedui.resources.search_words_mihon_auto_sync
import app.honmani.reader.sharedui.resources.search_words_network
import app.honmani.reader.sharedui.resources.search_words_new_order
import app.honmani.reader.sharedui.resources.search_words_new_per_day
import app.honmani.reader.sharedui.resources.search_words_new_twice
import app.honmani.reader.sharedui.resources.search_words_ocr_models
import app.honmani.reader.sharedui.resources.search_words_page_turns
import app.honmani.reader.sharedui.resources.search_words_pitch
import app.honmani.reader.sharedui.resources.search_words_progress_sync
import app.honmani.reader.sharedui.resources.search_words_random_accent
import app.honmani.reader.sharedui.resources.search_words_reader
import app.honmani.reader.sharedui.resources.search_words_reading_time
import app.honmani.reader.sharedui.resources.search_words_recordings
import app.honmani.reader.sharedui.resources.search_words_review_reminder
import app.honmani.reader.sharedui.resources.search_words_reviews_per_day
import app.honmani.reader.sharedui.resources.search_words_sounds
import app.honmani.reader.sharedui.resources.search_words_statistics
import app.honmani.reader.sharedui.resources.search_words_sync_folder
import app.honmani.reader.sharedui.resources.search_words_text_size
import app.honmani.reader.sharedui.resources.search_words_volume_keys
import app.honmani.reader.sharedui.resources.search_words_watched_folder
import app.honmani.reader.sharedui.resources.search_words_widget
import app.honmani.reader.sharedui.resources.search_words_word_marks
import app.honmani.reader.sharedui.resources.sentence_ends
import app.honmani.reader.sharedui.resources.sentence_speed
import app.honmani.reader.sharedui.resources.sentence_speed_details
import app.honmani.reader.sharedui.resources.settings_accent
import app.honmani.reader.sharedui.resources.settings_accent_icon
import app.honmani.reader.sharedui.resources.settings_accent_icon_details
import app.honmani.reader.sharedui.resources.settings_accent_random
import app.honmani.reader.sharedui.resources.settings_accent_random_details
import app.honmani.reader.sharedui.resources.settings_ai_explain_summary
import app.honmani.reader.sharedui.resources.settings_ai_explain_title
import app.honmani.reader.sharedui.resources.settings_ambience
import app.honmani.reader.sharedui.resources.settings_ambience_details
import app.honmani.reader.sharedui.resources.settings_animations
import app.honmani.reader.sharedui.resources.settings_animations_details
import app.honmani.reader.sharedui.resources.settings_anki_cards
import app.honmani.reader.sharedui.resources.settings_anki_cards_details
import app.honmani.reader.sharedui.resources.settings_auto_import
import app.honmani.reader.sharedui.resources.settings_card_audio
import app.honmani.reader.sharedui.resources.settings_count_lookup_time
import app.honmani.reader.sharedui.resources.settings_count_lookup_time_details
import app.honmani.reader.sharedui.resources.library_stacks
import app.honmani.reader.sharedui.resources.library_stacks_details
import app.honmani.reader.sharedui.resources.search_words_stacks
import app.honmani.reader.sharedui.resources.review_settings_remember
import app.honmani.reader.sharedui.resources.review_settings_remember_details
import app.honmani.reader.sharedui.resources.search_words_remember
import app.honmani.reader.sharedui.resources.review_settings_share
import app.honmani.reader.sharedui.resources.review_settings_share_details
import app.honmani.reader.sharedui.resources.search_words_share
import app.honmani.reader.sharedui.resources.review_settings_parameters
import app.honmani.reader.sharedui.resources.review_settings_parameters_standard
import app.honmani.reader.sharedui.resources.search_words_parameters
import app.honmani.reader.sharedui.resources.review_settings_longest
import app.honmani.reader.sharedui.resources.review_settings_longest_details
import app.honmani.reader.sharedui.resources.search_words_longest
import app.honmani.reader.sharedui.resources.settings_cover_difficulty
import app.honmani.reader.sharedui.resources.settings_cover_difficulty_details
import app.honmani.reader.sharedui.resources.settings_daily_goal
import app.honmani.reader.sharedui.resources.settings_daily_goal_details
import app.honmani.reader.sharedui.resources.settings_day_start
import app.honmani.reader.sharedui.resources.settings_day_start_summary
import app.honmani.reader.sharedui.resources.settings_deck_import
import app.honmani.reader.sharedui.resources.settings_deck_import_details
import app.honmani.reader.sharedui.resources.settings_diagnostics_details
import app.honmani.reader.sharedui.resources.settings_examples
import app.honmani.reader.sharedui.resources.settings_examples_details
import app.honmani.reader.sharedui.resources.settings_how_details
import app.honmani.reader.sharedui.resources.settings_index_line_spacing
import app.honmani.reader.sharedui.resources.settings_index_margins
import app.honmani.reader.sharedui.resources.settings_index_text_size
import app.honmani.reader.sharedui.resources.settings_keep_playing
import app.honmani.reader.sharedui.resources.settings_keep_playing_details
import app.honmani.reader.sharedui.resources.settings_leave_out_details
import app.honmani.reader.sharedui.resources.settings_lookup_animation
import app.honmani.reader.sharedui.resources.settings_lookup_animation_details
import app.honmani.reader.sharedui.resources.settings_lookup_text_size_details
import app.honmani.reader.sharedui.resources.settings_lookup_text_size_label
import app.honmani.reader.sharedui.resources.settings_manga_accent
import app.honmani.reader.sharedui.resources.settings_manga_accent_details
import app.honmani.reader.sharedui.resources.settings_manga_display_summary
import app.honmani.reader.sharedui.resources.settings_manga_folders_summary
import app.honmani.reader.sharedui.resources.settings_manga_folders_title
import app.honmani.reader.sharedui.resources.settings_manga_ocr_models_summary
import app.honmani.reader.sharedui.resources.settings_manga_ocr_models_title
import app.honmani.reader.sharedui.resources.settings_manga_online_covers_summary
import app.honmani.reader.sharedui.resources.settings_manga_online_covers_title
import app.honmani.reader.sharedui.resources.settings_manga_read_ahead_summary
import app.honmani.reader.sharedui.resources.settings_manga_read_ahead_title
import app.honmani.reader.sharedui.resources.settings_manga_server_places_summary
import app.honmani.reader.sharedui.resources.settings_manga_server_places_title
import app.honmani.reader.sharedui.resources.settings_manga_tracking_summary
import app.honmani.reader.sharedui.resources.settings_manga_tracking_title
import app.honmani.reader.sharedui.resources.settings_mihon_auto_sync_summary
import app.honmani.reader.sharedui.resources.settings_mihon_auto_sync_title
import app.honmani.reader.sharedui.resources.settings_ocr_models_summary
import app.honmani.reader.sharedui.resources.settings_ocr_models_title
import app.honmani.reader.sharedui.resources.settings_previous_sentence
import app.honmani.reader.sharedui.resources.settings_previous_sentence_details
import app.honmani.reader.sharedui.resources.settings_reader
import app.honmani.reader.sharedui.resources.settings_reader_details
import app.honmani.reader.sharedui.resources.settings_sample_books
import app.honmani.reader.sharedui.resources.settings_sample_books_details
import app.honmani.reader.sharedui.resources.settings_full_meanings
import app.honmani.reader.sharedui.resources.settings_full_meanings_details
import app.honmani.reader.sharedui.resources.settings_low_panel
import app.honmani.reader.sharedui.resources.settings_low_panel_details
import app.honmani.reader.sharedui.resources.search_words_low_panel
import app.honmani.reader.sharedui.resources.settings_show_book_count
import app.honmani.reader.sharedui.resources.settings_show_book_count_details
import app.honmani.reader.sharedui.resources.settings_show_pitch
import app.honmani.reader.sharedui.resources.settings_show_pitch_details
import app.honmani.reader.sharedui.resources.settings_sounds
import app.honmani.reader.sharedui.resources.settings_sounds_details
import app.honmani.reader.sharedui.resources.settings_statistics_details
import app.honmani.reader.sharedui.resources.settings_voice
import app.honmani.reader.sharedui.resources.settings_voice_details
import app.honmani.reader.sharedui.resources.settings_watched_none
import app.honmani.reader.sharedui.resources.settings_watched_title
import app.honmani.reader.sharedui.resources.settings_widget_hourly
import app.honmani.reader.sharedui.resources.settings_widget_hourly_details
import app.honmani.reader.sharedui.resources.settings_word_frequency
import app.honmani.reader.sharedui.resources.settings_word_frequency_details
import app.honmani.reader.sharedui.resources.stats_title
import app.honmani.reader.sharedui.resources.sync_folder_summary
import app.honmani.reader.sharedui.resources.sync_folder_title
import app.honmani.reader.sharedui.resources.sync_summary
import app.honmani.reader.sharedui.resources.sync_title
import org.jetbrains.compose.resources.StringResource

/**
 * A block of a group page, in the order it has on the page (the order of this list is the page's
 * order: `SettingsContent` shows `entries.filter { it.page == page }` and nothing else). A block is
 * one setting or a few that belong together; a search result jumps to the block that holds it.
 */
enum class SettingsRow(val page: SettingsPage) {
    // Reading
    READER(SettingsPage.READING),
    AMBIENCE(SettingsPage.READING),
    KEEP_PLAYING(SettingsPage.READING),
    PREVIOUS_SENTENCE(SettingsPage.READING),
    LOOKUP_TEXT_SIZE(SettingsPage.READING),
    LOOKUP_ANIMATION(SettingsPage.READING),
    LOW_PANEL(SettingsPage.READING),
    PITCH(SettingsPage.READING),
    FULL_MEANINGS(SettingsPage.READING),
    BOOK_COUNT(SettingsPage.READING),
    EXAMPLES(SettingsPage.READING),
    AI_EXPLAIN(SettingsPage.READING),
    SAMPLE_BOOKS(SettingsPage.READING),

    // Appearance
    ACCENT(SettingsPage.APPEARANCE),
    MANGA_ACCENT(SettingsPage.APPEARANCE),
    RANDOM_ACCENT(SettingsPage.APPEARANCE),
    ACCENT_ICON(SettingsPage.APPEARANCE),
    SOUNDS(SettingsPage.APPEARANCE),
    ANIMATIONS(SettingsPage.APPEARANCE),
    COVER_DIFFICULTY(SettingsPage.APPEARANCE),
    SHELF_STACKS(SettingsPage.APPEARANCE),
    WORD_FREQUENCY(SettingsPage.APPEARANCE),

    // Flashcards
    REVIEW(SettingsPage.FLASHCARDS),
    ANKI(SettingsPage.FLASHCARDS),
    ANKI_DECK_IMPORT(SettingsPage.FLASHCARDS),
    VOICE(SettingsPage.FLASHCARDS),
    KNOWN_WORDS(SettingsPage.FLASHCARDS),

    // Goal and time
    DAILY_GOAL(SettingsPage.GOAL),
    DAY_START(SettingsPage.GOAL),
    READING_TIME(SettingsPage.GOAL),
    WIDGET(SettingsPage.GOAL),

    // Books, manga and sync
    AUTO_IMPORT(SettingsPage.BOOKS),
    MOBILE_DATA(SettingsPage.BOOKS),
    WATCHED_FOLDER(SettingsPage.BOOKS),
    OCR_MODELS(SettingsPage.BOOKS),
    MANGA_OCR_MODELS(SettingsPage.BOOKS),
    MANGA_FOLDERS(SettingsPage.BOOKS),
    MIHON_AUTO_SYNC(SettingsPage.BOOKS),
    MANGA_DISPLAY(SettingsPage.BOOKS),
    MANGA_READ_AHEAD(SettingsPage.BOOKS),
    MANGA_ONLINE_COVERS(SettingsPage.BOOKS),
    MANGA_TRACKING(SettingsPage.BOOKS),
    MANGA_SERVER_PLACES(SettingsPage.BOOKS),
    PROGRESS_SYNC(SettingsPage.BOOKS),

    // Backup
    BACKUP(SettingsPage.BACKUP),

    // Help and about
    HOW_IT_WORKS(SettingsPage.HELP),
    DIAGNOSTICS(SettingsPage.HELP),
    NETWORK(SettingsPage.HELP),
    ABOUT(SettingsPage.HELP),
    ;

    /** Book-server settings show only once a server is added; a computer lacks what the phone's ones are about. */
    fun isShown(hasCatalogs: Boolean, isDesktop: Boolean): Boolean = when (this) {
        AUTO_IMPORT -> hasCatalogs
        MOBILE_DATA -> hasCatalogs && !isDesktop
        KEEP_PLAYING, WIDGET, DIAGNOSTICS, ACCENT_ICON -> !isDesktop
        MANGA_TRACKING -> MangaTracking.signInPage(isDesktop) != null
        else -> true
    }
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
    val title: StringResource,
    val summary: StringResource? = null,
    val row: SettingsRow? = null,
    val keywords: StringResource? = null,
    val summaryInInfo: Boolean = false,
) {
    // Reading
    READER(
        SettingsPage.READER_SETTINGS, Res.string.settings_reader, Res.string.settings_reader_details,
        SettingsRow.READER, keywords = Res.string.search_words_reader,
    ),
    KEEP_PLAYING(
        SettingsPage.READING, Res.string.settings_keep_playing, Res.string.settings_keep_playing_details,
        SettingsRow.KEEP_PLAYING, Res.string.search_words_keep_playing, summaryInInfo = true,
    ),
    AMBIENCE(
        SettingsPage.READING, Res.string.settings_ambience, Res.string.settings_ambience_details,
        SettingsRow.AMBIENCE, Res.string.search_words_ambience,
    ),
    PREVIOUS_SENTENCE(
        SettingsPage.READING, Res.string.settings_previous_sentence, Res.string.settings_previous_sentence_details,
        SettingsRow.PREVIOUS_SENTENCE,
    ),
    LOOKUP_TEXT_SIZE(
        SettingsPage.READING, Res.string.settings_lookup_text_size_label, Res.string.settings_lookup_text_size_details,
        SettingsRow.LOOKUP_TEXT_SIZE,
    ),
    LOOKUP_ANIMATION(
        SettingsPage.READING, Res.string.settings_lookup_animation, Res.string.settings_lookup_animation_details,
        SettingsRow.LOOKUP_ANIMATION, summaryInInfo = true,
    ),
    LOW_PANEL(
        SettingsPage.READING, Res.string.settings_low_panel, Res.string.settings_low_panel_details,
        SettingsRow.LOW_PANEL, Res.string.search_words_low_panel,
    ),
    PITCH(
        SettingsPage.READING, Res.string.settings_show_pitch, Res.string.settings_show_pitch_details,
        SettingsRow.PITCH, Res.string.search_words_pitch,
    ),
    FULL_MEANINGS(
        SettingsPage.READING, Res.string.settings_full_meanings, Res.string.settings_full_meanings_details, SettingsRow.FULL_MEANINGS,
    ),
    BOOK_COUNT(
        SettingsPage.READING, Res.string.settings_show_book_count, Res.string.settings_show_book_count_details,
        SettingsRow.BOOK_COUNT, summaryInInfo = true,
    ),
    EXAMPLES(
        SettingsPage.READING, Res.string.settings_examples, Res.string.settings_examples_details,
        SettingsRow.EXAMPLES, Res.string.search_words_examples,
    ),
    AI_EXPLAIN(
        SettingsPage.AI_EXPLAIN, Res.string.settings_ai_explain_title, Res.string.settings_ai_explain_summary,
        SettingsRow.AI_EXPLAIN, Res.string.search_words_ai_explain,
    ),
    SAMPLE_BOOKS(
        SettingsPage.READING, Res.string.settings_sample_books, Res.string.settings_sample_books_details,
        SettingsRow.SAMPLE_BOOKS,
    ),

    // The reader's own settings screen
    READER_COLOURS(SettingsPage.READER_SETTINGS, Res.string.reader_settings_theme, keywords = Res.string.search_words_colours),
    READER_FONT(SettingsPage.READER_SETTINGS, Res.string.reader_settings_font, keywords = Res.string.search_words_font),
    READER_BOOK_GOTHIC(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_book_gothic, Res.string.reader_settings_book_gothic_details,
    ),
    READER_TEXT_SIZE(SettingsPage.READER_SETTINGS, Res.string.settings_index_text_size, keywords = Res.string.search_words_text_size),
    READER_LINE_SPACING(
        SettingsPage.READER_SETTINGS, Res.string.settings_index_line_spacing, keywords = Res.string.search_words_line_spacing,
    ),
    READER_MARGINS(SettingsPage.READER_SETTINGS, Res.string.settings_index_margins, keywords = Res.string.search_words_margins),
    READER_DIRECTION(SettingsPage.READER_SETTINGS, Res.string.reader_settings_direction, keywords = Res.string.search_words_direction),
    READER_PAGE_TURNS(SettingsPage.READER_SETTINGS, Res.string.reader_settings_page_turns, keywords = Res.string.search_words_page_turns),
    READER_VERTICAL_PAGE_SNAP(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_vertical_page_snap,
        Res.string.reader_settings_vertical_page_snap_details,
    ),
    READER_WORD_MARKS(SettingsPage.READER_SETTINGS, Res.string.reader_settings_word_marks, keywords = Res.string.search_words_word_marks),
    READER_FURIGANA(SettingsPage.READER_SETTINGS, Res.string.reader_settings_furigana, keywords = Res.string.search_words_furigana),
    READER_HIDE_KNOWN_FURIGANA(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_hide_known_furigana,
        Res.string.reader_settings_hide_known_furigana_details,
    ),
    READER_TINT_ONE_UNKNOWN(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_tint_one_unknown,
        Res.string.reader_settings_tint_one_unknown_details,
    ),
    READER_MARK_DUE(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_mark_due, Res.string.reader_settings_mark_due_details,
    ),
    READER_PROGRESS(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_progress, Res.string.reader_settings_progress_details,
    ),
    READER_CHAPTER_PAGE(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_chapter_page, Res.string.reader_settings_chapter_page_details,
        keywords = Res.string.search_words_page_number,
    ),
    READER_PROGRESS_BAR(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_progress_bar, Res.string.reader_settings_progress_bar_details,
    ),
    READER_KEEP_SCREEN_ON(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_keep_screen_on, keywords = Res.string.search_words_keep_screen_on,
    ),
    READER_VOLUME_KEYS(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_volume_keys, Res.string.reader_settings_volume_keys_details,
        keywords = Res.string.search_words_volume_keys,
    ),
    READER_IMMERSIVE(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_immersive, Res.string.reader_settings_immersive_details,
        keywords = Res.string.search_words_immersive,
    ),
    READER_E_INK(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_eink, Res.string.reader_settings_eink_details,
        keywords = Res.string.search_words_e_ink,
    ),
    READER_EDGE_TAPS(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_edge_taps, Res.string.reader_settings_edge_taps_details,
        keywords = Res.string.search_words_edge_taps,
    ),
    READER_EDGE_FORWARD(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_edge_forward, Res.string.reader_settings_edge_forward_details,
    ),
    READER_PAGE_TURN(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_page_turn, Res.string.reader_settings_page_turn_details,
        keywords = Res.string.search_words_page_turn,
    ),
    READER_SELECTION_LOOKUP(
        SettingsPage.READER_SETTINGS, Res.string.reader_settings_selection_lookup,
        Res.string.reader_settings_selection_lookup_details,
    ),
    READER_CUSTOM_CSS(SettingsPage.READER_SETTINGS, Res.string.reader_settings_custom_css),
    READER_ALL(SettingsPage.READER_SETTINGS, Res.string.reader_settings_all, Res.string.reader_settings_all_details),

    // Appearance
    ACCENT(SettingsPage.APPEARANCE, Res.string.settings_accent, row = SettingsRow.ACCENT, keywords = Res.string.search_words_accent),
    MANGA_ACCENT(
        SettingsPage.APPEARANCE, Res.string.settings_manga_accent, Res.string.settings_manga_accent_details,
        SettingsRow.MANGA_ACCENT, Res.string.search_words_manga_accent,
    ),
    RANDOM_ACCENT(
        SettingsPage.APPEARANCE, Res.string.settings_accent_random, Res.string.settings_accent_random_details,
        SettingsRow.RANDOM_ACCENT, Res.string.search_words_random_accent,
    ),
    ACCENT_ICON(
        SettingsPage.APPEARANCE, Res.string.settings_accent_icon, Res.string.settings_accent_icon_details,
        SettingsRow.ACCENT_ICON, Res.string.search_words_accent_icon,
    ),
    SOUNDS(
        SettingsPage.APPEARANCE, Res.string.settings_sounds, Res.string.settings_sounds_details,
        SettingsRow.SOUNDS, Res.string.search_words_sounds,
    ),
    ANIMATIONS(
        SettingsPage.APPEARANCE, Res.string.settings_animations, Res.string.settings_animations_details,
        SettingsRow.ANIMATIONS, Res.string.search_words_animations,
    ),
    COVER_DIFFICULTY(
        SettingsPage.APPEARANCE, Res.string.settings_cover_difficulty, Res.string.settings_cover_difficulty_details,
        SettingsRow.COVER_DIFFICULTY,
    ),
    SHELF_STACKS(
        SettingsPage.APPEARANCE, Res.string.library_stacks, Res.string.library_stacks_details,
        SettingsRow.SHELF_STACKS, Res.string.search_words_stacks,
    ),
    WORD_FREQUENCY(
        SettingsPage.APPEARANCE, Res.string.settings_word_frequency, Res.string.settings_word_frequency_details,
        SettingsRow.WORD_FREQUENCY,
    ),

    // Flashcards: the review settings
    NEW_PER_DAY(
        SettingsPage.FLASHCARDS, Res.string.review_settings_new_per_day, Res.string.review_settings_new_per_day_details,
        SettingsRow.REVIEW, Res.string.search_words_new_per_day,
    ),
    REVIEWS_PER_DAY(
        SettingsPage.FLASHCARDS, Res.string.review_settings_reviews_per_day, Res.string.review_settings_reviews_per_day_details,
        SettingsRow.REVIEW, Res.string.search_words_reviews_per_day,
    ),
    NEW_STARRED_ONLY(
        SettingsPage.FLASHCARDS, Res.string.review_settings_new_starred_only, Res.string.review_settings_new_starred_only_details,
        SettingsRow.REVIEW,
    ),
    NEW_ORDER(
        SettingsPage.FLASHCARDS, Res.string.review_settings_new_order, Res.string.review_settings_new_order_details,
        SettingsRow.REVIEW, Res.string.search_words_new_order,
    ),
    NEW_TWICE(
        SettingsPage.FLASHCARDS, Res.string.review_settings_new_twice, Res.string.review_settings_new_twice_details,
        SettingsRow.REVIEW, Res.string.search_words_new_twice,
    ),
    REVIEW_REMINDER(
        SettingsPage.FLASHCARDS, Res.string.review_reminder, Res.string.review_reminder_details,
        SettingsRow.REVIEW, Res.string.search_words_review_reminder,
    ),
    CARD_FRONT(SettingsPage.FLASHCARDS, Res.string.review_settings_front, row = SettingsRow.REVIEW, keywords = Res.string.search_words_card_front),
    MANGA_PICTURE(
        SettingsPage.FLASHCARDS, Res.string.review_settings_manga_picture, Res.string.review_settings_manga_picture_details,
        SettingsRow.REVIEW,
    ),
    SPEAKERS(
        SettingsPage.FLASHCARDS, Res.string.review_settings_speakers, Res.string.review_settings_speakers_details,
        SettingsRow.REVIEW,
    ),
    AUTO_PLAY(
        SettingsPage.FLASHCARDS, Res.string.review_settings_auto_play, Res.string.review_settings_auto_play_summary,
        SettingsRow.REVIEW,
    ),
    REMEMBER(
        SettingsPage.FLASHCARDS, Res.string.review_settings_remember, Res.string.review_settings_remember_details,
        SettingsRow.REVIEW, Res.string.search_words_remember,
    ),
    RETENTION(
        SettingsPage.FLASHCARDS, Res.string.review_settings_share, Res.string.review_settings_share_details,
        SettingsRow.REVIEW, Res.string.search_words_share,
    ),
    FSRS_PARAMETERS(
        SettingsPage.FLASHCARDS, Res.string.review_settings_parameters, Res.string.review_settings_parameters_standard,
        SettingsRow.REVIEW, Res.string.search_words_parameters,
    ),
    LONGEST_GAP(
        SettingsPage.FLASHCARDS, Res.string.review_settings_longest, Res.string.review_settings_longest_details,
        SettingsRow.REVIEW, Res.string.search_words_longest,
    ),
    RETIRES(
        SettingsPage.FLASHCARDS, Res.string.review_settings_retires, Res.string.review_settings_retires_details,
        SettingsRow.REVIEW, Res.string.search_words_retires,
    ),
    KNOWN_AFTER(
        SettingsPage.FLASHCARDS, Res.string.review_settings_known_after, Res.string.review_settings_known_after_details,
        SettingsRow.REVIEW, Res.string.search_words_known_after,
    ),
    REVIEW_IN_PANEL(
        SettingsPage.FLASHCARDS, Res.string.review_settings_in_panel, Res.string.review_settings_in_panel_details,
        SettingsRow.REVIEW,
    ),
    SWIPE_BEFORE_REVEAL(
        SettingsPage.FLASHCARDS, Res.string.review_settings_swipe_before_reveal,
        Res.string.review_settings_swipe_before_reveal_details, SettingsRow.REVIEW,
    ),

    // Flashcards: Anki, voice, known words
    ANKI_CARDS(
        SettingsPage.FLASHCARDS, Res.string.settings_anki_cards, Res.string.settings_anki_cards_details,
        SettingsRow.ANKI, Res.string.search_words_anki_cards,
    ),
    ANKI_CONNECT(SettingsPage.ANKI, Res.string.anki_connect_title, Res.string.anki_connect_details),
    ANKI_DECK(SettingsPage.ANKI, Res.string.anki_deck, Res.string.anki_deck_details, keywords = Res.string.search_words_deck),
    ANKI_CARD_TYPE(SettingsPage.ANKI, Res.string.card_style, Res.string.card_style_summary),
    ANKI_CUSTOM_NOTE_TYPE(SettingsPage.ANKI, Res.string.custom_note_type, keywords = Res.string.search_words_note_type),
    ANKI_TAGS(SettingsPage.ANKI, Res.string.anki_tags, Res.string.anki_tags_details, keywords = Res.string.search_words_anki_tags),
    ANKI_BOOK_TAG(SettingsPage.ANKI, Res.string.anki_book_tag, Res.string.anki_book_tag_details),
    ANKI_SENTENCE_ENDS(SettingsPage.ANKI, Res.string.sentence_ends),
    ANKI_KNOWN_FROM_ANKI(SettingsPage.ANKI, Res.string.action_mark_known_from_anki, Res.string.anki_known_summary),
    ANKI_ANSWERS(SettingsPage.ANKI, Res.string.anki_answers, Res.string.anki_answers_details, keywords = Res.string.search_words_anki_answers),
    ANKI_AUDIOBOOK_SENTENCES(
        SettingsPage.ANKI, Res.string.anki_audiobook_sentences, Res.string.anki_audiobook_sentences_details,
    ),
    ANKI_DECK_IMPORT(
        SettingsPage.FLASHCARDS, Res.string.settings_deck_import, Res.string.settings_deck_import_details,
        SettingsRow.ANKI_DECK_IMPORT, Res.string.search_words_deck,
    ),
    VOICE(SettingsPage.VOICE, Res.string.settings_voice, Res.string.settings_voice_details, SettingsRow.VOICE, Res.string.search_words_card_audio),
    VOICE_CARD_AUDIO(SettingsPage.VOICE, Res.string.settings_card_audio, keywords = Res.string.search_words_card_audio),
    VOICE_RECORDINGS(SettingsPage.VOICE, Res.string.recordings_title, Res.string.recordings_pack_details, keywords = Res.string.search_words_recordings),
    VOICE_SENTENCE_SPEED(SettingsPage.VOICE, Res.string.sentence_speed, Res.string.sentence_speed_details),
    VOICE_GOOGLE_KEY(
        SettingsPage.VOICE, Res.string.google_key, Res.string.google_key_summary, keywords = Res.string.search_words_google_key,
    ),
    KNOWN_WORDS(
        SettingsPage.FLASHCARDS, Res.string.known_title, Res.string.known_card_details,
        SettingsRow.KNOWN_WORDS, Res.string.search_words_known_words,
    ),
    DICTIONARIES(SettingsPage.DICTIONARIES, Res.string.dictionaries_title, keywords = Res.string.search_words_dictionaries),

    // Goal and time
    DAILY_GOAL(
        SettingsPage.GOAL, Res.string.settings_daily_goal, Res.string.settings_daily_goal_details,
        SettingsRow.DAILY_GOAL, Res.string.search_words_daily_goal,
    ),
    DAY_START(SettingsPage.GOAL, Res.string.settings_day_start, Res.string.settings_day_start_summary, SettingsRow.DAY_START),
    READING_TIME(
        SettingsPage.GOAL, Res.string.settings_count_lookup_time, Res.string.settings_count_lookup_time_details,
        SettingsRow.READING_TIME, Res.string.search_words_reading_time,
    ),
    WIDGET_HOURLY(
        SettingsPage.GOAL, Res.string.settings_widget_hourly, Res.string.settings_widget_hourly_details,
        SettingsRow.WIDGET, Res.string.search_words_widget, summaryInInfo = true,
    ),

    // Books, manga and sync
    AUTO_IMPORT(
        SettingsPage.BOOKS, Res.string.settings_auto_import, Res.string.catalog_auto_import_details,
        SettingsRow.AUTO_IMPORT, Res.string.search_words_auto_import,
    ),
    MOBILE_DATA(
        SettingsPage.BOOKS, Res.string.download_over_mobile_data, Res.string.download_over_mobile_data_details,
        SettingsRow.MOBILE_DATA,
    ),
    WATCHED_FOLDER(
        SettingsPage.BOOKS, Res.string.settings_watched_title, Res.string.settings_watched_none,
        SettingsRow.WATCHED_FOLDER, Res.string.search_words_watched_folder,
    ),
    OCR_MODELS(
        SettingsPage.OCR_MODELS, Res.string.settings_ocr_models_title, Res.string.settings_ocr_models_summary,
        SettingsRow.OCR_MODELS, Res.string.search_words_ocr_models,
    ),
    MANGA_OCR_MODELS(
        SettingsPage.OCR_MODELS, Res.string.settings_manga_ocr_models_title, Res.string.settings_manga_ocr_models_summary,
        SettingsRow.MANGA_OCR_MODELS, Res.string.search_words_manga_ocr_models,
    ),
    MANGA_FOLDERS(
        SettingsPage.BOOKS, Res.string.settings_manga_folders_title, Res.string.settings_manga_folders_summary,
        SettingsRow.MANGA_FOLDERS, Res.string.search_words_manga_folders,
    ),
    MIHON_AUTO_SYNC(
        SettingsPage.BOOKS, Res.string.settings_mihon_auto_sync_title, Res.string.settings_mihon_auto_sync_summary,
        SettingsRow.MIHON_AUTO_SYNC, Res.string.search_words_mihon_auto_sync,
    ),
    MANGA_DISPLAY(
        SettingsPage.BOOKS, Res.string.manga_display_title, Res.string.settings_manga_display_summary,
        SettingsRow.MANGA_DISPLAY, Res.string.search_words_manga_display,
    ),
    MANGA_READ_AHEAD(
        SettingsPage.BOOKS, Res.string.settings_manga_read_ahead_title, Res.string.settings_manga_read_ahead_summary,
        SettingsRow.MANGA_READ_AHEAD, Res.string.search_words_manga_read_ahead,
    ),
    MANGA_ONLINE_COVERS(
        SettingsPage.BOOKS, Res.string.settings_manga_online_covers_title, Res.string.settings_manga_online_covers_summary,
        SettingsRow.MANGA_ONLINE_COVERS, Res.string.search_words_manga_online_covers,
    ),
    MANGA_TRACKING(
        SettingsPage.BOOKS, Res.string.settings_manga_tracking_title, Res.string.settings_manga_tracking_summary,
        SettingsRow.MANGA_TRACKING, Res.string.search_words_manga_tracking,
    ),
    MANGA_SERVER_PLACES(
        SettingsPage.BOOKS, Res.string.settings_manga_server_places_title, Res.string.settings_manga_server_places_summary,
        SettingsRow.MANGA_SERVER_PLACES, Res.string.search_words_manga_server_places,
    ),
    PROGRESS_SYNC(
        SettingsPage.BOOKS, Res.string.sync_title, Res.string.sync_summary,
        SettingsRow.PROGRESS_SYNC, Res.string.search_words_progress_sync,
    ),

    // Backup
    BACKUP(
        SettingsPage.BACKUP, Res.string.backup_title, Res.string.backup_details,
        SettingsRow.BACKUP, Res.string.search_words_backup,
    ),
    HISTORY_IMPORT(
        SettingsPage.BACKUP, Res.string.history_import_title, Res.string.history_import_summary,
        SettingsRow.BACKUP, Res.string.search_words_history_import,
    ),
    BACKUP_FOLDER(
        SettingsPage.BACKUP, Res.string.backup_folder_title, Res.string.backup_folder_summary, SettingsRow.BACKUP,
    ),
    SYNC_FOLDER(
        SettingsPage.BACKUP, Res.string.sync_folder_title, Res.string.sync_folder_summary,
        SettingsRow.BACKUP, Res.string.search_words_sync_folder,
    ),
    EXPORT_LIBRARY(
        SettingsPage.BACKUP, Res.string.library_export, Res.string.library_export_backup_details, SettingsRow.BACKUP,
    ),

    // Help and about
    HOW_IT_WORKS(
        SettingsPage.HOW_IT_WORKS, Res.string.how_title, Res.string.settings_how_details,
        SettingsRow.HOW_IT_WORKS, keywords = Res.string.search_words_how_it_works,
    ),
    /** Not settings, but what people from Anki search for: where to leave out a card, and the statistics. */
    LEAVE_OUT_CARD(
        SettingsPage.HOW_IT_WORKS, Res.string.review_suspend, Res.string.settings_leave_out_details,
        SettingsRow.HOW_IT_WORKS, keywords = Res.string.search_words_leave_out,
    ),
    STATISTICS(SettingsPage.MAIN, Res.string.stats_title, Res.string.settings_statistics_details, keywords = Res.string.search_words_statistics),
    DIAGNOSTICS(
        SettingsPage.HELP, Res.string.action_share_diagnostics, Res.string.settings_diagnostics_details,
        SettingsRow.DIAGNOSTICS, Res.string.search_words_diagnostics,
    ),
    NETWORK_ACTIVITY(
        SettingsPage.NETWORK, Res.string.network_activity_title, Res.string.network_activity_summary,
        SettingsRow.NETWORK, keywords = Res.string.search_words_network,
    ),
    ABOUT(SettingsPage.ABOUT, Res.string.about_title, row = SettingsRow.ABOUT, keywords = Res.string.search_words_about),
    ;

    /** Whether the setting is on screen: the book-server ones only once a server is added, and what the platform has. */
    fun isShown(hasCatalogs: Boolean, isDesktop: Boolean): Boolean = when (this) {
        READER_KEEP_SCREEN_ON, READER_VOLUME_KEYS, READER_IMMERSIVE, READER_ALL, ANKI_AUDIOBOOK_SENTENCES, ANKI_ANSWERS, REVIEW_REMINDER -> !isDesktop
        ANKI_CONNECT -> isDesktop
        else -> row?.isShown(hasCatalogs, isDesktop) ?: true
    }
}
