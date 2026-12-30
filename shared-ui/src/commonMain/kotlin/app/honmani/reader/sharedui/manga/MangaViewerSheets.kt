package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaBackground
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaEdgeTaps
import app.honmani.reader.data.manga.MangaStripRoom
import app.honmani.reader.sharedui.resources.manga_display_section_all
import app.honmani.reader.sharedui.resources.manga_display_section_one
import app.honmani.reader.sharedui.resources.manga_display_section_pages
import app.honmani.reader.sharedui.resources.manga_straight_on_details
import app.honmani.reader.sharedui.resources.manga_straight_on
import app.honmani.reader.sharedui.resources.manga_taps_bands
import app.honmani.reader.sharedui.resources.manga_edges_over_text
import app.honmani.reader.sharedui.resources.manga_edges_over_text_details
import app.honmani.reader.sharedui.resources.manga_strip_room
import app.honmani.reader.sharedui.resources.manga_strip_room_none
import app.honmani.reader.sharedui.resources.manga_strip_room_some
import app.honmani.reader.sharedui.resources.manga_strip_room_more
import app.honmani.reader.sharedui.resources.manga_strip_gaps
import app.honmani.reader.data.manga.MangaPageFit
import app.honmani.reader.data.manga.MangaPageLook
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaRotation
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaWidePages
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.ic_bookmark
import app.honmani.reader.sharedui.resources.manga_background_black
import app.honmani.reader.sharedui.resources.manga_background_dark
import app.honmani.reader.sharedui.resources.manga_background_white
import app.honmani.reader.sharedui.resources.manga_chapters_title
import app.honmani.reader.sharedui.resources.manga_cover_done
import app.honmani.reader.sharedui.resources.manga_cover_failed
import app.honmani.reader.sharedui.resources.manga_crop_margins
import app.honmani.reader.sharedui.resources.manga_display
import app.honmani.reader.sharedui.resources.manga_display_as_drawn
import app.honmani.reader.sharedui.resources.manga_display_background
import app.honmani.reader.sharedui.resources.manga_display_dim
import app.honmani.reader.sharedui.resources.manga_display_elsewhere
import app.honmani.reader.sharedui.resources.manga_display_for_all
import app.honmani.reader.sharedui.resources.manga_display_grey
import app.honmani.reader.sharedui.resources.manga_display_invert
import app.honmani.reader.sharedui.resources.manga_display_own
import app.honmani.reader.sharedui.resources.manga_display_own_margins
import app.honmani.reader.sharedui.resources.manga_display_page_number
import app.honmani.reader.sharedui.resources.manga_display_page_number_details
import app.honmani.reader.sharedui.resources.manga_display_pair_shift
import app.honmani.reader.sharedui.resources.manga_display_pair_shift_details
import app.honmani.reader.sharedui.resources.manga_display_pair_sideways
import app.honmani.reader.sharedui.resources.manga_display_pair_sideways_details
import app.honmani.reader.sharedui.resources.manga_display_pair_wide
import app.honmani.reader.sharedui.resources.manga_display_pair_wide_details
import app.honmani.reader.sharedui.resources.manga_display_rotation
import app.honmani.reader.sharedui.resources.manga_display_taps
import app.honmani.reader.sharedui.resources.manga_display_warm
import app.honmani.reader.sharedui.resources.manga_page
import app.honmani.reader.sharedui.resources.manga_page_as_cover
import app.honmani.reader.sharedui.resources.manga_page_fit
import app.honmani.reader.sharedui.resources.manga_page_fit_details
import app.honmani.reader.sharedui.resources.manga_page_fit_height
import app.honmani.reader.sharedui.resources.manga_page_fit_whole
import app.honmani.reader.sharedui.resources.manga_page_fit_width
import app.honmani.reader.sharedui.resources.manga_page_read
import app.honmani.reader.sharedui.resources.manga_page_save
import app.honmani.reader.sharedui.resources.manga_page_send
import app.honmani.reader.sharedui.resources.manga_page_send_failed
import app.honmani.reader.sharedui.resources.manga_panels
import app.honmani.reader.sharedui.resources.manga_panels_details
import app.honmani.reader.sharedui.resources.manga_panels_whole_first
import app.honmani.reader.sharedui.resources.manga_panels_whole_first_details
import app.honmani.reader.sharedui.resources.manga_rotation_auto
import app.honmani.reader.sharedui.resources.manga_rotation_landscape
import app.honmani.reader.sharedui.resources.manga_rotation_portrait
import app.honmani.reader.sharedui.resources.manga_taps_off
import app.honmani.reader.sharedui.resources.manga_taps_onward
import app.honmani.reader.sharedui.resources.manga_taps_sides
import app.honmani.reader.sharedui.resources.manga_taps_strip
import app.honmani.reader.sharedui.resources.manga_wide_pages
import app.honmani.reader.sharedui.resources.manga_wide_pages_halves
import app.honmani.reader.sharedui.resources.manga_wide_pages_whole
import app.honmani.reader.sharedui.resources.reader_settings_volume_keys
import app.honmani.reader.ui.PlainSlider
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.settings.SettingsSwitchRow
import app.honmani.reader.ui.theme.LocalEInk
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** How manga pages look and turn: from the viewer (then with what is kept for its [series]) or from Settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaDisplaySheet(
    series: MangaSeries?,
    onDismiss: () -> Unit,
    /** Whether the volume buttons turn the pages now; null: there are none, or it is not known here. */
    volumeKeys: Boolean? = null,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val settings = container.mangaShelfSettings
    val look by settings.look.collectAsState()
    val rotationOfAll by settings.rotation.collectAsState()
    val rotation = series?.rotation ?: rotationOfAll
    val background by settings.background.collectAsState()
    val edgeTaps by settings.edgeTaps.collectAsState()
    val straightOn by settings.straightOn.collectAsState()
    val pageNumber by settings.pageNumber.collectAsState()
    val pairOnlyWide by settings.pairOnlyWide.collectAsState()
    val cropAll by settings.cropMargins.collectAsState()
    val cropMargins = series?.cropMargins ?: cropAll
    val panelsOfAll by settings.panelByPanel.collectAsState()
    val panels = series?.panelByPanel ?: panelsOfAll
    val edgesOverText by settings.edgesOverText.collectAsState()
    val stripRoom by settings.stripRoom.collectAsState()
    val stripGaps by settings.stripGaps.collectAsState()
    val wholePageFirst by settings.wholePageFirst.collectAsState()
    val pairSideways by settings.pairSideways.collectAsState()
    val pageFit by settings.pageFit.collectAsState()
    val widePages by settings.widePages.collectAsState()
    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    // In a manga these three are chosen for it alone; back at what holds for all, it follows that again.
    fun setLook(rotation: MangaRotation = series?.rotation ?: rotationOfAll, crop: Boolean = series?.cropMargins ?: cropAll, byPanel: Boolean = panels) {
        if (series == null) {
            settings.setRotation(rotation)
            settings.setCropMargins(crop)
            settings.setPanelByPanel(byPanel)
        } else {
            container.applicationScope.launch(Dispatchers.IO) {
                container.mangaLibraryStore.setOwnLook(series.seriesId, rotation.takeIf { it != rotationOfAll }, crop.takeIf { it != cropAll }, byPanel.takeIf { it != panelsOfAll })
            }
        }
    }
    // No shade over the page, and half of it in sight: how dark it gets is what is being set.
    PullDownSheet(onDismiss = onDismiss, scrimColor = Color.Transparent, maxFraction = if (series != null) HALF_HEIGHT else FULL_HEIGHT) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
                Text(stringResource(Res.string.manga_display), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (!look.plain) TextButton(onClick = { settings.setLook(MangaPageLook()) }) { Text(stringResource(Res.string.manga_display_as_drawn)) }
            }
            if (series == null) {
                Text(
                    stringResource(Res.string.manga_display_elsewhere),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (series != null) Section(Res.string.manga_display_section_all)
            LookSlider(Res.string.manga_display_dim, look.dim) { settings.setLook(look.copy(dim = it)) }
            LookSlider(Res.string.manga_display_warm, look.warm) { settings.setLook(look.copy(warm = it)) }
            SettingsSwitchRow(Res.string.manga_display_invert, look.inverted, { settings.setLook(look.copy(inverted = it)) }, colors = colors)
            SettingsSwitchRow(Res.string.manga_display_grey, look.grey, { settings.setLook(look.copy(grey = it)) }, colors = colors)
            if (series != null) Section(Res.string.manga_display_section_one)
            // One page at a time: two pages side by side or a strip have no panel to stay on.
            val onePage = series == null || series.readingMode != MangaReadingMode.DOUBLE_SPREAD && series.readingMode != MangaReadingMode.CONTINUOUS_VERTICAL
            if (onePage) {
                SettingsSwitchRow(
                    Res.string.manga_panels, panels, { setLook(byPanel = it) },
                    summary = Res.string.manga_panels_details, colors = colors,
                )
            }
            if (!actions.isDesktop) ChoiceRow(Res.string.manga_display_rotation, MangaRotation.entries, rotation, ::rotationName, { setLook(rotation = it) })
            SettingsSwitchRow(Res.string.manga_crop_margins, cropMargins, { setLook(crop = it) }, colors = colors)
            if (series?.readingMode == MangaReadingMode.DOUBLE_SPREAD || pairSideways && series?.readingMode == MangaReadingMode.RTL_PAGED) {
                SettingsSwitchRow(
                    Res.string.manga_display_pair_shift, series.pairedFromCover,
                    { on -> container.applicationScope.launch(Dispatchers.IO) { container.mangaLibraryStore.setPairedFromCover(series.seriesId, on) } },
                    summary = Res.string.manga_display_pair_shift_details, colors = colors,
                )
            }
            if (series != null && (series.rotation != null || series.cropMargins != null || series.panelByPanel != null)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
                    Text(
                        stringResource(if (actions.isDesktop) Res.string.manga_display_own_margins else Res.string.manga_display_own),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            settings.setRotation(rotation)
                            settings.setCropMargins(cropMargins)
                            settings.setPanelByPanel(panels)
                            container.applicationScope.launch(Dispatchers.IO) { container.mangaLibraryStore.setOwnLook(series.seriesId, null, null, null) }
                        },
                    ) { Text(stringResource(Res.string.manga_display_for_all)) }
                }
            }
            if (series != null) Section(Res.string.manga_display_section_pages)
            if (series?.readingMode != MangaReadingMode.CONTINUOUS_VERTICAL) {
                ChoiceRow(Res.string.manga_page_fit, MangaPageFit.entries, pageFit, ::pageFitName, settings::setPageFit)
                if (pageFit != MangaPageFit.WHOLE) {
                    Text(
                        stringResource(Res.string.manga_page_fit_details),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                ChoiceRow(Res.string.manga_wide_pages, MangaWidePages.entries, widePages, ::widePagesName, settings::setWidePages)
            }
            if (panels && onePage) {
                SettingsSwitchRow(
                    Res.string.manga_panels_whole_first, wholePageFirst, settings::setWholePageFirst,
                    summary = Res.string.manga_panels_whole_first_details, colors = colors,
                )
            }
            // On paper-like screens the background is always the page's.
            if (!LocalEInk.current) ChoiceRow(Res.string.manga_display_background, MangaBackground.entries, background, ::backgroundName, settings::setBackground)
            // Single pages below one another are swiped, never tapped on.
            if (series == null || series.readingMode != MangaReadingMode.VERTICAL_SNAP) {
                ChoiceRow(
                    Res.string.manga_display_taps, MangaEdgeTaps.entries, edgeTaps,
                    { if (it == MangaEdgeTaps.SIDES && series?.readingMode == MangaReadingMode.CONTINUOUS_VERTICAL) Res.string.manga_taps_strip else edgeTapsName(it) },
                    settings::setEdgeTaps,
                )
                if (edgeTaps != MangaEdgeTaps.OFF) {
                    SettingsSwitchRow(
                        Res.string.manga_edges_over_text, edgesOverText, settings::setEdgesOverText,
                        summary = Res.string.manga_edges_over_text_details, colors = colors,
                    )
                }
            }
            if (series == null || series.readingMode == MangaReadingMode.CONTINUOUS_VERTICAL) {
                ChoiceRow(Res.string.manga_strip_room, MangaStripRoom.entries, stripRoom, ::stripRoomName, settings::setStripRoom)
                SettingsSwitchRow(Res.string.manga_strip_gaps, stripGaps, settings::setStripGaps, colors = colors)
            }
            // A strip runs on by itself.
            if (series == null || series.readingMode != MangaReadingMode.CONTINUOUS_VERTICAL) {
                SettingsSwitchRow(
                    Res.string.manga_straight_on, straightOn, settings::setStraightOn,
                    summary = Res.string.manga_straight_on_details, colors = colors,
                )
            }
            if (volumeKeys != null) SettingsSwitchRow(Res.string.reader_settings_volume_keys, volumeKeys, settings::setVolumeKeys, colors = colors)
            SettingsSwitchRow(
                Res.string.manga_display_page_number, pageNumber, settings::setPageNumber,
                summary = Res.string.manga_display_page_number_details, colors = colors,
            )
            if (series == null || series.readingMode == MangaReadingMode.DOUBLE_SPREAD) {
                SettingsSwitchRow(
                    Res.string.manga_display_pair_wide, pairOnlyWide, settings::setPairOnlyWide,
                    summary = Res.string.manga_display_pair_wide_details, colors = colors,
                )
            }
            if (series == null || series.readingMode == MangaReadingMode.RTL_PAGED) {
                SettingsSwitchRow(
                    Res.string.manga_display_pair_sideways, pairSideways, settings::setPairSideways,
                    summary = Res.string.manga_display_pair_sideways_details, colors = colors,
                )
            }
        }
    }
}

/** Says for what the settings below it hold. */
@Composable
private fun Section(label: StringResource) = Text(
    stringResource(label),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
)

@Composable
private fun LookSlider(label: StringResource, value: Float, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row {
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PlainSlider(value = value, onValueChange = onChange, valueRange = 0f..1f)
    }
}

@Composable
private fun <T> ChoiceRow(label: StringResource, choices: List<T>, chosen: T, name: (T) -> StringResource, onChoose: (T) -> Unit) {
    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        for (choice in choices) FilterChip(selected = choice == chosen, onClick = { onChoose(choice) }, label = { Text(stringResource(name(choice))) })
    }
}

private const val HALF_HEIGHT = 0.5f
private const val FULL_HEIGHT = 0.92f

private fun stripRoomName(room: MangaStripRoom): StringResource = when (room) {
    MangaStripRoom.NONE -> Res.string.manga_strip_room_none
    MangaStripRoom.SOME -> Res.string.manga_strip_room_some
    MangaStripRoom.MORE -> Res.string.manga_strip_room_more
}

private fun edgeTapsName(taps: MangaEdgeTaps): StringResource = when (taps) {
    MangaEdgeTaps.SIDES -> Res.string.manga_taps_sides
    MangaEdgeTaps.ONWARD -> Res.string.manga_taps_onward
    MangaEdgeTaps.BANDS -> Res.string.manga_taps_bands
    MangaEdgeTaps.OFF -> Res.string.manga_taps_off
}

private fun pageFitName(fit: MangaPageFit): StringResource = when (fit) {
    MangaPageFit.WHOLE -> Res.string.manga_page_fit_whole
    MangaPageFit.WIDTH -> Res.string.manga_page_fit_width
    MangaPageFit.HEIGHT -> Res.string.manga_page_fit_height
}

private fun widePagesName(pages: MangaWidePages): StringResource = when (pages) {
    MangaWidePages.WHOLE -> Res.string.manga_wide_pages_whole
    MangaWidePages.HALVES -> Res.string.manga_wide_pages_halves
}

private fun backgroundName(background: MangaBackground): StringResource = when (background) {
    MangaBackground.DARK -> Res.string.manga_background_dark
    MangaBackground.BLACK -> Res.string.manga_background_black
    MangaBackground.WHITE -> Res.string.manga_background_white
}

internal fun rotationName(rotation: MangaRotation): StringResource = when (rotation) {
    MangaRotation.AUTO -> Res.string.manga_rotation_auto
    MangaRotation.PORTRAIT -> Res.string.manga_rotation_portrait
    MangaRotation.LANDSCAPE -> Res.string.manga_rotation_landscape
}

/** The chapters on this device, to go to another one without leaving the pages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaChapterPicker(chapters: List<MangaChapter>, current: String, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    // A little above the open chapter, so it is seen that there are earlier ones.
    val list = rememberLazyListState((chapters.indexOfFirst { it.canonicalChapterKey == current } - 2).coerceAtLeast(0))
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(Res.string.manga_chapters_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
                items(chapters, key = { it.canonicalChapterKey }) { chapter ->
                    val here = chapter.canonicalChapterKey == current
                    ListItem(
                        headlineContent = {
                            Text(
                                chapter.title,
                                fontWeight = if (here) FontWeight.Bold else null,
                                color = if (here) MaterialTheme.colorScheme.primary else Color.Unspecified,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = { Text(formatChapterStatus(chapter)) },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (chapter.bookmarked) Icon(painterResource(Res.drawable.ic_bookmark), contentDescription = null, modifier = Modifier.size(20.dp))
                                if (chapter.status == MangaReadStatus.COMPLETED) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(role = Role.Button) { onOpen(chapter.canonicalChapterKey) },
                    )
                }
            }
        }
    }
}

/** What can be done with a page, from holding a finger on it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaPageMenu(
    pageNumber: Int,
    seriesId: String,
    /** What a saved picture is called, without its ending. */
    name: String,
    bytes: suspend () -> ByteArray?,
    /** Reads the text at the held place. */
    onRead: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val store = container.mangaLibraryStore

    /** Not in the menu's own scope: it closes at once. */
    fun withPage(failed: StringResource, action: suspend (ByteArray) -> Unit) {
        onDismiss()
        container.applicationScope.launch(Dispatchers.Main) {
            try {
                action(bytes() ?: error("No picture"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                container.showMessage(getString(failed))
            }
        }
    }
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(Res.string.manga_page, pageNumber),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (onRead != null) {
                MenuRow(Res.string.manga_page_read) {
                    onDismiss()
                    onRead()
                }
            }
            MenuRow(Res.string.manga_page_save) {
                withPage(Res.string.manga_page_send_failed) { picture ->
                    val (ending, type) = pictureType(picture)
                    actions.saveFile("$name.$ending", type) { out -> withContext(Dispatchers.IO) { out.write(picture) } }
                }
            }
            if (!actions.isDesktop) {
                MenuRow(Res.string.manga_page_send) {
                    withPage(Res.string.manga_page_send_failed) { picture ->
                        val (ending, type) = pictureType(picture)
                        val file = withContext(Dispatchers.IO) { File.createTempFile("honmani-page-", ".$ending").apply { writeBytes(picture) } }
                        actions.shareOrSaveFile(file, type, "$name.$ending")
                    }
                }
            }
            MenuRow(Res.string.manga_page_as_cover) {
                withPage(Res.string.manga_cover_failed) { picture ->
                    val dataDir = store.storeFile.parentFile ?: error("No folder")
                    withContext(Dispatchers.IO) { store.setCover(seriesId, writeChosenCover(dataDir, seriesId, picture) ?: error("Not a picture")) }
                    container.showMessage(getString(Res.string.manga_cover_done))
                }
            }
        }
    }
}

@Composable
private fun MenuRow(label: StringResource, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** The file ending and type of a [picture], told by its first bytes: chapters name their pages as they like. */
internal fun pictureType(picture: ByteArray): Pair<String, String> {
    fun starts(vararg bytes: Int, at: Int = 0) = picture.size >= at + bytes.size && bytes.indices.all { picture[at + it] == bytes[it].toByte() }
    return when {
        starts(0x89, 0x50, 0x4E, 0x47) -> "png" to "image/png"
        starts(0x47, 0x49, 0x46) -> "gif" to "image/gif"
        starts(0x57, 0x45, 0x42, 0x50, at = 8) -> "webp" to "image/webp"
        starts(0x66, 0x74, 0x79, 0x70, 0x61, 0x76, 0x69, 0x66, at = 4) -> "avif" to "image/avif"
        else -> "jpg" to "image/jpeg"
    }
}
