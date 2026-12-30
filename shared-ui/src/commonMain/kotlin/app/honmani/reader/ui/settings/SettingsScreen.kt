package app.honmani.reader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.library.SampleBook
import app.honmani.reader.data.opds.OpdsCatalog
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.customAccentColor
import app.honmani.reader.sharedui.ai.AiSettingsSection
import app.honmani.reader.sharedui.manga.MangaDisplaySheet
import app.honmani.reader.sharedui.manga.MangaFolderRow
import app.honmani.reader.sharedui.manga.MangaOnlineCoversSwitch
import app.honmani.reader.sharedui.manga.MangaTrackingRow
import app.honmani.reader.sharedui.manga.rememberMangaFolderAdder
import app.honmani.reader.sharedui.ocr.OcrModelsCard
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.platformDynamicColorScheme
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.accent_amber
import app.honmani.reader.sharedui.resources.accent_blue
import app.honmani.reader.sharedui.resources.accent_custom
import app.honmani.reader.sharedui.resources.accent_custom_hue
import app.honmani.reader.sharedui.resources.accent_green
import app.honmani.reader.sharedui.resources.accent_indigo
import app.honmani.reader.sharedui.resources.accent_orange
import app.honmani.reader.sharedui.resources.accent_pink
import app.honmani.reader.sharedui.resources.accent_purple
import app.honmani.reader.sharedui.resources.accent_red
import app.honmani.reader.sharedui.resources.accent_slate
import app.honmani.reader.sharedui.resources.accent_system
import app.honmani.reader.sharedui.resources.accent_teal
import app.honmani.reader.sharedui.resources.action_clear
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.catalog_auto_import_details
import app.honmani.reader.sharedui.resources.dictionaries_title
import app.honmani.reader.sharedui.resources.ic_add_card
import app.honmani.reader.sharedui.resources.ic_cloud
import app.honmani.reader.sharedui.resources.ic_export
import app.honmani.reader.sharedui.resources.ic_open_book
import app.honmani.reader.sharedui.resources.ic_palette
import app.honmani.reader.sharedui.resources.ic_translate
import app.honmani.reader.sharedui.resources.ic_tune
import app.honmani.reader.sharedui.resources.sample_books_hint
import app.honmani.reader.sharedui.resources.settings_about_details
import app.honmani.reader.sharedui.resources.settings_ai_explain_status_on
import app.honmani.reader.sharedui.resources.settings_ai_explain_summary
import app.honmani.reader.sharedui.resources.settings_ai_explain_title
import app.honmani.reader.sharedui.resources.settings_appearance_summary
import app.honmani.reader.sharedui.resources.settings_backup_summary
import app.honmani.reader.sharedui.resources.settings_books_summary
import app.honmani.reader.sharedui.resources.settings_dictionaries_installed
import app.honmani.reader.sharedui.resources.settings_dictionaries_none
import app.honmani.reader.sharedui.resources.settings_flashcards_summary
import app.honmani.reader.sharedui.resources.settings_goal_summary
import app.honmani.reader.sharedui.resources.settings_heading_anki
import app.honmani.reader.sharedui.resources.settings_heading_books
import app.honmani.reader.sharedui.resources.settings_heading_colours
import app.honmani.reader.sharedui.resources.settings_heading_lookup
import app.honmani.reader.sharedui.resources.settings_heading_motion_sound
import app.honmani.reader.sharedui.resources.settings_heading_open_book
import app.honmani.reader.sharedui.resources.settings_heading_shown
import app.honmani.reader.sharedui.resources.settings_heading_voice_words
import app.honmani.reader.sharedui.resources.settings_help_summary
import app.honmani.reader.sharedui.resources.settings_manga_folders_add
import app.honmani.reader.sharedui.resources.settings_manga_ocr_cache_size
import app.honmani.reader.sharedui.resources.settings_manga_ocr_cache_title
import app.honmani.reader.sharedui.resources.settings_ocr_page_title
import app.honmani.reader.sharedui.resources.settings_ocr_status_installed
import app.honmani.reader.sharedui.resources.settings_reading_summary
import app.honmani.reader.sharedui.resources.settings_sample_books
import app.honmani.reader.sharedui.resources.settings_section_appearance
import app.honmani.reader.sharedui.resources.settings_section_books
import app.honmani.reader.sharedui.resources.settings_section_data
import app.honmani.reader.sharedui.resources.settings_section_flashcards
import app.honmani.reader.sharedui.resources.settings_section_goal
import app.honmani.reader.sharedui.resources.settings_section_help
import app.honmani.reader.sharedui.resources.settings_section_reading
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.decks.DeckImportRow
import app.honmani.reader.ui.dictionaries.DictionariesScreen
import app.honmani.reader.ui.known.KnownWordsSettingsRow
import app.honmani.reader.ui.theme.readableOn
import app.honmani.reader.ui.words.HowItWorksScreen
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings: a search field and a list of groups (reading, appearance, dictionaries, flashcards, goal and
 * time, books and sync, backup, help and about), each opening its own page; Back from a page returns to the
 * list. What a page holds is [SettingsRow] and what can be searched is [SettingsEntry]: both are declared
 * once in `SettingsIndex.kt`.
 */
@Composable
fun SettingsScreen(
    bottomBar: @Composable () -> Unit,
    onOpenReaderSettings: () -> Unit,
    /** Shares what the reader page logged; only where [SettingsRow.DIAGNOSTICS] is shown. */
    onShareDiagnostics: () -> Unit = {},
    /** Counts taps on the Settings tab while it is open: each one returns to the main list, and there starts the search. */
    resetToMain: Int = 0,
    /** The Dictionaries screen, kept by the caller so a lookup without dictionaries can open it. */
    showingDictionaries: Boolean = false,
    onShowDictionaries: (Boolean) -> Unit = {},
    /** The Anki page, kept by the caller so "Open card settings" can open it. */
    showingAnkiSettings: Boolean = false,
    onShowAnkiSettings: (Boolean) -> Unit = {},
    /** Adds a sample book to the library (if it isn't there) and opens it. */
    onOpenSample: (SampleBook) -> Unit = {},
    /** The Progress tab, where the statistics are: people search for them here. */
    onOpenProgress: () -> Unit = {},
) {
    val container = LocalHonmaniContainer.current
    val catalogs by container.opdsRepository.catalogs.collectAsStateWithLifecycle(emptyList())
    val dictionaries by container.dictionaryRepository.dictionaries.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val version = container.appVersion
    var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    // The block a search result asked for: the page opens scrolled to it.
    var scrollTo by rememberSaveable { mutableStateOf<SettingsRow?>(null) }
    // The very setting, for a block with many.
    var sought by remember { mutableStateOf<StringResource?>(null) }
    // Back from a screen a page opened, the page stands where it was left.
    val places = rememberSaveableStateHolder()
    val firstReset = remember { resetToMain }
    var searchTaps by remember { mutableStateOf(0) }
    // The tap has closed these already when the effect below runs.
    val covered = showingDictionaries || showingAnkiSettings
    val wasCovered = remember { booleanArrayOf(covered) }
    LaunchedEffect(resetToMain) {
        if (resetToMain != firstReset) {
            if (page == SettingsPage.MAIN && !wasCovered[0]) searchTaps++
            scrollTo = null
            page = SettingsPage.MAIN
        }
    }
    LaunchedEffect(covered) { wasCovered[0] = covered }
    val back = {
        scrollTo = null
        sought = null
        page = page.parent ?: SettingsPage.MAIN
    }
    if (showingAnkiSettings) {
        AnkiSettingsScreen(
            onBack = {
                onShowAnkiSettings(false)
                if (page == SettingsPage.ANKI) back()
            },
        )
        return
    }
    if (showingDictionaries) {
        DictionariesScreen(onBack = { onShowDictionaries(false) })
        return
    }
    when (page) {
        SettingsPage.ABOUT -> {
            AboutScreen(version, onBack = back)
            return
        }
        SettingsPage.HOW_IT_WORKS -> {
            HowItWorksScreen(onBack = back)
            return
        }
        SettingsPage.NETWORK -> {
            NetworkActivityScreen(onBack = back)
            return
        }
        SettingsPage.ANKI -> {
            CompositionLocalProvider(LocalSoughtSetting provides sought) { AnkiSettingsScreen(onBack = back) }
            return
        }
        SettingsPage.VOICE -> {
            CompositionLocalProvider(LocalSoughtSetting provides sought) { VoiceSettingsScreen(onBack = back) }
            return
        }
        SettingsPage.OCR_MODELS -> {
            CompositionLocalProvider(LocalSoughtSetting provides sought) { OcrModelsSettingsScreen(onBack = back) }
            return
        }
        SettingsPage.AI_EXPLAIN -> {
            CompositionLocalProvider(LocalSoughtSetting provides sought) { AiSettingsSubScreen(onBack = back) }
            return
        }
        else -> Unit
    }
    // Back from a group returns to the list; from the list it is the caller's.
    PlatformBackHandler(enabled = page != SettingsPage.MAIN, onBack = back)
    CompositionLocalProvider(LocalSoughtSetting provides sought) { places.SaveableStateProvider(page) { SettingsContent(
        page = page,
        searchTaps = searchTaps,
        scrollTo = scrollTo,
        onBack = back,
        onOpenPage = {
            scrollTo = null
            sought = null
            places.removeState(it)
            page = it
        },
        onOpenEntry = { entry ->
            places.removeState(entry.page)
            if (entry == SettingsEntry.STATISTICS) onOpenProgress() else when (entry.page) {
                // Screens the caller shows over Settings; Back from them lands on the group they belong to.
                SettingsPage.READER_SETTINGS -> {
                    scrollTo = SettingsRow.READER
                    page = SettingsPage.READING
                    container.soughtReaderSetting = entry.title
                    onOpenReaderSettings()
                }
                SettingsPage.DICTIONARIES -> onShowDictionaries(true)
                else -> {
                    scrollTo = entry.row
                    sought = entry.title
                    page = entry.page
                }
            }
        },
        version = version,
        catalogs = catalogs,
        onAutoImportChange = { catalog, enabled ->
            scope.launch {
                container.opdsRepository.setAutoImport(catalog.id, enabled)
                if (enabled) container.opdsAutoImport.start(force = true) else container.opdsAutoImport.stop(catalog.id)
            }
        },
        bottomBar = bottomBar,
        dictionaries = dictionaries.size,
        onOpenDictionaries = { onShowDictionaries(true) },
        onOpenReaderSettings = onOpenReaderSettings,
        onShareDiagnostics = onShareDiagnostics,
        onOpenSample = onOpenSample,
    ) } }
}

@Composable
private fun SettingsContent(
    page: SettingsPage,
    searchTaps: Int,
    scrollTo: SettingsRow?,
    onBack: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    onOpenEntry: (SettingsEntry) -> Unit,
    version: String,
    catalogs: List<OpdsCatalog>,
    onAutoImportChange: (OpdsCatalog, Boolean) -> Unit,
    bottomBar: @Composable () -> Unit,
    dictionaries: Int,
    onOpenDictionaries: () -> Unit,
    onOpenReaderSettings: () -> Unit,
    onShareDiagnostics: () -> Unit,
    onOpenSample: (SampleBook) -> Unit = {},
) {
    var showingSamples by rememberSaveable { mutableStateOf(false) }
    if (showingSamples) {
        SampleBooksDialog(
            onOpen = {
                showingSamples = false
                onOpenSample(it)
            },
            onDismiss = { showingSamples = false },
        )
    }
    val hasCatalogs = catalogs.isNotEmpty()
    val isDesktop = LocalPlatformActions.current.isDesktop
    // The blocks of a group page, in the order the index gives them.
    val rows = remember(page, hasCatalogs) {
        SettingsRow.entries.filter { it.page == page && it.isShown(hasCatalogs, isDesktop) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    // Each text is read from the resources only once, not at every letter typed.
    val texts = remember { HashMap<StringResource, String>() }
    val results = remember(query, hasCatalogs) {
        SettingsSearch.search(query, text = { texts.getOrPut(it) { textOf(it) } }, SettingsEntry.entries.filter { it.isShown(hasCatalogs, isDesktop) })
    }
    val keyboard = LocalSoftwareKeyboardController.current
    // Below the list, for the thumb; in a wide window on top, where a mouse looks for it.
    val searchBelow = !isDesktop && LocalLayoutMode.current != LayoutMode.Expanded
    val searchFocus = remember { FocusRequester() }
    val firstTaps = remember { searchTaps }
    LaunchedEffect(searchTaps) {
        if (searchTaps != firstTaps && page == SettingsPage.MAIN) {
            searchFocus.requestFocus()
            keyboard?.show()
        }
    }
    val focusManager = LocalFocusManager.current
    PlatformBackHandler(enabled = page == SettingsPage.MAIN && query.isNotEmpty()) {
        query = ""
        focusManager.clearFocus()
    }
    val searchField = @Composable { SettingsSearchField(query, onQueryChange = { query = it }, modifier = Modifier.focusRequester(searchFocus)) }
    // The list has no title (the bottom bar names the tab); a group has a title and Back.
    Scaffold(
        topBar = {
            if (page != SettingsPage.MAIN) HonmaniTopAppBar(title = stringResource(page.title), onBack = onBack)
        },
        bottomBar = bottomBar,
    ) { padding ->
        // A new state for every page: a page opens at its top, or at the block a search result asked for.
        key(page) {
            val first = scrollTo?.takeIf { it.page == page }?.let(rows::indexOf)?.coerceAtLeast(0) ?: 0
            Column(modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                if (page == SettingsPage.MAIN && !searchBelow) searchField()
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // The tallest seen, so that the keyboard of the search does not squeeze the rows.
                    var tallest by remember(maxWidth) { mutableStateOf(maxHeight) }
                    if (maxHeight > tallest) tallest = maxHeight
                    val rowHeight = groupRowHeight(tallest + FIELD_HEIGHT)
                    val list = rememberLazyListState(initialFirstVisibleItemIndex = first)
                    // The best results first, wherever the list stood.
                    LaunchedEffect(query) { if (query.isNotBlank()) list.scrollToItem(0) }
                    LazyColumn(
                        state = list,
                        contentPadding = PaddingValues(top = 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (page != SettingsPage.MAIN) {
                            items(rows, key = { it.name }) { row ->
                                // Part of its first row, so a search result still scrolls to the right one.
                                headingOver(row)?.let { RowsHeading(it) }
                                SettingsRowContent(
                                    row = row,
                                    version = version,
                                    catalogs = catalogs,
                                    onAutoImportChange = onAutoImportChange,
                                    onOpenPage = onOpenPage,
                                    onOpenDictionaries = onOpenDictionaries,
                                    onOpenReaderSettings = onOpenReaderSettings,
                                    onShareDiagnostics = onShareDiagnostics,
                                    onShowSamples = { showingSamples = true },
                                )
                            }
                            return@LazyColumn
                        }
                        if (query.isNotBlank()) {
                            if (results.isEmpty()) {
                                item { SettingsSearchNone(query) }
                            }
                            items(results, key = { it.name }) { entry ->
                                SettingsSearchResult(
                                    entry,
                                    onClick = {
                                        keyboard?.hide()
                                        query = ""
                                        onOpenEntry(entry)
                                    },
                                )
                            }
                            return@LazyColumn
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(painterResource(Res.drawable.ic_open_book), contentDescription = null) },
                                title = Res.string.settings_section_reading,
                                summary = { Text(stringResource(Res.string.settings_reading_summary)) },
                                onClick = { onOpenPage(SettingsPage.READING) },
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(painterResource(Res.drawable.ic_palette), contentDescription = null) },
                                title = Res.string.settings_section_appearance,
                                summary = { Text(stringResource(Res.string.settings_appearance_summary)) },
                                onClick = { onOpenPage(SettingsPage.APPEARANCE) },
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(painterResource(Res.drawable.ic_translate), contentDescription = null) },
                                title = Res.string.dictionaries_title,
                                summary = {
                                    // Updates show only on the Dictionaries page: no dot or nudge here.
                                    if (dictionaries == 0) {
                                        Text(stringResource(Res.string.settings_dictionaries_none))
                                    } else {
                                        Text(pluralStringResource(Res.plurals.settings_dictionaries_installed, dictionaries, dictionaries))
                                    }
                                },
                                onClick = onOpenDictionaries,
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(painterResource(Res.drawable.ic_add_card), contentDescription = null) },
                                title = Res.string.settings_section_flashcards,
                                summary = { Text(stringResource(Res.string.settings_flashcards_summary)) },
                                onClick = { onOpenPage(SettingsPage.FLASHCARDS) },
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                                title = Res.string.settings_section_goal,
                                summary = { Text(stringResource(Res.string.settings_goal_summary)) },
                                onClick = { onOpenPage(SettingsPage.GOAL) },
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(painterResource(Res.drawable.ic_cloud), contentDescription = null) },
                                title = Res.string.settings_section_books,
                                summary = { Text(stringResource(Res.string.settings_books_summary)) },
                                onClick = { onOpenPage(SettingsPage.BOOKS) },
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(painterResource(Res.drawable.ic_export), contentDescription = null) },
                                title = Res.string.settings_section_data,
                                summary = { Text(stringResource(Res.string.settings_backup_summary)) },
                                onClick = { onOpenPage(SettingsPage.BACKUP) },
                            )
                        }
                        item {
                            GroupRow(
                                height = rowHeight,
                                icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                title = Res.string.settings_section_help,
                                summary = { Text(stringResource(Res.string.settings_help_summary)) },
                                onClick = { onOpenPage(SettingsPage.HELP) },
                            )
                        }
                    }
                }
                if (page == SettingsPage.MAIN && searchBelow) searchField()
            }
        }
    }
}

/** The heading that begins with [row], on the pages long enough to need some. */
private fun headingOver(row: SettingsRow): StringResource? = when (row) {
    SettingsRow.READER -> Res.string.settings_heading_open_book
    SettingsRow.PREVIOUS_SENTENCE -> Res.string.settings_heading_lookup
    SettingsRow.SAMPLE_BOOKS -> Res.string.settings_heading_books
    SettingsRow.ACCENT -> Res.string.settings_heading_colours
    SettingsRow.SOUNDS -> Res.string.settings_heading_motion_sound
    SettingsRow.COVER_DIFFICULTY -> Res.string.settings_heading_shown
    SettingsRow.ANKI -> Res.string.settings_heading_anki
    SettingsRow.VOICE -> Res.string.settings_heading_voice_words
    else -> null
}

@Composable
internal fun RowsHeading(title: StringResource) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** What a [SettingsRow] shows. The `when` has no `else`: a new row cannot be added to the index without being drawn. */
@Composable
private fun SettingsRowContent(
    row: SettingsRow,
    version: String,
    catalogs: List<OpdsCatalog>,
    onAutoImportChange: (OpdsCatalog, Boolean) -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    onOpenDictionaries: () -> Unit,
    onOpenReaderSettings: () -> Unit,
    onShareDiagnostics: () -> Unit,
    onShowSamples: () -> Unit,
) {
    when (row) {
        SettingsRow.READER -> SettingsActionRow(SettingsEntry.READER, onClick = onOpenReaderSettings, opensPage = true)
        SettingsRow.KEEP_PLAYING -> KeepPlayingSection()
        SettingsRow.AMBIENCE -> AmbienceSection()
        SettingsRow.PREVIOUS_SENTENCE -> PreviousSentenceSection()
        SettingsRow.LOOKUP_TEXT_SIZE -> LookupTextSizeSection()
        SettingsRow.LOOKUP_ANIMATION -> LookupAnimationSection()
        SettingsRow.LOW_PANEL -> LowPanelSection()
        SettingsRow.PITCH -> LookupPitchSection()
        SettingsRow.FULL_MEANINGS -> FullMeaningsSection()
        SettingsRow.BOOK_COUNT -> LookupBookCountSection()
        SettingsRow.EXAMPLES -> ExampleSentencesSection()
        SettingsRow.AI_EXPLAIN -> AiExplainSettingsRow(onClick = { onOpenPage(SettingsPage.AI_EXPLAIN) })
        SettingsRow.SAMPLE_BOOKS -> SettingsActionRow(SettingsEntry.SAMPLE_BOOKS, onClick = onShowSamples)
        SettingsRow.ACCENT -> AccentSection()
        SettingsRow.MANGA_ACCENT -> MangaAccentSection()
        SettingsRow.RANDOM_ACCENT -> RandomAccentSection()
        SettingsRow.ACCENT_ICON -> {
            val appearance = LocalHonmaniContainer.current.appearanceSettings
            val on by appearance.accentIcon.collectAsStateWithLifecycle()
            SettingsSwitchRow(SettingsEntry.ACCENT_ICON, checked = on, onCheckedChange = appearance::setAccentIcon)
        }
        SettingsRow.SOUNDS -> SoundsSection()
        SettingsRow.ANIMATIONS -> AnimationsSection()
        SettingsRow.COVER_DIFFICULTY -> CoverDifficultySection()
        SettingsRow.SHELF_STACKS -> ShelfStacksSection()
        SettingsRow.WORD_FREQUENCY -> WordFrequencySection()
        SettingsRow.REVIEW -> ReviewSettingsSection()
        SettingsRow.ANKI -> AnkiSettingsRow(onClick = { onOpenPage(SettingsPage.ANKI) })
        SettingsRow.ANKI_DECK_IMPORT -> DeckImportRow()
        SettingsRow.VOICE -> VoiceSettingsRow(onClick = { onOpenPage(SettingsPage.VOICE) })
        SettingsRow.KNOWN_WORDS -> KnownWordsSettingsRow(onOpenDictionaries)
        SettingsRow.DAILY_GOAL -> ReadingGoalSection()
        SettingsRow.DAY_START -> DayStartSection()
        SettingsRow.READING_TIME -> ReadingTimeSection()
        SettingsRow.WIDGET -> WidgetRefreshSection()
        SettingsRow.AUTO_IMPORT -> {
            for (catalog in catalogs) {
                key(catalog.id) {
                    ListItem(
                        headlineContent = { Text(catalog.title) },
                        supportingContent = { Text(stringResource(Res.string.catalog_auto_import_details)) },
                        trailingContent = { Switch(checked = catalog.autoImport, onCheckedChange = null) },
                        modifier = Modifier.toggleable(catalog.autoImport, role = Role.Switch) { onAutoImportChange(catalog, it) },
                    )
                }
            }
        }
        SettingsRow.MOBILE_DATA -> MobileDataSection()
        SettingsRow.WATCHED_FOLDER -> WatchedFolderSection()
        SettingsRow.OCR_MODELS -> OcrModelsSettingsRow(onClick = { onOpenPage(SettingsPage.OCR_MODELS) })
        SettingsRow.MANGA_OCR_MODELS -> MangaOcrModelsSettingsRow(onClick = { onOpenPage(SettingsPage.OCR_MODELS) })
        SettingsRow.MANGA_FOLDERS -> MangaFoldersSettingsSection()
        SettingsRow.MIHON_AUTO_SYNC -> MihonAutoSyncSection()
        SettingsRow.MANGA_ONLINE_COVERS -> MangaOnlineCoversSwitch()
        SettingsRow.MANGA_TRACKING -> MangaTrackingRow()
        SettingsRow.MANGA_SERVER_PLACES -> {
            val settings = LocalHonmaniContainer.current.mangaShelfSettings
            val on by settings.serverPlaces.collectAsStateWithLifecycle()
            SettingsSwitchRow(entry = SettingsEntry.MANGA_SERVER_PLACES, checked = on, onCheckedChange = settings::setServerPlaces)
        }
        SettingsRow.MANGA_DISPLAY -> MangaDisplayRow()
        SettingsRow.MANGA_READ_AHEAD -> MangaReadAheadSection(onNeedModels = { onOpenPage(SettingsPage.OCR_MODELS) })
        SettingsRow.PROGRESS_SYNC -> ProgressSyncSection()
        SettingsRow.BACKUP -> BackupSection()
        SettingsRow.HOW_IT_WORKS -> SettingsActionRow(SettingsEntry.HOW_IT_WORKS, onClick = { onOpenPage(SettingsPage.HOW_IT_WORKS) })
        SettingsRow.DIAGNOSTICS -> SettingsActionRow(SettingsEntry.DIAGNOSTICS, onClick = onShareDiagnostics)
        SettingsRow.NETWORK -> SettingsActionRow(SettingsEntry.NETWORK_ACTIVITY, onClick = { onOpenPage(SettingsPage.NETWORK) })
        SettingsRow.ABOUT -> ListItem(
            headlineContent = { Text(stringResource(SettingsEntry.ABOUT.title)) },
            supportingContent = { Text(stringResource(Res.string.settings_about_details, version)) },
            modifier = Modifier.clickable(role = Role.Button) { onOpenPage(SettingsPage.ABOUT) },
        )
    }
}

@Composable
private fun AiExplainSettingsRow(onClick: () -> Unit) {
    val aiSettings = LocalHonmaniContainer.current.aiSettings
    val enabled by aiSettings.enabled.collectAsStateWithLifecycle()
    val hasKey by aiSettings.hasDedicatedKey.collectAsStateWithLifecycle()
    val reuseGoogle by aiSettings.reuseGoogleCloudKey.collectAsStateWithLifecycle()
    val configured = remember(enabled, hasKey, reuseGoogle) { aiSettings.isConfigured }
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.AI_EXPLAIN.title)) },
        supportingContent = {
            Text(
                stringResource(
                    if (configured) Res.string.settings_ai_explain_status_on else Res.string.settings_ai_explain_summary,
                ),
            )
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun OcrModelsSettingsRow(onClick: () -> Unit) {
    val store = LocalHonmaniContainer.current.ocrModelStore
    val installed by store.isInstalled.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.OCR_MODELS.title)) },
        supportingContent = {
            Text(
                if (installed) {
                    stringResource(Res.string.settings_ocr_status_installed)
                } else {
                    stringResource(SettingsEntry.OCR_MODELS.summary!!)
                },
            )
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun MangaOcrModelsSettingsRow(onClick: () -> Unit) {
    val container = LocalHonmaniContainer.current
    val installed by container.mangaOcrModelStore.isInstalled.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.MANGA_OCR_MODELS.title)) },
        supportingContent = {
            Text(
                if (installed) {
                    stringResource(Res.string.settings_ocr_status_installed)
                } else {
                    stringResource(SettingsEntry.MANGA_OCR_MODELS.summary!!)
                },
            )
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun MangaFoldersSettingsSection() {
    val container = LocalHonmaniContainer.current
    val snapshot by container.mangaLibraryStore.state.collectAsStateWithLifecycle()
    val backups by container.mangaFolders.backups.collectAsStateWithLifecycle()
    val addFolder = rememberMangaFolderAdder()
    Column(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(stringResource(SettingsEntry.MANGA_FOLDERS.title)) },
            supportingContent = { Text(stringResource(SettingsEntry.MANGA_FOLDERS.summary!!)) },
            trailingContent = {
                TextButton(onClick = addFolder) { Text(stringResource(Res.string.settings_manga_folders_add)) }
            },
        )
        for (folder in snapshot.watchedFolders) {
            key(folder.id) {
                MangaFolderRow(folder, backups[folder.id], onRemove = { container.mangaFolders.remove(folder) })
            }
        }
    }
}

@Composable
private fun MangaDisplayRow() {
    var shown by rememberSaveable { mutableStateOf(false) }
    SettingsActionRow(SettingsEntry.MANGA_DISPLAY, onClick = { shown = true })
    if (shown) MangaDisplaySheet(series = null, onDismiss = { shown = false })
}

@Composable
private fun MangaReadAheadSection(onNeedModels: () -> Unit) {
    val container = LocalHonmaniContainer.current
    val on by container.mangaShelfSettings.readAhead.collectAsStateWithLifecycle()
    val installed by container.mangaOcrModelStore.isInstalled.collectAsStateWithLifecycle()
    SettingsSwitchRow(
        entry = SettingsEntry.MANGA_READ_AHEAD,
        checked = on,
        onCheckedChange = {
            container.setMangaReadAhead(it)
            if (it && !installed) onNeedModels()
        },
    )
}

@Composable
private fun MihonAutoSyncSection() {
    val tachibkSync = LocalHonmaniContainer.current.tachibkSync
    val autoApply by tachibkSync.autoApply.collectAsStateWithLifecycle()
    SettingsSwitchRow(
        entry = SettingsEntry.MIHON_AUTO_SYNC,
        checked = autoApply,
        onCheckedChange = tachibkSync::setAutoApply,
    )
}

@Composable
internal fun OcrModelsSettingsScreen(onBack: () -> Unit) {
    PlatformBackHandler(onBack = onBack)
    val container = LocalHonmaniContainer.current
    val scope = rememberCoroutineScope()
    val conversion by container.pdfOcrScheduler.state.collectAsStateWithLifecycle()
    var cacheBytes by remember { mutableStateOf(0L) }
    // One file per page read: counted beside the screen's opening.
    LaunchedEffect(Unit) { cacheBytes = withContext(Dispatchers.IO) { container.mangaOcrCache.totalBytes() } }
    Scaffold(
        topBar = { HonmaniTopAppBar(title = stringResource(Res.string.settings_ocr_page_title), onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OcrModelsCard(
                ocrModelStore = container.ocrModelStore,
                mangaOcrModelStore = container.mangaOcrModelStore,
                ocrDownload = container.ocrModelDownload,
                mangaOcrDownload = container.mangaOcrModelDownload,
                converting = conversion.isActive,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(Res.string.settings_manga_ocr_cache_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(
                            Res.string.settings_manga_ocr_cache_size,
                            String.format(Locale.ROOT, "%.1f", cacheBytes / (1024.0 * 1024.0)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    enabled = cacheBytes > 0L,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { container.mangaOcrCache.clearAll() }
                            cacheBytes = withContext(Dispatchers.IO) { container.mangaOcrCache.totalBytes() }
                        }
                    },
                ) {
                    Text(stringResource(Res.string.action_clear))
                }
            }
        }
    }
}

@Composable
private fun AiSettingsSubScreen(onBack: () -> Unit) {
    PlatformBackHandler(onBack = onBack)
    val container = LocalHonmaniContainer.current
    val hasGoogleKey by container.ankiSettings.hasGoogleKey.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { HonmaniTopAppBar(title = stringResource(Res.string.settings_ai_explain_title), onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            AiSettingsSection(
                aiSettings = container.aiSettings,
                geminiClient = container.geminiClient,
                hasGoogleCloudKey = hasGoogleKey,
            )
        }
    }
}

private const val GROUP_ROWS = 8

/** The search field with its padding, and the space above it. */
private val FIELD_HEIGHT = 68.dp
private val SEARCH_HEIGHT = FIELD_HEIGHT + 8.dp

/** The height of a row of the main list: all rows fit into [available] without scrolling, unless they would get too tight. */
fun groupRowHeight(available: Dp): Dp = ((available - SEARCH_HEIGHT - 1.dp) / GROUP_ROWS).coerceIn(56.dp, 72.dp)

/** A row of the main list, at least [height] tall (large text needs more): an icon, the group's name and a one-line summary. */
@Composable
private fun GroupRow(
    height: Dp,
    icon: @Composable () -> Unit,
    title: StringResource,
    summary: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    // Not a ListItem: that is never lower than 72 dp.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = height)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
            icon()
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                ProvideTextStyle(MaterialTheme.typography.bodyMedium, summary)
            }
        }
    }
}

/** The books that come with the app, roughly easiest first; a tap opens one. */
@Composable
private fun SampleBooksDialog(onOpen: (SampleBook) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_sample_books)) },
        text = {
            Column {
                Text(
                    text = stringResource(Res.string.sample_books_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn {
                    items(SampleBook.entries) { sample ->
                        ListItem(
                            headlineContent = { Text(sample.title) },
                            supportingContent = { Text(sample.author) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpen(sample) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_close)) }
        },
    )
}

/** Settings → Appearance: the accent colour: ten named colours, the system's and one of your own. */
@Composable
private fun AccentSection() {
    val appearance = LocalHonmaniContainer.current.appearanceSettings
    val accent by appearance.accent.collectAsStateWithLifecycle()
    val customHue by appearance.customHue.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.ACCENT.title)) },
        supportingContent = { AccentPicker(accent, appearance::setAccent, customHue, appearance::setCustomHue) },
    )
}

/** Settings → Appearance: manga's own accent colour (off by default), its colours below the switch while it is on. */
@Composable
private fun MangaAccentSection() {
    val appearance = LocalHonmaniContainer.current.appearanceSettings
    val on by appearance.mangaAccentOn.collectAsStateWithLifecycle()
    val accent by appearance.mangaAccent.collectAsStateWithLifecycle()
    val customHue by appearance.mangaCustomHue.collectAsStateWithLifecycle()
    Column {
        SettingsSwitchRow(SettingsEntry.MANGA_ACCENT, checked = on, onCheckedChange = appearance::setMangaAccentOn)
        if (on) {
            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                AccentPicker(accent, appearance::setMangaAccent, customHue, appearance::setMangaCustomHue)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(
    selected: Accent,
    onSelect: (Accent) -> Unit,
    customHue: Float,
    onCustomHueChange: (Float) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
        // The swatches are 40 dp inside 48 dp touch targets; 4 dp + the 8 dp margin keeps the 12 dp gaps.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            maxItemsInEachRow = SWATCHES_PER_ROW,
        ) {
            for (accent in Accent.entries) {
                val accentColor = accent.color
                val swatch = when {
                    accent == Accent.CUSTOM -> Color(customAccentColor(customHue))
                    accentColor != null -> Color(accentColor)
                    // The system's own colours, where it has any to give.
                    else -> platformDynamicColorScheme(dark)?.primary ?: continue
                }
                AccentSwatch(
                    color = swatch,
                    label = stringResource(accent.label()),
                    isSelected = accent == selected,
                    onClick = { onSelect(accent) },
                    adjustable = accent == Accent.CUSTOM,
                )
            }
        }
        if (selected == Accent.CUSTOM) HueSlider(customHue, onCustomHueChange)
    }
}

/** A slider over a rainbow for the custom accent's hue. */
@Composable
private fun HueSlider(hue: Float, onHueChange: (Float) -> Unit) {
    val label = stringResource(Res.string.accent_custom_hue)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(12.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(rainbow(steps = 12))),
        )
        Slider(
            value = hue,
            onValueChange = onHueChange,
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(
                thumbColor = Color(customAccentColor(hue)),
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

/** The custom accent's colours around the hue circle, [steps] of them plus the first again. */
private fun rainbow(steps: Int): List<Color> = (0..steps).map { Color(customAccentColor(it * 360f / steps)) }

@Composable
private fun AccentSwatch(
    color: Color,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    /** The custom swatch: a tune icon on its colour, so it reads as "your own colour". */
    adjustable: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = label }
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = 2.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    shape = CircleShape,
                ),
        ) {
            val tint = readableOn(color)
            if (isSelected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = tint)
            } else if (adjustable) {
                Icon(
                    painterResource(Res.drawable.ic_tune),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun Accent.label(): StringResource = when (this) {
    Accent.PURPLE -> Res.string.accent_purple
    Accent.BLUE -> Res.string.accent_blue
    Accent.TEAL -> Res.string.accent_teal
    Accent.GREEN -> Res.string.accent_green
    Accent.ORANGE -> Res.string.accent_orange
    Accent.PINK -> Res.string.accent_pink
    Accent.RED -> Res.string.accent_red
    Accent.AMBER -> Res.string.accent_amber
    Accent.INDIGO -> Res.string.accent_indigo
    Accent.SLATE -> Res.string.accent_slate
    Accent.SYSTEM -> Res.string.accent_system
    Accent.CUSTOM -> Res.string.accent_custom
}


private const val SWATCHES_PER_ROW = 6
