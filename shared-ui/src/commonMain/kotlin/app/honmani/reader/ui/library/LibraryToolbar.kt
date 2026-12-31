package app.honmani.reader.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.settings.CoverSize
import app.honmani.reader.data.settings.ShelfStacks
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_book
import app.honmani.reader.sharedui.resources.action_clear_selection
import app.honmani.reader.sharedui.resources.action_close_hidden
import app.honmani.reader.sharedui.resources.action_close_search
import app.honmani.reader.sharedui.resources.action_hide_book
import app.honmani.reader.sharedui.resources.action_mark_finished
import app.honmani.reader.sharedui.resources.action_remove
import app.honmani.reader.sharedui.resources.action_search
import app.honmani.reader.sharedui.resources.action_sort
import app.honmani.reader.sharedui.resources.action_unhide_book
import app.honmani.reader.sharedui.resources.book_folder_add
import app.honmani.reader.sharedui.resources.ic_folder
import app.honmani.reader.sharedui.resources.ic_hidden
import app.honmani.reader.sharedui.resources.ic_sort
import app.honmani.reader.sharedui.resources.ic_visible
import app.honmani.reader.sharedui.resources.library_as_list
import app.honmani.reader.sharedui.resources.library_cover_large
import app.honmani.reader.sharedui.resources.library_cover_medium
import app.honmani.reader.sharedui.resources.library_cover_size
import app.honmani.reader.sharedui.resources.library_cover_small
import app.honmani.reader.sharedui.resources.library_finished_left_out
import app.honmani.reader.sharedui.resources.library_folders
import app.honmani.reader.sharedui.resources.library_hidden_books
import app.honmani.reader.sharedui.resources.library_hidden_shelf
import app.honmani.reader.sharedui.resources.library_hide_finished
import app.honmani.reader.sharedui.resources.library_search_hint
import app.honmani.reader.sharedui.resources.library_select_all
import app.honmani.reader.sharedui.resources.library_selected
import app.honmani.reader.sharedui.resources.library_selection_details
import app.honmani.reader.sharedui.resources.library_stack_again
import app.honmani.reader.sharedui.resources.sort_added
import app.honmani.reader.sharedui.resources.sort_author
import app.honmani.reader.sharedui.resources.sort_best_fit
import app.honmani.reader.sharedui.resources.sort_best_fit_detail
import app.honmani.reader.sharedui.resources.sort_easiest
import app.honmani.reader.sharedui.resources.sort_hardest
import app.honmani.reader.sharedui.resources.sort_recent
import app.honmani.reader.sharedui.resources.sort_title
import app.honmani.reader.ui.OnKeyboardAway
import app.honmani.reader.ui.text.rememberTypedText
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A folder id no folder has: the folder picker then checks none of its choices. */
internal const val MIXED_FOLDERS = -1L

/**
 * Replaces the toolbar while books are selected: the count, then every action as an icon.
 * "Details" comes first (the most used) and works on one book only. Six 48 dp buttons fill
 * 288 dp of a 360 dp phone, so the count gets what is left and shrinks to the bare number
 * when "N selected" does not fit.
 */
@Composable
internal fun SelectionBar(
    count: Int,
    hiddenShelf: Boolean,
    onClear: () -> Unit,
    /** Selects every book shown; the count is its button, until all of them are selected. */
    onSelectAll: () -> Unit,
    allSelected: Boolean,
    onSetHidden: () -> Unit,
    onFolder: () -> Unit,
    onMarkFinished: () -> Unit,
    onRemove: () -> Unit,
    onDetails: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .padding(horizontal = 4.dp),
    ) {
        ActionTooltip(stringResource(Res.string.action_clear_selection)) {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_clear_selection))
            }
        }
        val label = pluralStringResource(Res.plurals.library_selected, count, count)
        var compact by remember(label) { mutableStateOf(false) }
        Text(
            text = if (compact) count.toString() else label,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!compact && it.hasVisualOverflow) compact = true },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = !allSelected,
                    onClickLabel = stringResource(Res.string.library_select_all),
                    role = Role.Button,
                    onClick = onSelectAll,
                )
                .padding(horizontal = 8.dp, vertical = 12.dp)
                .semantics {
                    contentDescription = label
                    liveRegion = LiveRegionMode.Polite
                },
        )
        ActionTooltip(stringResource(Res.string.library_selection_details)) {
            IconButton(onClick = { onDetails?.invoke() }, enabled = onDetails != null) {
                Icon(Icons.Filled.Info, contentDescription = stringResource(Res.string.library_selection_details))
            }
        }
        ActionTooltip(stringResource(Res.string.book_folder_add)) {
            IconButton(onClick = onFolder) {
                Icon(painterResource(Res.drawable.ic_folder), contentDescription = stringResource(Res.string.book_folder_add))
            }
        }
        val hideLabel = stringResource(if (hiddenShelf) Res.string.action_unhide_book else Res.string.action_hide_book)
        ActionTooltip(hideLabel) {
            IconButton(onClick = onSetHidden) {
                Icon(
                    painterResource(if (hiddenShelf) Res.drawable.ic_visible else Res.drawable.ic_hidden),
                    contentDescription = hideLabel,
                )
            }
        }
        ActionTooltip(stringResource(Res.string.action_mark_finished)) {
            IconButton(onClick = onMarkFinished) {
                Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(Res.string.action_mark_finished))
            }
        }
        ActionTooltip(stringResource(Res.string.action_remove)) {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(Res.string.action_remove),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * One compact row above the tabs: the reading-status filters with their counts (or, on the
 * hidden shelf, the way back), then the order, search and adding a book at the right. While
 * searching, a search field takes its place.
 */
@Composable
internal fun LibraryToolbar(
    uiState: LibraryUiState,
    searching: Boolean,
    onStartSearch: () -> Unit,
    onEndSearch: () -> Unit,
    onSearch: (String) -> Unit,
    onFilter: (ReadingStatus?) -> Unit,
    onShowHidden: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onSort: (LibrarySort) -> Unit = {},
    onHideFinished: (Boolean) -> Unit = {},
    asList: Boolean = false,
    onAsList: (Boolean) -> Unit = {},
    coverSize: CoverSize = CoverSize.MEDIUM,
    onCoverSize: (CoverSize) -> Unit = {},
    onStacks: (ShelfStacks) -> Unit = {},
    onStackAllSeries: () -> Unit = {},
    onToggleFolders: () -> Unit = {},
) {
    Box {
        if (searching) {
            ToolbarSearchField(uiState.query, stringResource(Res.string.library_search_hint), onSearch, onEndSearch)
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    // The round buttons stand 4 dp inside their touch area: both edges look alike.
                    .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            ) {
                // Scrolls only as a last resort (three-digit counts on the narrowest screens).
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                ) {
                    if (uiState.showHidden) {
                        // The hidden shelf replaces the filters; it is opened from the end of the library.
                        FilterChip(
                            colors = floatingChipColors(),
                            selected = true,
                            onClick = { onShowHidden(false) },
                            label = { Text(stringResource(Res.string.library_hidden_shelf, uiState.hiddenCount)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_hidden),
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(Res.string.action_close_hidden),
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                        )
                    } else if (uiState.filter != null || uiState.counts.values.sum() >= FILTERS_FROM) {
                        StatusFilters(uiState.filter, uiState.counts, onFilter)
                    }
                }
                // Compact 40 dp visual buttons with full 48 dp touch targets so all 3 status filters fit on 360 dp.
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.folders.isNotEmpty() && !uiState.showHidden) {
                        // Tinted while a folder is chosen, open row or not.
                        val active = uiState.folderId != null
                        ActionTooltip(stringResource(Res.string.library_folders)) {
                            FilledTonalIconButton(
                                onClick = onToggleFolders,
                                colors = if (active) {
                                    IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    quietButtonColors()
                                },
                            ) {
                                Icon(painterResource(Res.drawable.ic_folder), contentDescription = stringResource(Res.string.library_folders))
                            }
                        }
                    }
                    SortButton(uiState.sort, uiState.skill, onSort, uiState.hideFinished, onHideFinished, asList, onAsList, coverSize, onCoverSize, uiState.stacks, onStacks, uiState.seriesApart, onStackAllSeries)
                    ActionTooltip(stringResource(Res.string.action_search)) {
                        FilledTonalIconButton(onClick = onStartSearch, colors = quietButtonColors()) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.action_search))
                        }
                    }
                    ActionTooltip(stringResource(Res.string.action_add_book)) {
                        FilledTonalIconButton(onClick = onAdd, colors = quietButtonColors()) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.action_add_book))
                        }
                    }
                }
            }
        }
    }
}

/** The search field that takes the toolbar's place; it asks for the keyboard at once. */
@Composable
internal fun ToolbarSearchField(query: String, hint: String, onSearch: (String) -> Unit, onEndSearch: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    // One Back for the keyboard and the search. The keyboard's own search key takes the focus first: the results stay.
    var focused by remember { mutableStateOf(false) }
    OnKeyboardAway { if (focused) onEndSearch() }
    val typed = rememberTypedText(query)
    OutlinedTextField(
        value = typed.field,
        onValueChange = { value -> typed.type(value)?.let(onSearch) },
        textStyle = LocalTextStyle.current.ja(),
        singleLine = true,
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = onEndSearch) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_close_search))
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboard?.hide()
            focusManager.clearFocus()
        }),
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused },
    )
}

/** The library's order, from a small rounded menu; the chosen order is marked and tinted. */
@Composable
private fun SortButton(
    sort: LibrarySort,
    skill: Int?,
    onSort: (LibrarySort) -> Unit,
    hideFinished: Boolean,
    onHideFinished: (Boolean) -> Unit,
    asList: Boolean,
    onAsList: (Boolean) -> Unit,
    coverSize: CoverSize,
    onCoverSize: (CoverSize) -> Unit,
    stacks: ShelfStacks,
    onStacks: (ShelfStacks) -> Unit,
    /** How many series stand apart because the reader said so. */
    seriesApart: Int,
    onStackAllSeries: () -> Unit,
) {
    SortMenuButton(
        // Best fit needs a skill; until there is one it is left out.
        entries = LibrarySort.entries.filter { it != LibrarySort.BEST_FIT || skill != null },
        chosen = sort,
        // Tinted while another order than the default is chosen, as the folder button is: an order is never invisible.
        changed = sort != LibrarySort.RECENT,
        label = { stringResource(sortLabel(it)) },
        detail = { if (it == LibrarySort.BEST_FIT && skill != null) stringResource(Res.string.sort_best_fit_detail, skill) else null },
        onSort = onSort,
        hideFinished = hideFinished,
        onHideFinished = onHideFinished,
        asList = asList,
        onAsList = onAsList,
        coverSize = coverSize,
        onCoverSize = onCoverSize,
        more = {
            StackChoice(stacks, onStacks)
            if (seriesApart > 0) {
                TextButton(onClick = onStackAllSeries, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(pluralStringResource(Res.plurals.library_stack_again, seriesApart, seriesApart))
                }
            }
        },
    )
}

@Composable
internal fun <T> SortMenuButton(
    entries: List<T>,
    chosen: T,
    changed: Boolean,
    label: @Composable (T) -> String,
    onSort: (T) -> Unit,
    /** Whether finished ones stay off the shelf: a switch below the orders. */
    hideFinished: Boolean,
    onHideFinished: (Boolean) -> Unit,
    /** Whether the shelf is a list instead of covers: another switch. */
    asList: Boolean,
    onAsList: (Boolean) -> Unit,
    coverSize: CoverSize,
    onCoverSize: (CoverSize) -> Unit,
    detail: @Composable (T) -> String? = { null },
    /** More about the look of the shelf, at the end. */
    more: @Composable () -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    Box {
        val orderName = label(chosen)
        ActionTooltip(stringResource(Res.string.action_sort)) {
            FilledTonalIconButton(
                onClick = { open = true },
                colors = if (changed || hideFinished) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    quietButtonColors()
                },
                modifier = Modifier.semantics { if (changed) stateDescription = orderName },
            ) {
                Icon(painter = painterResource(Res.drawable.ic_sort), contentDescription = stringResource(Res.string.action_sort))
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = stringResource(Res.string.action_sort),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
            )
            for (entry in entries) {
                val selected = entry == chosen
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = label(entry),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            detail(entry)?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    leadingIcon = {
                        Box(modifier = Modifier.size(24.dp)) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    },
                    colors = MenuDefaults.itemColors(
                        textColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        leadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    onClick = {
                        open = false
                        onSort(entry)
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier),
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            MenuSwitch(Res.string.library_hide_finished, hideFinished) {
                open = false
                onHideFinished(it)
            }
            MenuSwitch(Res.string.library_as_list, asList) {
                open = false
                onAsList(it)
            }
            // The menu stays open: the shelf behind it shows what a size does.
            if (!asList) CoverSizes(coverSize, onCoverSize)
            more()
        }
    }
}

@Composable
private fun CoverSizes(chosen: CoverSize, onChoose: (CoverSize) -> Unit) = Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)) {
    Text(stringResource(Res.string.library_cover_size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (size in CoverSize.entries) {
            FilterChip(
                selected = size == chosen,
                onClick = { onChoose(size) },
                label = {
                    Text(
                        stringResource(
                            when (size) {
                                CoverSize.SMALL -> Res.string.library_cover_small
                                CoverSize.MEDIUM -> Res.string.library_cover_medium
                                CoverSize.LARGE -> Res.string.library_cover_large
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun MenuSwitch(label: StringResource, checked: Boolean, onChange: (Boolean) -> Unit) = DropdownMenuItem(
    text = { Text(stringResource(label), style = MaterialTheme.typography.bodyLarge) },
    leadingIcon = { Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.size(24.dp)) },
    onClick = { onChange(!checked) },
    modifier = Modifier
        .padding(horizontal = 8.dp)
        .clip(RoundedCornerShape(16.dp))
        .semantics { toggleableState = ToggleableState(checked) },
)

/** The name of an order, in the sort menu and as the sort button's state. */
internal fun sortLabel(sort: LibrarySort): StringResource = when (sort) {
    LibrarySort.RECENT -> Res.string.sort_recent
    LibrarySort.BEST_FIT -> Res.string.sort_best_fit
    LibrarySort.EASIEST -> Res.string.sort_easiest
    LibrarySort.HARDEST -> Res.string.sort_hardest
    LibrarySort.TITLE -> Res.string.sort_title
    LibrarySort.AUTHOR -> Res.string.sort_author
    LibrarySort.ADDED -> Res.string.sort_added
}

/**
 * The reading-status filters as one compact pill of segments (icon and count; tap a selected
 * one again for all books). Separate chips did not fit beside the buttons on 360 dp wide
 * screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatusFilters(filter: ReadingStatus?, counts: Map<ReadingStatus, Int>, onFilter: (ReadingStatus?) -> Unit) {
    val scope = rememberCoroutineScope()
    Box {
        // As tall as the round buttons beside it (40 dp); what takes a tap is 48 dp, like theirs.
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // Reversed: the filters used most (not started, reading) sit nearer the right thumb.
            ReadingStatus.entries.asReversed().forEachIndexed { index, status ->
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .padding(vertical = 4.dp)
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
                val selected = filter == status
                val label = stringResource(statusLabel(status))
                val name = rememberTooltipState()
                val touches = remember { MutableInteractionSource() }
                val shape = when (index) {
                    0 -> RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
                    ReadingStatus.entries.lastIndex -> RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
                    else -> RectangleShape
                }
                ActionTooltip(label, name) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        modifier = Modifier
                            .selectable(
                                selected = selected,
                                interactionSource = touches,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    onFilter(if (selected) null else status)
                                    // The icons alone are hard to guess.
                                    if (!selected) scope.launch { name.show() }
                                },
                            )
                            .padding(vertical = 4.dp)
                            .heightIn(min = 40.dp)
                            .widthIn(min = 44.dp)
                            .clip(shape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            )
                            .indication(touches, ripple())
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            painter = statusIcon(status),
                            contentDescription = label,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "${counts[status] ?: 0}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

/** A line after the last cover for the finished ones left out of the shelf ("Hide finished"). */
@Composable
internal fun FinishedLink(count: Int, onShow: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onShow) {
            Icon(statusIcon(ReadingStatus.FINISHED), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(pluralStringResource(Res.plurals.library_finished_left_out, count, count), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** A line after the last cover that opens the hidden books, so they need no filter of their own. */
@Composable
internal fun HiddenBooksLink(count: Int, onShow: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onShow) {
            Icon(
                painter = painterResource(Res.drawable.ic_hidden),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = pluralStringResource(Res.plurals.library_hidden_books, count, count),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** Unselected chips are filled, so they stay readable over the covers behind them. */
@Composable
private fun floatingChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
)

/** The toolbar's buttons: neutral, so that "Continue reading" above them stands out. */
@Composable
internal fun quietButtonColors() = IconButtonDefaults.filledTonalIconButtonColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Shows [label] in a plain tooltip above the control on long press (and hover). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActionTooltip(label: String, content: @Composable () -> Unit) = ActionTooltip(label, rememberTooltipState(), content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionTooltip(label: String, state: TooltipState, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = state,
        content = content,
    )
}

/** Lifts a message over the floating toolbar, so its buttons stay in reach. */
val ABOVE_TOOLBAR = 64.dp

/** And over the "Continue reading" above it. */
val ABOVE_CONTINUE = 60.dp

/** With fewer books than this all of them are in sight, and the reading-status filters only raise questions. */
private const val FILTERS_FROM = 6
