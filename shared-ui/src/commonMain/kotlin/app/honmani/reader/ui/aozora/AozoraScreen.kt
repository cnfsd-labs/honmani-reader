package app.honmani.reader.ui.aozora

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.aozora.AozoraException
import app.honmani.reader.data.aozora.AozoraSort
import app.honmani.reader.data.aozora.AozoraWork
import app.honmani.reader.data.difficulty.DifficultyBand
import app.honmani.reader.data.stats.PrintedAmount
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_clear
import app.honmani.reader.sharedui.resources.action_sort
import app.honmani.reader.sharedui.resources.aozora_add
import app.honmani.reader.sharedui.resources.aozora_count
import app.honmani.reader.sharedui.resources.aozora_difficulty
import app.honmani.reader.sharedui.resources.aozora_difficulty_details
import app.honmani.reader.sharedui.resources.aozora_elsewhere
import app.honmani.reader.sharedui.resources.aozora_error_book
import app.honmani.reader.sharedui.resources.aozora_error_book_large
import app.honmani.reader.sharedui.resources.aozora_error_book_network
import app.honmani.reader.sharedui.resources.aozora_error_list
import app.honmani.reader.sharedui.resources.aozora_error_list_network
import app.honmani.reader.sharedui.resources.aozora_error_list_new
import app.honmani.reader.sharedui.resources.aozora_include_old
import app.honmani.reader.sharedui.resources.aozora_intro_message
import app.honmani.reader.sharedui.resources.aozora_intro_title
import app.honmani.reader.sharedui.resources.aozora_length
import app.honmani.reader.sharedui.resources.aozora_length_pages
import app.honmani.reader.sharedui.resources.aozora_level_beyond
import app.honmani.reader.sharedui.resources.aozora_load
import app.honmani.reader.sharedui.resources.aozora_no_results
import app.honmani.reader.sharedui.resources.aozora_old_kana
import app.honmani.reader.sharedui.resources.aozora_old_kana_details
import app.honmani.reader.sharedui.resources.aozora_old_kanji_details
import app.honmani.reader.sharedui.resources.aozora_pages
import app.honmani.reader.sharedui.resources.aozora_pages_print
import app.honmani.reader.sharedui.resources.aozora_refresh
import app.honmani.reader.sharedui.resources.aozora_search
import app.honmani.reader.sharedui.resources.aozora_sort_no_skill
import app.honmani.reader.sharedui.resources.aozora_title
import app.honmani.reader.sharedui.resources.ic_sort
import app.honmani.reader.sharedui.resources.sort_best_fit
import app.honmani.reader.sharedui.resources.sort_best_fit_detail
import app.honmani.reader.sharedui.resources.sort_easiest
import app.honmani.reader.sharedui.resources.sort_hardest
import app.honmani.reader.sharedui.resources.sort_title
import app.honmani.reader.ui.DifficultyBadge
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.difficultyBand
import app.honmani.reader.ui.difficultyLevel
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.text.rememberTypedText
import app.honmani.reader.ui.theme.MotionLinearProgress
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The free books catalogue: an explanation until the user loads the list, then search and download. */
@Composable
fun AozoraScreen(
    onBack: () -> Unit,
    onBook: (AozoraBook) -> Unit,
    viewModel: AozoraViewModel = viewModel(factory = AozoraViewModel.factory(LocalHonmaniContainer.current)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBook by rememberUpdatedState(onBook)
    LaunchedEffect(viewModel) { viewModel.downloaded.collect { currentOnBook(it) } }
    AozoraContent(
        state = state,
        onBack = onBack,
        onLoad = viewModel::load,
        onQuery = viewModel::setQuery,
        onIncludeOld = viewModel::setIncludeOld,
        onSort = viewModel::setSort,
        onLevel = viewModel::setLevel,
        onSelect = viewModel::select,
        onDeselect = viewModel::deselect,
        onAdd = viewModel::add,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AozoraContent(
    state: AozoraUiState,
    onBack: () -> Unit,
    onLoad: () -> Unit,
    onQuery: (String) -> Unit,
    onIncludeOld: (Boolean) -> Unit,
    onSort: (AozoraSort) -> Unit,
    onLevel: (DifficultyBand?) -> Unit,
    onSelect: (AozoraWork) -> Unit,
    onDeselect: () -> Unit,
    onAdd: () -> Unit,
) {
    PlatformBackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            HonmaniTopAppBar(
                title = stringResource(Res.string.aozora_title),
                onBack = onBack,
                actions = {
                    if (state.hasList) {
                        IconButton(onClick = onLoad, enabled = !state.loading) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.aozora_refresh))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            when {
                state.starting -> Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { MotionSpinner() }
                !state.hasList -> Intro(state, onLoad)
                else -> Browser(state, onQuery, onIncludeOld, onSort, onLevel, onSelect)
            }
        }
    }
    state.selected?.let { work ->
        PullDownSheet(onDismiss = onDeselect) {
            WorkDetails(work, state.download, onAdd, onCancel = onDeselect)
        }
    }
}

@Composable
private fun Intro(state: AozoraUiState, onLoad: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(Res.string.aozora_intro_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.aozora_intro_message),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
        state.error?.let {
            Text(
                stringResource(listErrorText(it)),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (state.loading) {
            MotionSpinner(Modifier.padding(top = 24.dp))
        } else {
            Button(onClick = onLoad, modifier = Modifier.padding(top = 24.dp)) {
                Text(stringResource(Res.string.aozora_load))
            }
        }
    }
}

@Composable
private fun Browser(
    state: AozoraUiState,
    onQuery: (String) -> Unit,
    onIncludeOld: (Boolean) -> Unit,
    onSort: (AozoraSort) -> Unit,
    onLevel: (DifficultyBand?) -> Unit,
    onSelect: (AozoraWork) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val typed = rememberTypedText(state.query)
        OutlinedTextField(
            value = typed.field,
            onValueChange = { value -> typed.type(value)?.let(onQuery) },
            singleLine = true,
            label = { Text(stringResource(Res.string.aozora_search)) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focusManager.clearFocus()
            }),
            modifier = Modifier.weight(1f),
        )
        // The order only matters once works have a difficulty.
        if (state.hasDifficulty) {
            Box(Modifier.padding(start = 8.dp)) { SortButton(state.sort, state.skill, onSort) }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(state.includeOld, role = Role.Switch, onValueChange = onIncludeOld)
            .padding(horizontal = 16.dp),
    ) {
        Text(
            stringResource(Res.string.aozora_include_old),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = state.includeOld, onCheckedChange = null)
    }
    if (state.levels.size > 1) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            for (level in state.levels) {
                val chosen = level == state.level
                FilterChip(
                    selected = chosen,
                    onClick = { onLevel(if (chosen) null else level) },
                    label = { Text(if (level == DifficultyBand.BEYOND_N1) stringResource(Res.string.aozora_level_beyond) else level.name) },
                )
            }
        }
    }
    if (state.loading) MotionLinearProgress(Modifier.fillMaxWidth())
    state.error?.let {
        Text(
            stringResource(listErrorText(it)),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    Text(
        pluralStringResource(Res.plurals.aozora_count, state.results.size, "%,d".format(state.results.size), state.generated),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    // A level chosen earlier must not hide what is searched for now.
    if (state.query.isNotBlank() && state.elsewhere > 0) {
        TextButton(onClick = { onLevel(null) }, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(pluralStringResource(Res.plurals.aozora_elsewhere, state.elsewhere, "%,d".format(state.elsewhere)))
        }
    }
    HorizontalDivider()
    if (state.results.isEmpty()) {
        Text(
            stringResource(Res.string.aozora_no_results),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(32.dp),
        )
    } else {
        val list = rememberLazyListState()
        // Other works than before start at the top; the list would hold on to the work it showed first, above it the best hits unseen.
        var listed by remember { mutableStateOf(state.results) }
        LaunchedEffect(state.results) {
            if (listed !== state.results) {
                listed = state.results
                list.scrollToItem(0)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            items(state.results, key = { it.id }) { work ->
                ListItem(
                    headlineContent = { Text(work.title, style = LocalTextStyle.current.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(subtitle(work), style = LocalTextStyle.current.ja(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = work.difficulty?.let { difficulty ->
                        {
                            DifficultyBadge(
                                difficulty,
                                description = stringResource(Res.string.aozora_difficulty, difficulty),
                                skill = state.skill,
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onSelect(work) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun subtitle(work: AozoraWork): String {
    val parts = listOfNotNull(
        // Short, so the author fits beside it; the details have the characters too.
        work.characters?.let { shortLength(it) },
        work.author.takeIf { it.isNotEmpty() },
        stringResource(Res.string.aozora_old_kana).takeIf { work.oldKana },
    )
    return parts.joinToString(" · ")
}

@Composable
private fun WorkDetails(work: AozoraWork, download: AozoraDownload?, onAdd: () -> Unit, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Text(work.title, style = MaterialTheme.typography.titleLarge.ja())
        if (work.author.isNotEmpty()) {
            Text(work.author, style = MaterialTheme.typography.bodyLarge.ja(), modifier = Modifier.padding(top = 4.dp))
        }
        val details = listOfNotNull(
            work.characters?.let { stringResource(Res.string.aozora_length, lengthText(it)) },
            stringResource(Res.string.aozora_old_kana_details).takeIf { work.oldKana },
            stringResource(Res.string.aozora_old_kanji_details).takeIf { work.oldKanji },
        )
        work.difficulty?.let { difficulty ->
            Text(
                stringResource(Res.string.aozora_difficulty_details, difficultyBand(difficulty)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        for (line in details) {
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        when (download) {
            is AozoraDownload.Running -> {
                val progress = download.progress
                if (progress == null) {
                    MotionLinearProgress(Modifier.fillMaxWidth().padding(top = 16.dp))
                } else {
                    ProgressBar(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                OutlinedButton(onClick = onCancel, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
            else -> {
                if (download is AozoraDownload.Failed) {
                    Text(
                        stringResource(bookErrorText(download.reason)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                Button(onClick = onAdd, modifier = Modifier.padding(top = 16.dp, bottom = 16.dp)) {
                    Text(stringResource(Res.string.aozora_add))
                }
            }
        }
    }
}

/** "2,000 characters (3 pages)": the pages of a paperback, up to a whole one. */
@Composable
private fun shortLength(characters: Int): String =
    (PrintedAmount.of(characters.toLong()) as? PrintedAmount.Pages)?.count?.let { pluralStringResource(Res.plurals.aozora_pages_print, it, it) }
        ?: characters(roundedLength(characters))

@Composable
private fun lengthText(characters: Int): String {
    val length = characters(roundedLength(characters))
    val pages = (PrintedAmount.of(characters.toLong()) as? PrintedAmount.Pages)?.count ?: return length
    return stringResource(Res.string.aozora_length_pages, length, pluralStringResource(Res.plurals.aozora_pages, pages, pages))
}

/** A length to choose by, not to count with: two figures of it (1,974 is 2,000). */
internal fun roundedLength(characters: Int): Long {
    var unit = 1
    while (characters / unit >= 100) unit *= 10
    return (characters + unit / 2) / unit * unit.toLong()
}

private fun listErrorText(reason: AozoraException.Reason): StringResource = when (reason) {
    AozoraException.Reason.NETWORK -> Res.string.aozora_error_list_network
    AozoraException.Reason.TOO_NEW -> Res.string.aozora_error_list_new
    else -> Res.string.aozora_error_list
}

private fun bookErrorText(reason: AozoraException.Reason): StringResource = when (reason) {
    AozoraException.Reason.NETWORK -> Res.string.aozora_error_book_network
    AozoraException.Reason.TOO_LARGE -> Res.string.aozora_error_book_large
    else -> Res.string.aozora_error_book
}

/** The list's order, from the same small rounded menu as the library's; the chosen order is marked and tinted. */
@Composable
private fun SortButton(sort: AozoraSort, skill: Int?, onSort: (AozoraSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(painter = painterResource(Res.drawable.ic_sort), contentDescription = stringResource(Res.string.action_sort))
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
            for (entry in AozoraSort.entries) {
                val selected = entry == sort
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = stringResource(
                                    when (entry) {
                                        AozoraSort.BEST_FIT -> Res.string.sort_best_fit
                                        AozoraSort.EASIEST -> Res.string.sort_easiest
                                        AozoraSort.ALPHABETICAL -> Res.string.sort_title
                                        AozoraSort.HARDEST -> Res.string.sort_hardest
                                    },
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (entry == AozoraSort.BEST_FIT) {
                                Text(
                                    text = if (skill != null) {
                                        stringResource(Res.string.sort_best_fit_detail, skill)
                                    } else {
                                        stringResource(Res.string.aozora_sort_no_skill)
                                    },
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
