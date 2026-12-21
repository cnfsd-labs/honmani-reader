package app.honmani.reader.sharedui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.settings.ReaderFont
import app.honmani.reader.data.settings.ReaderSettings
import app.honmani.reader.data.settings.ReaderTheme
import app.honmani.reader.data.words.WordMarksMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.reader_settings_unavailable
import app.honmani.reader.sharedui.resources.reader_settings_vertical_page_snap
import app.honmani.reader.sharedui.resources.reader_settings_vertical_page_snap_details
import app.honmani.reader.sharedui.resources.settings_reader
import app.honmani.reader.sharedui.theme.MotionSpinner
import app.honmani.reader.ui.reader.TtuLibraryException
import java.util.Locale
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * Full-screen/sheet reader settings editor synced with `ttu` localStorage via `container.ttuLibrary`.
 * Applies changes to `ttuLibrary.writeSettings(...)` and reloads the reader page on exit when dirty.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SharedReaderSettingsSheet(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current

    var settings by remember { mutableStateOf(ReaderSettings()) }
    // Until the stored ones are here, a change would replace them all with the defaults.
    var loaded by remember { mutableStateOf<Boolean?>(null) }
    var dirty by remember { mutableStateOf(false) }
    val fontStates by container.fontStore.states.collectAsState()
    val installedFonts = remember(fontStates) { container.fontStore.installed() }

    LaunchedEffect(Unit) {
        loaded = try {
            settings = ReaderSettings.fromStorage(container.ttuLibrary.readSettings())
            true
        } catch (_: TtuLibraryException) {
            false
        }
    }

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        val next = transform(settings)
        if (next == settings) return
        settings = next
        dirty = true
        container.ttuLibrary.writeSettings(next.toStorage())
        container.appearanceSettings.setEInk(next.eInk)
        actions.keepScreenOn(next.keepScreenOn)
    }

    fun closeAndApply() {
        if (dirty) {
            container.ttuLibrary.reload()
        }
        onClose()
    }

    PlatformBackHandler(enabled = true, onBack = ::closeAndApply)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings_reader)) },
                navigationIcon = {
                    IconButton(onClick = ::closeAndApply) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (loaded != true) {
            Box(modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                if (loaded == null) {
                    MotionSpinner()
                } else {
                    Text(stringResource(Res.string.reader_settings_unavailable), textAlign = TextAlign.Center)
                }
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "theme") {
                SectionLabel("Colours")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val themes = listOf(
                        ReaderTheme.AUTO to "Auto",
                        ReaderTheme.LIGHT to "Light",
                        ReaderTheme.SEPIA to "Sepia",
                        ReaderTheme.GRAY to "Gray",
                        ReaderTheme.BLACK to "Black",
                    )
                    themes.forEach { (theme, label) ->
                        FilterChip(
                            selected = settings.theme == theme,
                            onClick = { update { it.copy(theme = theme) } },
                            label = { Text(label) },
                        )
                    }
                }
            }

            item(key = "font") {
                SectionLabel("Font")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = settings.font == ReaderFont.SERIF.storage,
                        onClick = { update { it.copy(font = ReaderFont.SERIF.storage) } },
                        label = { Text("Mincho (Serif)") },
                    )
                    FilterChip(
                        selected = settings.font == ReaderFont.SANS.storage,
                        onClick = { update { it.copy(font = ReaderFont.SANS.storage) } },
                        label = { Text("Gothic (Sans)") },
                    )
                    installedFonts.forEach { font ->
                        FilterChip(
                            selected = settings.font == font.family,
                            onClick = { update { it.copy(font = font.family) } },
                            label = { Text(font.name) },
                        )
                    }
                }
            }

            item(key = "font_size") {
                SectionLabel("Font size · ${settings.fontSize}px")
                Slider(
                    value = settings.fontSize.toFloat(),
                    onValueChange = { v -> update { it.copy(fontSize = v.roundToInt().coerceIn(ReaderSettings.FONT_SIZES)) } },
                    valueRange = ReaderSettings.FONT_SIZES.first.toFloat()..ReaderSettings.FONT_SIZES.last.toFloat(),
                    steps = ReaderSettings.FONT_SIZES.last - ReaderSettings.FONT_SIZES.first - 1,
                )
            }

            item(key = "line_height") {
                val formatted = String.format(Locale.ROOT, "%.2f", settings.lineHeight)
                SectionLabel("Line spacing · $formatted")
                Slider(
                    value = settings.lineHeight,
                    onValueChange = { v ->
                        val stepped = ((v * 20f).roundToInt() / 20f)
                            .coerceIn(ReaderSettings.MIN_LINE_HEIGHT, ReaderSettings.MAX_LINE_HEIGHT)
                        update { it.copy(lineHeight = stepped) }
                    },
                    valueRange = ReaderSettings.MIN_LINE_HEIGHT..ReaderSettings.MAX_LINE_HEIGHT,
                )
            }

            item(key = "layout") {
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                SectionLabel("Writing direction")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.vertical,
                        onClick = { update { it.copy(vertical = true) } },
                        label = { Text("Vertical (縦書き)") },
                    )
                    FilterChip(
                        selected = !settings.vertical,
                        onClick = { update { it.copy(vertical = false) } },
                        label = { Text("Horizontal (横書き)") },
                    )
                }

                Spacer(Modifier.height(12.dp))
                SectionLabel("Page turning")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.paginated,
                        onClick = { update { it.copy(paginated = true) } },
                        label = { Text("Paginated") },
                    )
                    FilterChip(
                        selected = !settings.paginated,
                        onClick = { update { it.copy(paginated = false) } },
                        label = { Text("Continuous scroll") },
                    )
                }

                if (!settings.vertical && !settings.paginated) {
                    Spacer(Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = stringResource(Res.string.reader_settings_vertical_page_snap),
                        subtitle = stringResource(Res.string.reader_settings_vertical_page_snap_details),
                        checked = settings.verticalPageSnap,
                        onCheckedChange = { on -> update { it.copy(verticalPageSnap = on) } },
                    )
                }
            }

            item(key = "reading_aids") {
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                SectionLabel("Reading aids")
                SettingsSwitchRow(
                    title = "Furigana",
                    subtitle = "Show ruby readings above kanji",
                    checked = settings.furigana,
                    onCheckedChange = { on -> update { it.copy(furigana = on) } },
                )
                SettingsSwitchRow(
                    title = "Hide furigana on known words",
                    subtitle = "Hide ruby over words you already know",
                    checked = settings.hideKnownFurigana,
                    onCheckedChange = { on -> update { it.copy(hideKnownFurigana = on) } },
                )
                SettingsSwitchRow(
                    title = "Tint 1-unknown sentences",
                    subtitle = "Subtly highlight sentences with a single unknown word",
                    checked = settings.tintOneUnknown,
                    onCheckedChange = { on -> update { it.copy(tintOneUnknown = on) } },
                )
                SettingsSwitchRow(
                    title = "Mark due review words",
                    subtitle = "Tint words whose review card is due today",
                    checked = settings.markDue,
                    onCheckedChange = { on -> update { it.copy(markDue = on) } },
                )

                Spacer(Modifier.height(8.dp))
                SectionLabel("Word marks")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        WordMarksMode.OFF to "Off",
                        WordMarksMode.LEARNING to "Learning",
                        WordMarksMode.NEW to "Learning & New",
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.wordMarks == mode,
                            onClick = { update { it.copy(wordMarks = mode) } },
                            label = { Text(label) },
                        )
                    }
                }
            }

            item(key = "display") {
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                SectionLabel("Display")
                SettingsSwitchRow(
                    title = "Progress counter",
                    subtitle = "Show character count and percentage at the bottom",
                    checked = settings.showProgress,
                    onCheckedChange = { on -> update { it.copy(showProgress = on) } },
                )
                SettingsSwitchRow(
                    title = "Progress bar",
                    subtitle = "Thin progress line along the bottom edge",
                    checked = settings.progressBar,
                    onCheckedChange = { on -> update { it.copy(progressBar = on) } },
                )
                SettingsSwitchRow(
                    title = "Keep screen on",
                    subtitle = "Prevent the display from sleeping while reading",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { on -> update { it.copy(keepScreenOn = on) } },
                )
                SettingsSwitchRow(
                    title = "E-ink mode",
                    subtitle = "High-contrast monochrome palette with animations disabled",
                    checked = settings.eInk,
                    onCheckedChange = { on -> update { it.copy(eInk = on) } },
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
