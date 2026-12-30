package app.honmani.reader.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import app.honmani.reader.ui.reader.ReaderLook
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.PageTheme
import app.honmani.reader.sharedui.resources.lookup_close
import app.honmani.reader.sharedui.resources.reader_look_all
import app.honmani.reader.sharedui.resources.reader_look_title
import app.honmani.reader.sharedui.resources.reader_settings_chapter_page
import app.honmani.reader.sharedui.resources.reader_settings_chapter_page_details
import app.honmani.reader.sharedui.resources.reader_settings_edge_zone_beside
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import app.honmani.reader.ui.MessageHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.fonts.CatalogFont
import app.honmani.reader.data.fonts.FontCatalog
import app.honmani.reader.data.fonts.FontState
import app.honmani.reader.data.fonts.FontStyle
import app.honmani.reader.data.fonts.OwnFont
import app.honmani.reader.data.settings.EdgeZone
import app.honmani.reader.data.settings.ReaderFont
import app.honmani.reader.data.settings.ReaderSettings
import app.honmani.reader.data.settings.ReaderTheme
import app.honmani.reader.data.words.WordMarksMode
import app.honmani.reader.sharedui.platform.FileKind
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.rememberFilePicker
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_download
import app.honmani.reader.sharedui.resources.reader_settings_all
import app.honmani.reader.sharedui.resources.reader_settings_all_details
import app.honmani.reader.sharedui.resources.reader_settings_applied
import app.honmani.reader.sharedui.resources.reader_settings_book_gothic
import app.honmani.reader.sharedui.resources.reader_settings_book_gothic_details
import app.honmani.reader.sharedui.resources.reader_settings_direction
import app.honmani.reader.sharedui.resources.reader_settings_edge_forward
import app.honmani.reader.sharedui.resources.reader_settings_edge_forward_details
import app.honmani.reader.sharedui.resources.reader_settings_edge_taps
import app.honmani.reader.sharedui.resources.reader_settings_edge_taps_details
import app.honmani.reader.sharedui.resources.reader_settings_edge_taps_hint
import app.honmani.reader.sharedui.resources.reader_settings_edge_zone
import app.honmani.reader.sharedui.resources.reader_settings_edge_zone_medium
import app.honmani.reader.sharedui.resources.reader_settings_edge_zone_narrow
import app.honmani.reader.sharedui.resources.reader_settings_edge_zone_wide
import app.honmani.reader.sharedui.resources.reader_settings_eink
import app.honmani.reader.sharedui.resources.reader_settings_eink_details
import app.honmani.reader.sharedui.resources.reader_settings_font
import app.honmani.reader.sharedui.resources.reader_settings_font_add
import app.honmani.reader.sharedui.resources.reader_settings_font_gothic
import app.honmani.reader.sharedui.resources.reader_settings_font_handwritten
import app.honmani.reader.sharedui.resources.reader_settings_font_licence
import app.honmani.reader.sharedui.resources.reader_settings_font_mincho
import app.honmani.reader.sharedui.resources.reader_settings_font_own
import app.honmani.reader.sharedui.resources.reader_settings_font_phone
import app.honmani.reader.sharedui.resources.reader_settings_font_refused
import app.honmani.reader.sharedui.resources.reader_settings_font_rounded
import app.honmani.reader.sharedui.resources.reader_settings_font_sans
import app.honmani.reader.sharedui.resources.reader_settings_font_serif
import app.honmani.reader.sharedui.resources.reader_settings_font_size
import app.honmani.reader.sharedui.resources.reader_settings_furigana
import app.honmani.reader.sharedui.resources.reader_settings_hide_known_furigana
import app.honmani.reader.sharedui.resources.reader_settings_hide_known_furigana_details
import app.honmani.reader.sharedui.resources.reader_settings_horizontal
import app.honmani.reader.sharedui.resources.reader_settings_immersive
import app.honmani.reader.sharedui.resources.reader_settings_immersive_details
import app.honmani.reader.sharedui.resources.reader_settings_keep_screen_on
import app.honmani.reader.sharedui.resources.reader_settings_line_spacing
import app.honmani.reader.sharedui.resources.reader_settings_margins
import app.honmani.reader.sharedui.resources.reader_settings_mark_due
import app.honmani.reader.sharedui.resources.reader_settings_mark_due_details
import app.honmani.reader.sharedui.resources.reader_settings_page_turn
import app.honmani.reader.sharedui.resources.reader_settings_page_turn_details
import app.honmani.reader.sharedui.resources.reader_settings_page_turns
import app.honmani.reader.sharedui.resources.reader_settings_pages
import app.honmani.reader.sharedui.resources.reader_settings_preview
import app.honmani.reader.sharedui.resources.reader_settings_progress
import app.honmani.reader.sharedui.resources.reader_settings_progress_bar
import app.honmani.reader.sharedui.resources.reader_settings_progress_bar_details
import app.honmani.reader.sharedui.resources.reader_settings_progress_details
import app.honmani.reader.sharedui.resources.reader_settings_scrolling
import app.honmani.reader.sharedui.resources.reader_settings_selection_lookup
import app.honmani.reader.sharedui.resources.reader_settings_selection_lookup_details
import app.honmani.reader.sharedui.resources.reader_settings_text_size
import app.honmani.reader.sharedui.resources.reader_settings_theme
import app.honmani.reader.sharedui.resources.reader_settings_theme_auto
import app.honmani.reader.sharedui.resources.reader_settings_theme_black
import app.honmani.reader.sharedui.resources.reader_settings_theme_gray
import app.honmani.reader.sharedui.resources.reader_settings_theme_light
import app.honmani.reader.sharedui.resources.reader_settings_theme_sepia
import app.honmani.reader.sharedui.resources.reader_settings_tint_one_unknown
import app.honmani.reader.sharedui.resources.reader_settings_tint_one_unknown_details
import app.honmani.reader.sharedui.resources.reader_settings_title
import app.honmani.reader.sharedui.resources.reader_settings_unavailable
import app.honmani.reader.sharedui.resources.reader_settings_vertical
import app.honmani.reader.sharedui.resources.reader_settings_vertical_page_snap
import app.honmani.reader.sharedui.resources.reader_settings_vertical_page_snap_details
import app.honmani.reader.sharedui.resources.reader_settings_volume_keys
import app.honmani.reader.sharedui.resources.reader_settings_volume_keys_details
import app.honmani.reader.sharedui.resources.reader_settings_word_marks
import app.honmani.reader.sharedui.resources.reader_settings_word_marks_learning
import app.honmani.reader.sharedui.resources.reader_settings_word_marks_learning_details
import app.honmani.reader.sharedui.resources.reader_settings_word_marks_new
import app.honmani.reader.sharedui.resources.reader_settings_word_marks_new_details
import app.honmani.reader.sharedui.resources.reader_settings_word_marks_off
import app.honmani.reader.sharedui.resources.reader_settings_word_marks_off_details
import app.honmani.reader.sharedui.resources.settings_index_line_spacing
import app.honmani.reader.sharedui.resources.settings_index_margins
import app.honmani.reader.sharedui.resources.settings_index_text_size
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.onboarding.messageRes
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.fontOfFile
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import java.io.File
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Many file managers know no type for fonts. */
private val FONT_FILES =
    FileKind(listOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/vnd.ms-opentype", "application/octet-stream"), listOf("ttf", "otf"))

/** ttu's settings page, for everything this screen leaves out. */
private const val TTU_SETTINGS_PATH = "/settings"

/**
 * The reader settings that matter while reading, as Honmani screens look: colours, font, text
 * size, line spacing, direction, page turns and a few switches. Everything else stays in ttu's
 * full settings (the last row). Changes apply when the screen closes.
 */
@Composable
fun ReaderSettingsScreen(
    onClose: () -> Unit,
    /** Closes this screen for ttu's own settings page, which must not stay under anything. */
    onOpenedAll: () -> Unit = onClose,
    /** Over an open book: first only what changes its look, with the page in sight, until [onShowAll]. */
    pageInSight: Boolean = false,
    onShowAll: () -> Unit = {},
    viewModel: ReaderSettingsViewModel = viewModel(factory = ReaderSettingsViewModel.factory(LocalHonmaniContainer.current)),
) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val fontStates by viewModel.fontStates.collectAsStateWithLifecycle()
    val edgeTapsHint by viewModel.edgeTapsHint.collectAsStateWithLifecycle()
    val ownFonts by viewModel.ownFonts.collectAsStateWithLifecycle()
    val fontRefused by viewModel.fontRefused.collectAsStateWithLifecycle()
    // Compose stops the app at a font it can't draw: asked before the font is in the list.
    val fontResolver = LocalFontFamilyResolver.current
    val pickFont = rememberFilePicker(FONT_FILES) { picked ->
        viewModel.addFont(picked) { file ->
            try {
                fontResolver.preload(FontFamily(fontOfFile(file)))
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    }
    val container = LocalHonmaniContainer.current
    val sought = remember { container.soughtReaderSetting.also { container.soughtReaderSetting = null } }
    val snackbar = remember { SnackbarHostState() }
    val edgeTapsHintText = stringResource(Res.string.reader_settings_edge_taps_hint)
    LaunchedEffect(edgeTapsHint) {
        if (!edgeTapsHint) return@LaunchedEffect
        // Cleared only afterwards: clearing it first changes this effect's key and cancels the snackbar.
        try {
            snackbar.showSnackbar(edgeTapsHintText, withDismissAction = true, duration = SnackbarDuration.Long)
        } finally {
            viewModel.edgeTapsHintShown()
        }
    }
    val refusedText = fontRefused?.let { stringResource(Res.string.reader_settings_font_refused, it) }
    LaunchedEffect(refusedText) {
        if (refusedText == null) return@LaunchedEffect
        try {
            snackbar.showSnackbar(refusedText, withDismissAction = true, duration = SnackbarDuration.Long)
        } finally {
            viewModel.fontRefusalShown()
        }
    }
    val close = {
        viewModel.close()
        onClose()
    }
    PlatformBackHandler(onBack = close)
    val readerFonts = ReaderFonts(
        states = fontStates,
        file = viewModel::fontFile,
        onDownload = viewModel::downloadFont,
        onDelete = viewModel::deleteFont,
        own = ownFonts,
        ownFile = viewModel::fontFile,
        onAdd = pickFont,
        onDeleteOwn = viewModel::deleteFont,
    )
    if (pageInSight) {
        Box(modifier = Modifier.fillMaxSize()) {
            (state as? ReaderSettingsState.Loaded)?.let {
                PageLookSheet(it.settings, readerFonts, viewModel::update, viewModel::tryLook, onShowAll, close)
            }
            // The page didn't answer: the full screen says so.
            LaunchedEffect(state) { if (state == ReaderSettingsState.Unavailable) onShowAll() }
            MessageHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
        return
    }
    Scaffold(
        topBar = { HonmaniTopAppBar(title = stringResource(Res.string.reader_settings_title), onBack = close) },
        snackbarHost = { MessageHost(snackbar) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val current = state) {
                ReaderSettingsState.Loading -> MotionSpinner(modifier = Modifier.align(Alignment.Center))
                ReaderSettingsState.Unavailable -> Text(
                    stringResource(Res.string.reader_settings_unavailable),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    textAlign = TextAlign.Center,
                )
                is ReaderSettingsState.Loaded -> CompositionLocalProvider(LocalSoughtSetting provides sought) { ReaderSettingsContent(
                    settings = current.settings,
                    fonts = readerFonts,
                    onChange = viewModel::update,
                    onOpenAll = {
                        viewModel.openAll(TTU_SETTINGS_PATH)
                        onOpenedAll()
                    },
                ) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderSettingsContent(
    settings: ReaderSettings,
    fonts: ReaderFonts,
    onChange: (ReaderSettings) -> Unit,
    onOpenAll: () -> Unit,
) {
    val isDesktop = LocalPlatformActions.current.isDesktop
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        Preview(settings, fonts)

        ColourSection(settings, onChange)
        FontSection(settings, fonts, onChange)
        SizeSections(settings, onChange)
        Section(stringResource(Res.string.reader_settings_direction), Res.string.reader_settings_direction) {
            Choice(
                options = listOf(true to Res.string.reader_settings_vertical, false to Res.string.reader_settings_horizontal),
                selected = settings.vertical,
                onSelect = { onChange(settings.copy(vertical = it)) },
            )
        }
        Section(stringResource(Res.string.reader_settings_page_turns), Res.string.reader_settings_page_turns) {
            Choice(
                options = listOf(true to Res.string.reader_settings_pages, false to Res.string.reader_settings_scrolling),
                selected = settings.paginated,
                onSelect = { onChange(settings.copy(paginated = it)) },
            )
        }
        if (!settings.vertical && !settings.paginated) {
            SwitchRow(
                Res.string.reader_settings_vertical_page_snap,
                Res.string.reader_settings_vertical_page_snap_details,
                settings.verticalPageSnap,
            ) {
                onChange(settings.copy(verticalPageSnap = it))
            }
        }
        Section(stringResource(Res.string.reader_settings_word_marks), Res.string.reader_settings_word_marks) {
            Choice(
                options = listOf(
                    WordMarksMode.OFF to Res.string.reader_settings_word_marks_off,
                    WordMarksMode.LEARNING to Res.string.reader_settings_word_marks_learning,
                    WordMarksMode.NEW to Res.string.reader_settings_word_marks_new,
                ),
                selected = settings.wordMarks,
                onSelect = { onChange(settings.copy(wordMarks = it)) },
            )
            Text(
                stringResource(
                    when (settings.wordMarks) {
                        WordMarksMode.OFF -> Res.string.reader_settings_word_marks_off_details
                        WordMarksMode.LEARNING -> Res.string.reader_settings_word_marks_learning_details
                        WordMarksMode.NEW -> Res.string.reader_settings_word_marks_new_details
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        SwitchRow(Res.string.reader_settings_furigana, null, settings.furigana) { onChange(settings.copy(furigana = it)) }
        SwitchRow(
            Res.string.reader_settings_hide_known_furigana,
            Res.string.reader_settings_hide_known_furigana_details,
            settings.hideKnownFurigana,
            enabled = settings.furigana,
        ) {
            onChange(settings.copy(hideKnownFurigana = it))
        }
        SwitchRow(Res.string.reader_settings_tint_one_unknown, Res.string.reader_settings_tint_one_unknown_details, settings.tintOneUnknown) {
            onChange(settings.copy(tintOneUnknown = it))
        }
        SwitchRow(Res.string.reader_settings_mark_due, Res.string.reader_settings_mark_due_details, settings.markDue) {
            onChange(settings.copy(markDue = it))
        }
        SwitchRow(Res.string.reader_settings_progress, Res.string.reader_settings_progress_details, settings.showProgress) {
            onChange(settings.copy(showProgress = it))
        }
        if (settings.showProgress && settings.paginated) {
            SwitchRow(Res.string.reader_settings_chapter_page, Res.string.reader_settings_chapter_page_details, settings.chapterPage) {
                onChange(settings.copy(chapterPage = it))
            }
        }
        SwitchRow(Res.string.reader_settings_progress_bar, Res.string.reader_settings_progress_bar_details, settings.progressBar) {
            onChange(settings.copy(progressBar = it))
        }
        // A computer has no volume keys to spare, no bars to hide, and looks after its screen itself.
        if (!isDesktop) {
            SwitchRow(Res.string.reader_settings_keep_screen_on, null, settings.keepScreenOn) { onChange(settings.copy(keepScreenOn = it)) }
            SwitchRow(Res.string.reader_settings_volume_keys, Res.string.reader_settings_volume_keys_details, settings.volumeKeys) {
                onChange(settings.copy(volumeKeys = it))
            }
            SwitchRow(Res.string.reader_settings_immersive, Res.string.reader_settings_immersive_details, settings.immersive) {
                onChange(settings.copy(immersive = it))
            }
        }
        SwitchRow(Res.string.reader_settings_eink, Res.string.reader_settings_eink_details, settings.eInk) {
            onChange(settings.copy(eInk = it))
        }
        CustomCssRow(settings.customCss) { onChange(settings.copy(customCss = it)) }
        SwitchRow(Res.string.reader_settings_edge_taps, Res.string.reader_settings_edge_taps_details, settings.edgeTaps) {
            onChange(settings.copy(edgeTaps = it))
        }
        if (settings.edgeTaps) {
            Section(stringResource(Res.string.reader_settings_edge_zone), Res.string.reader_settings_edge_zone) {
                Choice(
                    options = listOf(
                        EdgeZone.BESIDE to Res.string.reader_settings_edge_zone_beside,
                        EdgeZone.NARROW to Res.string.reader_settings_edge_zone_narrow,
                        EdgeZone.MEDIUM to Res.string.reader_settings_edge_zone_medium,
                        EdgeZone.WIDE to Res.string.reader_settings_edge_zone_wide,
                    ),
                    selected = settings.edgeZone,
                    onSelect = { onChange(settings.copy(edgeZone = it)) },
                )
            }
            SwitchRow(Res.string.reader_settings_edge_forward, Res.string.reader_settings_edge_forward_details, settings.edgeForward) {
                onChange(settings.copy(edgeForward = it))
            }
        }
        if (settings.paginated && !settings.eInk) {
            SwitchRow(Res.string.reader_settings_page_turn, Res.string.reader_settings_page_turn_details, settings.pageTurn) {
                onChange(settings.copy(pageTurn = it))
            }
        }
        SwitchRow(Res.string.reader_settings_selection_lookup, Res.string.reader_settings_selection_lookup_details, settings.selectionLookup) {
            onChange(settings.copy(selectionLookup = it))
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        // ttu's own page has no way back in a window that shows the reader only for a book.
        if (!isDesktop) {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.reader_settings_all)) },
                supportingContent = { Text(stringResource(Res.string.reader_settings_all_details)) },
                modifier = Modifier.shownIfSought(Res.string.reader_settings_all).clickable(onClick = onOpenAll),
            )
        }
        Text(
            stringResource(Res.string.reader_settings_applied),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColourSection(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    Section(stringResource(Res.string.reader_settings_theme), Res.string.reader_settings_theme) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (theme in ReaderTheme.entries) {
                ThemeSwatch(theme, selected = settings.theme == theme) { onChange(settings.copy(theme = theme)) }
            }
        }
    }
}

@Composable
private fun FontSection(settings: ReaderSettings, fonts: ReaderFonts, onChange: (ReaderSettings) -> Unit) {
    Section(stringResource(Res.string.reader_settings_font), Res.string.reader_settings_font) {
        FontList(settings.font, fonts) { onChange(settings.copy(font = it)) }
        SwitchRow(Res.string.reader_settings_book_gothic, Res.string.reader_settings_book_gothic_details, settings.bookGothic) {
            onChange(settings.copy(bookGothic = it))
        }
    }
}

@Composable
private fun SizeSections(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    val haptics = rememberHaptics()
    val textSizeTitle = stringResource(Res.string.reader_settings_text_size, settings.fontSize)
    Section(textSizeTitle, Res.string.settings_index_text_size) {
        Slider(
            modifier = Modifier.semantics { contentDescription = textSizeTitle },
            value = settings.fontSize.toFloat(),
            onValueChange = {
                val next = it.roundToInt()
                if (next != settings.fontSize) haptics.perform(Haptic.Tick)
                onChange(settings.copy(fontSize = next))
            },
            valueRange = ReaderSettings.FONT_SIZES.first.toFloat()..ReaderSettings.FONT_SIZES.last.toFloat(),
            steps = (ReaderSettings.FONT_SIZES.last - ReaderSettings.FONT_SIZES.first) / 2 - 1,
        )
    }
    val lineSpacingTitle = stringResource(
        Res.string.reader_settings_line_spacing,
        String.format(Locale.getDefault(), "%.1f", settings.lineHeight),
    )
    Section(lineSpacingTitle, Res.string.settings_index_line_spacing) {
        Slider(
            modifier = Modifier.semantics { contentDescription = lineSpacingTitle },
            value = settings.lineHeight,
            onValueChange = {
                val next = (it * 10).roundToInt() / 10f
                if (next != settings.lineHeight) haptics.perform(Haptic.Tick)
                onChange(settings.copy(lineHeight = next))
            },
            valueRange = ReaderSettings.MIN_LINE_HEIGHT..ReaderSettings.MAX_LINE_HEIGHT,
            steps = ((ReaderSettings.MAX_LINE_HEIGHT - ReaderSettings.MIN_LINE_HEIGHT) * 10).roundToInt() - 1,
        )
    }
    val marginTitle = stringResource(Res.string.reader_settings_margins, settings.margin)
    Section(marginTitle, Res.string.settings_index_margins) {
        Slider(
            modifier = Modifier.semantics { contentDescription = marginTitle },
            value = settings.margin.toFloat(),
            onValueChange = {
                val next = (it / ReaderSettings.MARGIN_STEP).roundToInt() * ReaderSettings.MARGIN_STEP
                if (next != settings.margin) haptics.perform(Haptic.Tick)
                onChange(settings.copy(margin = next))
            },
            valueRange = 0f..ReaderSettings.MAX_MARGIN.toFloat(),
            steps = ReaderSettings.MAX_MARGIN / ReaderSettings.MARGIN_STEP - 1,
        )
    }
}

/**
 * What changes the look of the page, over the lower part of the open book: each choice shows on the page above at once.
 * A tap on the page closes it.
 */
@Composable
private fun PageLookSheet(
    settings: ReaderSettings,
    fonts: ReaderFonts,
    onChange: (ReaderSettings) -> Unit,
    onTry: (ReaderLook) -> Unit,
    onShowAll: () -> Unit,
    onClose: () -> Unit,
) {
    val (background, text) = colorsOf(settings.theme ?: ReaderTheme.AUTO)
    val look = ReaderLook(background.hex(), text.hex(), settings.font, settings.fontSize, settings.lineHeight, settings.margin)
    val opened = remember { look }
    var changed by remember { mutableStateOf(false) }
    // The page as it was opened stands already, a theme of ttu's own included.
    LaunchedEffect(look) {
        if (look != opened) changed = true
        if (changed) onTry(look)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        val closeLabel = stringResource(Res.string.lookup_close)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f - LOOK_SHEET_SHARE)
                .clickable(interactionSource = null, indication = null, onClickLabel = closeLabel, onClick = onClose),
        )
        Box(modifier = Modifier.fillMaxWidth().weight(LOOK_SHEET_SHARE)) {
            PageTheme(LocalHonmaniContainer.current, background.takeUnless { settings.eInk }) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shadowElevation = if (LocalEInk.current) 0.dp else 8.dp,
                    border = if (LocalEInk.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp)) {
                            Text(stringResource(Res.string.reader_look_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = onShowAll) { Text(stringResource(Res.string.reader_look_all)) }
                            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = closeLabel) }
                        }
                        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp)) {
                            // Colours do nothing on an E-ink page: black on white.
                            if (!settings.eInk) ColourSection(settings, onChange)
                            SizeSections(settings, onChange)
                            FontSection(settings, fonts, onChange)
                        }
                    }
                }
            }
        }
    }
}

private const val LOOK_SHEET_SHARE = 0.5f

private fun Color.hex(): String = String.format(Locale.ROOT, "#%06x", toArgb() and 0xFFFFFF)

/** How the text will look: the theme's colours (black on white in E-ink mode), the font, size and line spacing. */
@Composable
private fun Preview(settings: ReaderSettings, fonts: ReaderFonts) {
    val (background, text) = if (settings.eInk) {
        Color.White to Color.Black
    } else {
        colorsOf(settings.theme ?: ReaderTheme.AUTO)
    }
    val density = LocalDensity.current
    // ttu sizes text in CSS pixels, which are dp in the WebView.
    val fontSize = with(density) { settings.fontSize.dp.toSp() }
    val frame = Modifier
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(background)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    if (settings.vertical) {
        VerticalSample(
            stringResource(Res.string.reader_settings_preview),
            LocalTextStyle.current.ja().copy(color = text, fontSize = fontSize, fontFamily = fonts.familyOf(settings.font)),
            line = (settings.fontSize * settings.lineHeight).dp,
            modifier = frame,
        )
        return
    }
    Text(
        text = stringResource(Res.string.reader_settings_preview),
        style = LocalTextStyle.current.ja(),
        color = text,
        fontSize = fontSize,
        lineHeight = fontSize * settings.lineHeight,
        fontFamily = fonts.familyOf(settings.font),
        maxLines = 3,
        modifier = frame.padding(16.dp),
    )
}

/** [text] from top to bottom in lines from right to left, as many as fit. */
@Composable
private fun VerticalSample(text: String, style: TextStyle, line: Dp, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    // Punctuation as it stands in vertical text.
    val upright = style.copy(fontFeatureSettings = "vert", lineHeight = TextUnit.Unspecified)
    val signs = remember(text, upright) { text.map { measurer.measure(it.toString(), upright) } }
    Canvas(modifier.height(SAMPLE_HEIGHT).semantics { contentDescription = text }) {
        val step = signs.first().size.width.toFloat()
        val margin = 16.dp.toPx()
        val inLine = ((size.height - 2 * margin) / step).toInt().coerceAtLeast(1)
        val lines = ((size.width - 2 * margin) / line.toPx()).toInt().coerceAtLeast(1)
        var next = 0
        sampleColumns(text, inLine).take(lines).forEachIndexed { column, signsHere ->
            val center = size.width - margin - (column + 0.5f) * line.toPx()
            repeat(signsHere.length) { i ->
                val sign = signs[next++]
                drawText(sign, topLeft = Offset(center - sign.size.width / 2f, margin + i * step + (step - sign.size.height) / 2f))
            }
        }
    }
}

/** [text] in columns of [length] characters; a full stop or comma never begins one, it hangs under the column before. */
internal fun sampleColumns(text: String, length: Int): List<String> {
    val columns = ArrayList<String>()
    var from = 0
    while (from < text.length) {
        var end = (from + length).coerceAtMost(text.length)
        while (end < text.length && text[end] in "。、") end++
        columns += text.substring(from, end)
        from = end
    }
    return columns
}

private val SAMPLE_HEIGHT = 200.dp

/** The downloadable fonts for the screen: their states, files and actions. */
class ReaderFonts(
    val states: Map<String, FontState>,
    val file: (CatalogFont) -> File,
    val onDownload: (CatalogFont) -> Unit,
    val onDelete: (CatalogFont) -> Unit,
    /** The fonts the reader added from files. */
    val own: List<OwnFont>,
    val ownFile: (OwnFont) -> File,
    val onAdd: () -> Unit,
    val onDeleteOwn: (OwnFont) -> Unit,
) {
    /** How text in [font] (ttu's stored family) looks here; the phone's serif for unknown ones. */
    fun familyOf(font: String): FontFamily {
        if (font == ReaderFont.SANS.storage) return FontFamily.SansSerif
        own.firstOrNull { it.family == font }?.let { return fileFamily(ownFile(it)) }
        val downloaded = FontCatalog.byFamily(font)?.takeIf { states[it.id] == FontState.Installed }
        return downloaded?.let { fileFamily(file(it)) } ?: FontFamily.Serif
    }
}

/** Compose reads a font file once per file; failures aren't cached so a re-download loads cleanly. */
private val fileFamilies = mutableMapOf<String, FontFamily>()

private fun fileFamily(file: File): FontFamily {
    fileFamilies[file.path]?.let { return it }
    val loaded = runCatching { FontFamily(fontOfFile(file)) }.getOrNull() ?: return FontFamily.Serif
    fileFamilies[file.path] = loaded
    return loaded
}

/**
 * The phone's serif and sans-serif fonts, then the downloadable ones: each name in its own font
 * once downloaded, otherwise with its size and a download button.
 */
@Composable
private fun FontList(selected: String, fonts: ReaderFonts, onSelect: (String) -> Unit) {
    Column {
        FontRow(
            name = stringResource(Res.string.reader_settings_font_serif),
            details = stringResource(Res.string.reader_settings_font_phone),
            family = FontFamily.Serif,
            selected = selected == ReaderFont.SERIF.storage,
            onSelect = { onSelect(ReaderFont.SERIF.storage) },
        )
        FontRow(
            name = stringResource(Res.string.reader_settings_font_sans),
            details = stringResource(Res.string.reader_settings_font_phone),
            family = FontFamily.SansSerif,
            selected = selected == ReaderFont.SANS.storage,
            onSelect = { onSelect(ReaderFont.SANS.storage) },
        )
        for (font in fonts.own) {
            FontRow(
                name = font.name,
                details = stringResource(Res.string.reader_settings_font_own),
                family = fileFamily(fonts.ownFile(font)),
                selected = selected == font.family,
                onSelect = { onSelect(font.family) },
                trailing = {
                    TextButton(onClick = {
                        fileFamilies.remove(fonts.ownFile(font).path)
                        fonts.onDeleteOwn(font)
                    }) { Text(stringResource(Res.string.action_delete)) }
                },
            )
        }
        for (font in FontCatalog.fonts) {
            val state = fonts.states[font.id] ?: FontState.Available
            val installed = state == FontState.Installed
            FontRow(
                name = font.name,
                details = when (state) {
                    is FontState.Failed -> stringResource(state.reason.messageRes())
                    else -> stringResource(fontStyleLabel(font.style)) + " · " +
                        stringResource(Res.string.reader_settings_font_size, "%.1f".format(font.sizeBytes / 1_000_000.0))
                },
                family = if (installed) fileFamily(fonts.file(font)) else FontFamily.Default,
                selected = installed && selected == font.family,
                onSelect = if (installed) ({ onSelect(font.family) }) else null,
                trailing = {
                    when (state) {
                        FontState.Installed -> TextButton(onClick = {
                            fileFamilies.remove(fonts.file(font).path)
                            fonts.onDelete(font)
                        }) {
                            Text(stringResource(Res.string.action_delete))
                        }
                        is FontState.Downloading -> {
                            val progress = state.progress
                            if (progress == null) {
                                MotionSpinner(modifier = Modifier.size(24.dp))
                            } else {
                                CircularProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        else -> TextButton(onClick = { fonts.onDownload(font) }) {
                            Text(stringResource(Res.string.action_download))
                        }
                    }
                },
            )
        }
        TextButton(onClick = fonts.onAdd) { Text(stringResource(Res.string.reader_settings_font_add)) }
        Text(
            stringResource(Res.string.reader_settings_font_licence),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun FontRow(
    name: String,
    details: String,
    family: FontFamily,
    selected: Boolean,
    onSelect: (() -> Unit)?,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (onSelect != null) {
                    Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = onSelect != null)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, fontFamily = family, style = MaterialTheme.typography.bodyLarge)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

private fun fontStyleLabel(style: FontStyle) = when (style) {
    FontStyle.MINCHO -> Res.string.reader_settings_font_mincho
    FontStyle.GOTHIC -> Res.string.reader_settings_font_gothic
    FontStyle.ROUNDED -> Res.string.reader_settings_font_rounded
    FontStyle.HANDWRITTEN -> Res.string.reader_settings_font_handwritten
}

/** ttu's theme colours (background, text); following the system shows the app's own. */
@Composable
private fun colorsOf(theme: ReaderTheme): Pair<Color, Color> = when (theme) {
    ReaderTheme.AUTO -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
    ReaderTheme.LIGHT -> Color.White to Color(0xDE000000)
    ReaderTheme.SEPIA -> Color(0xFFF7F6EB) to Color(0xDE000000)
    ReaderTheme.GRAY -> Color(0xFF23272A) to Color(0xDEFFFFFF)
    ReaderTheme.BLACK -> Color.Black to Color(0xDEFFFFFF)
}

@Composable
private fun ThemeSwatch(theme: ReaderTheme, selected: Boolean, onClick: () -> Unit) {
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(4.dp),
    ) {
        val fill = if (theme == ReaderTheme.AUTO) {
            Modifier.background(Brush.linearGradient(0.5f to Color.White, 0.5f to Color.Black))
        } else {
            Modifier.background(colorsOf(theme).first)
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .then(fill)
                .border(if (selected) 3.dp else 1.dp, outline, CircleShape),
        )
        Text(stringResource(themeName(theme)), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

private fun themeName(theme: ReaderTheme) = when (theme) {
    ReaderTheme.AUTO -> Res.string.reader_settings_theme_auto
    ReaderTheme.LIGHT -> Res.string.reader_settings_theme_light
    ReaderTheme.SEPIA -> Res.string.reader_settings_theme_sepia
    ReaderTheme.GRAY -> Res.string.reader_settings_theme_gray
    ReaderTheme.BLACK -> Res.string.reader_settings_theme_black
}

@Composable
private fun Section(title: String, name: StringResource? = null, content: @Composable () -> Unit) {
    Column(modifier = Modifier.shownIfSought(name).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(options: List<Pair<T, StringResource>>, selected: T?, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                label = { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
private fun SwitchRow(title: StringResource, details: StringResource?, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    SettingsSwitchRow(title, checked, onCheckedChange, summary = details, enabled = enabled)
}
