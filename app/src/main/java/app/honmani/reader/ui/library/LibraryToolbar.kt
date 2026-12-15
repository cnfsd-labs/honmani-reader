package app.honmani.reader.ui.library

import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.ui.theme.ja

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
        ActionTooltip(stringResource(R.string.action_clear_selection)) {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear_selection))
            }
        }
        val label = pluralStringResource(R.plurals.library_selected, count, count)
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
                    onClickLabel = stringResource(R.string.library_select_all),
                    role = Role.Button,
                    onClick = onSelectAll,
                )
                .padding(horizontal = 8.dp, vertical = 12.dp)
                .semantics {
                    contentDescription = label
                    liveRegion = LiveRegionMode.Polite
                },
        )
        ActionTooltip(stringResource(R.string.library_selection_details)) {
            IconButton(onClick = { onDetails?.invoke() }, enabled = onDetails != null) {
                Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.library_selection_details))
            }
        }
        ActionTooltip(stringResource(R.string.book_folder_add)) {
            IconButton(onClick = onFolder) {
                Icon(painterResource(R.drawable.ic_folder), contentDescription = stringResource(R.string.book_folder_add))
            }
        }
        val hideLabel = stringResource(if (hiddenShelf) R.string.action_unhide_book else R.string.action_hide_book)
        ActionTooltip(hideLabel) {
            IconButton(onClick = onSetHidden) {
                Icon(
                    painterResource(if (hiddenShelf) R.drawable.ic_visible else R.drawable.ic_hidden),
                    contentDescription = hideLabel,
                )
            }
        }
        ActionTooltip(stringResource(R.string.action_mark_finished)) {
            IconButton(onClick = onMarkFinished) {
                Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.action_mark_finished))
            }
        }
        ActionTooltip(stringResource(R.string.action_remove)) {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_remove),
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
    onToggleFolders: () -> Unit = {},
) {
    Box {
        if (searching) {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onSearch,
                textStyle = LocalTextStyle.current.ja(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onEndSearch) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close_search))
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
                    .focusRequester(focus),
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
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
                            label = { Text(stringResource(R.string.library_hidden_shelf, uiState.hiddenCount)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_hidden),
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_close_hidden),
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                        )
                    } else {
                        StatusFilters(uiState, onFilter)
                    }
                }
                // Compact 40 dp visual buttons with full 48 dp touch targets so all 3 status filters fit on 360 dp.
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.folders.isNotEmpty() && !uiState.showHidden) {
                        // Tinted while a folder is chosen, open row or not.
                        val active = uiState.folderId != null
                        ActionTooltip(stringResource(R.string.library_folders)) {
                            FilledTonalIconButton(
                                onClick = onToggleFolders,
                                colors = if (active) {
                                    IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    IconButtonDefaults.filledTonalIconButtonColors()
                                },
                            ) {
                                Icon(painterResource(R.drawable.ic_folder), contentDescription = stringResource(R.string.library_folders))
                            }
                        }
                    }
                    SortButton(uiState.sort, uiState.skill, onSort)
                    ActionTooltip(stringResource(R.string.action_search)) {
                        FilledTonalIconButton(onClick = onStartSearch) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.action_search))
                        }
                    }
                    ActionTooltip(stringResource(R.string.action_add_book)) {
                        FilledTonalIconButton(onClick = onAdd) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add_book))
                        }
                    }
                }
            }
        }
    }
}

/** The library's order, from a small rounded menu; the chosen order is marked and tinted. */
@Composable
private fun SortButton(sort: LibrarySort, skill: Int?, onSort: (LibrarySort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        // Tinted while another order than the default is chosen, as the folder button is: an order is never invisible.
        val changed = sort != LibrarySort.RECENT
        val orderName = stringResource(sortLabel(sort))
        ActionTooltip(stringResource(R.string.action_sort)) {
            FilledTonalIconButton(
                onClick = { open = true },
                colors = if (changed) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier
                    .size(48.dp)
                    .semantics { if (changed) stateDescription = orderName },
            ) {
                Icon(painter = painterResource(R.drawable.ic_sort), contentDescription = stringResource(R.string.action_sort))
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = stringResource(R.string.action_sort),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
            )
            // Best fit needs a skill; until there is one it is left out.
            for (entry in LibrarySort.entries.filter { it != LibrarySort.BEST_FIT || skill != null }) {
                val selected = entry == sort
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = stringResource(sortLabel(entry)),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (entry == LibrarySort.BEST_FIT && skill != null) {
                                Text(
                                    text = stringResource(R.string.sort_best_fit_detail, skill),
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
        }
    }
}

/** The name of an order, in the sort menu and as the sort button's state. */
internal fun sortLabel(sort: LibrarySort): Int = when (sort) {
    LibrarySort.RECENT -> R.string.sort_recent
    LibrarySort.BEST_FIT -> R.string.sort_best_fit
    LibrarySort.EASIEST -> R.string.sort_easiest
    LibrarySort.HARDEST -> R.string.sort_hardest
    LibrarySort.TITLE -> R.string.sort_title
}

/**
 * The reading-status filters as one compact pill of segments (icon and count; tap a selected
 * one again for all books). Separate chips did not fit beside the buttons on 360 dp wide
 * screens.
 */
@Composable
private fun StatusFilters(uiState: LibraryUiState, onFilter: (ReadingStatus?) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // Reversed: the filters used most (not started, reading) sit nearer the right thumb.
            ReadingStatus.entries.asReversed().forEachIndexed { index, status ->
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
                val selected = uiState.filter == status
                val label = stringResource(statusLabel(status))
                ActionTooltip(label) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 44.dp)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onFilter(if (selected) null else status) },
                            )
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            )
                            .padding(horizontal = 6.dp, vertical = 10.dp),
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
                            text = "${uiState.counts[status] ?: 0}",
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

/** A line after the last cover that opens the hidden books, so they need no filter of their own. */
@Composable
internal fun HiddenBooksLink(count: Int, onShow: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onShow) {
            Icon(
                painter = painterResource(R.drawable.ic_hidden),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = pluralStringResource(R.plurals.library_hidden_books, count, count),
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

/** Shows [label] in a plain tooltip above the control on long press (and hover). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionTooltip(label: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}
