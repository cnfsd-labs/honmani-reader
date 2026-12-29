package app.honmani.reader.ui.dictionaries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.DictionaryUpdate
import app.honmani.reader.data.dictionary.DownloadProgress
import app.honmani.reader.data.dictionary.ImportError
import app.honmani.reader.data.dictionary.ImportStatus
import app.honmani.reader.data.dictionary.TermMetaEntity
import app.honmani.reader.sharedui.platform.FileKind
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.rememberFilePicker
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_check_updates
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_dismiss
import app.honmani.reader.sharedui.resources.action_download
import app.honmani.reader.sharedui.resources.action_import_dictionary
import app.honmani.reader.sharedui.resources.action_move_down
import app.honmani.reader.sharedui.resources.action_move_top
import app.honmani.reader.sharedui.resources.action_move_up
import app.honmani.reader.sharedui.resources.action_update
import app.honmani.reader.sharedui.resources.catalog_details
import app.honmani.reader.sharedui.resources.catalog_in_progress
import app.honmani.reader.sharedui.resources.catalog_installed
import app.honmani.reader.sharedui.resources.catalog_jiten_frequency
import app.honmani.reader.sharedui.resources.catalog_jitendex
import app.honmani.reader.sharedui.resources.catalog_jitendex_instead
import app.honmani.reader.sharedui.resources.catalog_jmdict_english
import app.honmani.reader.sharedui.resources.catalog_jmdict_english_instead
import app.honmani.reader.sharedui.resources.catalog_jmnedict
import app.honmani.reader.sharedui.resources.catalog_kanjidic
import app.honmani.reader.sharedui.resources.catalog_kanjium_pitch
import app.honmani.reader.sharedui.resources.catalog_kind_frequency
import app.honmani.reader.sharedui.resources.catalog_kind_japanese
import app.honmani.reader.sharedui.resources.catalog_kind_kanji
import app.honmani.reader.sharedui.resources.catalog_kind_names
import app.honmani.reader.sharedui.resources.catalog_kind_pitch
import app.honmani.reader.sharedui.resources.catalog_recommended
import app.honmani.reader.sharedui.resources.catalog_title
import app.honmani.reader.sharedui.resources.catalog_wiktionary_japanese
import app.honmani.reader.sharedui.resources.delete_dictionary_message
import app.honmani.reader.sharedui.resources.delete_dictionary_title
import app.honmani.reader.sharedui.resources.dictionaries_details
import app.honmani.reader.sharedui.resources.dictionaries_details_both
import app.honmani.reader.sharedui.resources.dictionaries_details_frequency
import app.honmani.reader.sharedui.resources.dictionaries_details_kanji
import app.honmani.reader.sharedui.resources.dictionaries_details_meta
import app.honmani.reader.sharedui.resources.dictionaries_details_pitch
import app.honmani.reader.sharedui.resources.dictionaries_empty
import app.honmani.reader.sharedui.resources.dictionaries_extras
import app.honmani.reader.sharedui.resources.dictionaries_meanings
import app.honmani.reader.sharedui.resources.dictionaries_order_hint
import app.honmani.reader.sharedui.resources.dictionaries_title
import app.honmani.reader.sharedui.resources.dictionary_deleted
import app.honmani.reader.sharedui.resources.dictionary_deleting
import app.honmani.reader.sharedui.resources.dictionary_from
import app.honmani.reader.sharedui.resources.dictionary_menu
import app.honmani.reader.sharedui.resources.dictionary_update_available
import app.honmani.reader.sharedui.resources.dictionary_updating
import app.honmani.reader.sharedui.resources.dictionary_version
import app.honmani.reader.sharedui.resources.download_cancel_description
import app.honmani.reader.sharedui.resources.download_progress
import app.honmani.reader.sharedui.resources.download_running
import app.honmani.reader.sharedui.resources.import_dictionary_details
import app.honmani.reader.sharedui.resources.import_failed
import app.honmani.reader.sharedui.resources.import_failed_already_installed
import app.honmani.reader.sharedui.resources.import_failed_incomplete_release
import app.honmani.reader.sharedui.resources.import_failed_invalid
import app.honmani.reader.sharedui.resources.import_failed_no_terms
import app.honmani.reader.sharedui.resources.import_keep_open
import app.honmani.reader.sharedui.resources.import_keep_open_desktop
import app.honmani.reader.sharedui.resources.import_preparing
import app.honmani.reader.sharedui.resources.import_queued
import app.honmani.reader.sharedui.resources.import_running
import app.honmani.reader.sharedui.resources.updates_checking
import app.honmani.reader.sharedui.resources.updates_none
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.onboarding.messageRes
import app.honmani.reader.ui.rememberWithNotifications
import app.honmani.reader.ui.theme.MotionLinearProgress
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import java.text.NumberFormat
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** MIME types file managers use for Yomitan's .zip files. */
private val DICTIONARY_FILES =
    FileKind(listOf("application/zip", "application/x-zip-compressed", "application/octet-stream"), listOf("zip"))

@Composable
fun DictionariesScreen(
    onBack: () -> Unit,
    viewModel: DictionariesViewModel = viewModel(factory = DictionariesViewModel.factory(LocalHonmaniContainer.current)),
) {
    PlatformBackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.deleted.collect { title ->
            // Deleting can't be undone cheaply (the entries go): a confirmation once it finishes.
            snackbarHostState.showSnackbar(textOf(Res.string.dictionary_deleted, title))
        }
    }
    val pickDictionary = rememberFilePicker(DICTIONARY_FILES) { viewModel.import(it.handle) }
    val withNotifications = rememberWithNotifications()
    DictionariesContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onImport = { withNotifications { pickDictionary() } },
        onDownload = { dictionary -> withNotifications { viewModel.download(dictionary) } },
        onDismissFailures = viewModel::dismissFailures,
        onCancel = viewModel::cancel,
        onSetEnabled = viewModel::setEnabled,
        onDelete = viewModel::delete,
        onMove = viewModel::move,
        onMoveToTop = viewModel::moveToTop,
        onUpdate = { update -> withNotifications { viewModel.update(update) } },
        onCheckUpdates = viewModel::checkForUpdates,
    )
}

@Composable
private fun DictionariesContent(
    uiState: DictionariesUiState,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onDownload: (CatalogDictionary) -> Unit,
    onDismissFailures: () -> Unit,
    onCancel: (id: String) -> Unit,
    onSetEnabled: (id: Long, enabled: Boolean) -> Unit,
    onDelete: (id: Long) -> Unit,
    onMove: (id: Long, up: Boolean) -> Unit,
    onMoveToTop: (id: Long) -> Unit,
    onUpdate: (DictionaryUpdate) -> Unit,
    onCheckUpdates: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var pendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val pendingDelete = (uiState as? DictionariesUiState.Loaded)?.dictionaries?.find { it.id == pendingDeleteId }

    // The cards come above the rows in view, which a keyed list keeps in place even at its very top:
    // without this a failed download showed nothing.
    val listState = rememberLazyListState()
    val imports = (uiState as? DictionariesUiState.Loaded)?.imports
    var seenCards by remember { mutableStateOf<Set<ImportCard>?>(null) }
    LaunchedEffect(imports) {
        if (imports == null) return@LaunchedEffect
        val new = seenCards?.let { firstNewCard(it, imports) }
        seenCards = importCards(imports)
        if (new != null) listState.scrollToItem(new)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            HonmaniTopAppBar(title = stringResource(Res.string.dictionaries_title), onBack = onBack)
        },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when (uiState) {
            DictionariesUiState.Loading -> Box(modifier, contentAlignment = Alignment.Center) {
                MotionSpinner()
            }
            is DictionariesUiState.Loaded -> LazyColumn(
                state = listState,
                modifier = modifier,
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(uiState.imports, key = { "import-${it.id}" }) { status ->
                    ImportStatusCard(status, onDismissFailures, onCancel)
                }
                if (uiState.imports.any { it !is ImportStatus.Failed }) {
                    // Some phones (OnePlus, OPPO) freeze apps in the background despite the
                    // import's foreground service; the import then waits until the app is back.
                    item(key = "import-hint") {
                        Text(
                            stringResource(if (LocalPlatformActions.current.isDesktop) Res.string.import_keep_open_desktop else Res.string.import_keep_open),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // Those with meanings are read in their order; the others add something beside the word.
                val (meanings, extras) = uiState.dictionaries.partition { it.hasMeanings }
                for ((index, group) in listOf(meanings, extras).filter { it.isNotEmpty() }.withIndex()) {
                    item(key = "installed-$index") {
                        Column {
                            FlowRow(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                itemVerticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SectionTitle(stringResource(if (group === meanings) Res.string.dictionaries_meanings else Res.string.dictionaries_extras))
                                if (index == 0) UpdateCheckButton(uiState, onCheckUpdates)
                            }
                            if (group === meanings && group.size > 1) {
                                Text(
                                    text = stringResource(Res.string.dictionaries_order_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                    itemsIndexed(group, key = { _, it -> it.id }) { i, dictionary ->
                        DictionaryRow(
                            dictionary = dictionary,
                            canMoveUp = i > 0,
                            canMoveDown = i < group.lastIndex,
                            onMove = { up -> onMove(dictionary.id, up) },
                            onMoveToTop = { onMoveToTop(dictionary.id) },
                            deleting = dictionary.id in uiState.deleting,
                            update = uiState.updates[dictionary.id],
                            updating = dictionary.id in uiState.updating,
                            onSetEnabled = { onSetEnabled(dictionary.id, it) },
                            onDelete = { pendingDeleteId = dictionary.id },
                            onUpdate = onUpdate,
                        )
                    }
                }
                if (uiState.dictionaries.isEmpty() && uiState.imports.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(Res.string.dictionaries_empty),
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                item(key = "catalog-title") { SectionTitle(stringResource(Res.string.catalog_title)) }
                if (uiState.catalog.any { it.state != CatalogItem.State.INSTALLED }) {
                    val installed = uiState.catalog.filter { it.state == CatalogItem.State.INSTALLED }.mapTo(HashSet()) { it.dictionary.id }
                    items(
                        uiState.catalog.filter { it.state != CatalogItem.State.INSTALLED },
                        key = { "catalog-${it.dictionary.id}" },
                    ) { item ->
                        CatalogRow(item, installed, onDownload = { onDownload(item.dictionary) })
                    }
                }
                item(key = "import-file") {
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                        headlineContent = { Text(stringResource(Res.string.action_import_dictionary)) },
                        supportingContent = { Text(stringResource(Res.string.import_dictionary_details)) },
                        modifier = Modifier.clickable(role = Role.Button, onClick = onImport),
                    )
                }
            }
        }
    }

    pendingDelete?.let { dictionary ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(Res.string.delete_dictionary_title, DictionaryCatalog.nameOf(dictionary.title)), style = LocalTextStyle.current.ja()) },
            text = { Text(stringResource(Res.string.delete_dictionary_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(dictionary.id)
                        pendingDeleteId = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }
}

/** A card of the import list as the reader saw it: an import's [id], and whether it said "failed". */
data class ImportCard(val id: String, val failed: Boolean)

fun importCards(imports: List<ImportStatus>): Set<ImportCard> = imports.mapTo(HashSet()) { ImportCard(it.id, it is ImportStatus.Failed) }

/**
 * Where in [imports] the first card is that the list must bring into view: a failure or a new import
 * not among [seen]. An update's card waits its turn, as the dictionary's own row says it is updating.
 */
fun firstNewCard(seen: Set<ImportCard>, imports: List<ImportStatus>): Int? =
    imports.indexOfFirst {
        val failed = it is ImportStatus.Failed
        (failed || it.replaces == null) && ImportCard(it.id, failed) !in seen
    }.takeIf { it >= 0 }

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** "Check for updates", "Checking…", or "Up to date" after a check that found nothing. */
@Composable
private fun UpdateCheckButton(uiState: DictionariesUiState.Loaded, onCheckUpdates: () -> Unit) {
    val label = when {
        uiState.updateCheck == UpdateCheck.CHECKING -> Res.string.updates_checking
        uiState.updateCheck == UpdateCheck.CHECKED && uiState.updates.isEmpty() -> Res.string.updates_none
        else -> Res.string.action_check_updates
    }
    TextButton(
        onClick = onCheckUpdates,
        enabled = uiState.updateCheck != UpdateCheck.CHECKING,
        modifier = Modifier.padding(end = 8.dp, top = 8.dp),
    ) {
        Text(stringResource(label))
    }
}

@Composable
private fun CatalogRow(item: CatalogItem, installed: Set<String>, onDownload: () -> Unit) {
    val dictionary = item.dictionary
    val overline = listOfNotNull(
        when (dictionary.kind) {
            CatalogDictionary.Kind.TERMS -> null
            CatalogDictionary.Kind.JAPANESE -> stringResource(Res.string.catalog_kind_japanese)
            CatalogDictionary.Kind.KANJI -> stringResource(Res.string.catalog_kind_kanji)
            CatalogDictionary.Kind.FREQUENCY -> stringResource(Res.string.catalog_kind_frequency)
            CatalogDictionary.Kind.PITCH -> stringResource(Res.string.catalog_kind_pitch)
            CatalogDictionary.Kind.NAMES -> stringResource(Res.string.catalog_kind_names)
        },
        stringResource(Res.string.catalog_recommended).takeIf { dictionary.recommended },
    ).joinToString(" · ")
    ListItem(
        overlineContent = if (overline.isNotEmpty()) {
            { Text(overline) }
        } else {
            null
        },
        headlineContent = { Text(dictionary.name) },
        supportingContent = {
            Column {
                catalogDescription(dictionary.id, installed)?.let { Text(stringResource(it)) }
                Text(
                    text = stringResource(Res.string.catalog_details, dictionary.sizeMb, dictionary.license),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        trailingContent = {
            when (item.state) {
                CatalogItem.State.AVAILABLE -> TextButton(onClick = onDownload) {
                    Text(stringResource(Res.string.action_download))
                }
                CatalogItem.State.IN_PROGRESS -> Text(stringResource(Res.string.catalog_in_progress))
                CatalogItem.State.INSTALLED -> Text(stringResource(Res.string.catalog_installed))
            }
        },
    )
}

/**
 * The catalogue's line for dictionary [id]. Jitendex and JMdict are alternatives as the main
 * dictionary: with one [installed] the other says it is one instead, and that both show until one
 * is deleted (there is no switch between them).
 */
fun catalogDescription(id: String, installed: Set<String>): StringResource? = when (id) {
    "jitendex" -> if ("jmdict-english" in installed) Res.string.catalog_jitendex_instead else Res.string.catalog_jitendex
    "jmdict-english" -> if ("jitendex" in installed) Res.string.catalog_jmdict_english_instead else Res.string.catalog_jmdict_english
    "jmnedict" -> Res.string.catalog_jmnedict
    "kanjidic-english" -> Res.string.catalog_kanjidic
    "wiktionary-japanese" -> Res.string.catalog_wiktionary_japanese
    "jiten-frequency" -> Res.string.catalog_jiten_frequency
    "kanjium-pitch" -> Res.string.catalog_kanjium_pitch
    else -> null
}

@Composable
private fun ImportStatusCard(status: ImportStatus, onDismissFailures: () -> Unit, onCancel: (id: String) -> Unit) {
    val failed = status is ImportStatus.Failed
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = if (failed) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (status) {
                is ImportStatus.Queued -> {
                    Text(stringResource(Res.string.import_queued))
                    MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                    CancelButton { onCancel(status.id) }
                }
                is ImportStatus.Running -> {
                    val progress = status.progress
                    val download = status.download
                    if (download != null) {
                        DownloadStatus(download)
                    } else if (progress == null) {
                        Text(stringResource(Res.string.import_preparing))
                        MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(stringResource(Res.string.import_running, progress.title))
                        ProgressBar(
                            progress = { progress.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    CancelButton(download?.let { stringResource(Res.string.download_cancel_description, it.name) }) { onCancel(status.id) }
                }
                is ImportStatus.Failed -> {
                    Text(importErrorMessage(status))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismissFailures) {
                            Text(stringResource(Res.string.action_dismiss))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Stops a queued or running import; a download stopped this way starts from zero next time (only an
 * interrupted one resumes). [description] names what it stops for TalkBack.
 */
@Composable
private fun CancelButton(description: String? = null, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(
            onClick = onClick,
            modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
        ) {
            Text(stringResource(Res.string.action_cancel))
        }
    }
}

@Composable
private fun DownloadStatus(download: DownloadProgress) {
    if (download.bytesTotal > 0) {
        Text(
            stringResource(
                Res.string.download_progress,
                download.name,
                (download.bytesDone / MEGABYTE).toInt(),
                (download.bytesTotal / MEGABYTE).toInt(),
            ),
        )
        ProgressBar(
            progress = { download.bytesDone.toFloat() / download.bytesTotal },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Text(stringResource(Res.string.download_running, download.name))
        MotionLinearProgress(modifier = Modifier.fillMaxWidth())
    }
}

private const val MEGABYTE = 1_000_000L

@Composable
private fun importErrorMessage(failure: ImportStatus.Failed): String {
    val detail = failure.detail.orEmpty()
    return when (failure.error) {
        ImportError.INVALID -> stringResource(Res.string.import_failed_invalid, detail)
        ImportError.ALREADY_INSTALLED -> stringResource(Res.string.import_failed_already_installed, detail)
        ImportError.NO_TERMS -> stringResource(Res.string.import_failed_no_terms, detail)
        ImportError.INCOMPLETE_RELEASE -> stringResource(Res.string.import_failed_incomplete_release, detail)
        // The exception's text is for the log, not a sentence for the reader.
        ImportError.DOWNLOAD_FAILED -> stringResource(failure.reason.messageRes())
        ImportError.FAILED -> stringResource(Res.string.import_failed)
        // Not shown: cancelled imports are filtered out of the list.
        ImportError.CANCELLED -> stringResource(Res.string.action_cancel)
    }
}

/** A revision as its date where it has one. */
private fun revisionText(revision: String): String = DictionaryCatalog.dateOf(revision)?.format(mediumDateFormat()) ?: revision

@Composable
private fun DictionaryRow(
    dictionary: DictionaryEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (up: Boolean) -> Unit,
    onMoveToTop: () -> Unit,
    deleting: Boolean,
    update: DictionaryUpdate?,
    updating: Boolean,
    onSetEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onUpdate: (DictionaryUpdate) -> Unit,
) {
    val repository = LocalHonmaniContainer.current.dictionaryRepository
    val kinds by produceState(emptySet<TermMetaEntity.Kind>(), dictionary.id) {
        if (dictionary.termCount == 0 && dictionary.kanjiCount == 0) value = repository.kinds(dictionary.id)
    }
    // Frequency and pitch dictionaries have no terms of their own, only data about words;
    // kanji dictionaries only characters.
    val (details, number) = when {
        dictionary.termCount > 0 -> Res.string.dictionaries_details to dictionary.termCount
        dictionary.kanjiCount > 0 -> Res.string.dictionaries_details_kanji to dictionary.kanjiCount
        kinds.size > 1 -> Res.string.dictionaries_details_both to dictionary.metaCount
        TermMetaEntity.Kind.FREQUENCY in kinds -> Res.string.dictionaries_details_frequency to dictionary.metaCount
        TermMetaEntity.Kind.PITCH in kinds -> Res.string.dictionaries_details_pitch to dictionary.metaCount
        else -> Res.string.dictionaries_details_meta to dictionary.metaCount
    }
    val count = remember(number) { NumberFormat.getIntegerInstance().format(number) }
    val name = DictionaryCatalog.nameOf(dictionary.title)
    val age = when {
        DictionaryCatalog.dateOf(dictionary.revision) != null -> stringResource(Res.string.dictionary_from, revisionText(dictionary.revision))
        // One that was added from a file: its version may matter to who made it; a word without a number is none.
        name == dictionary.title && dictionary.revision.any(Char::isDigit) -> stringResource(Res.string.dictionary_version, dictionary.revision)
        else -> null
    }
    ListItem(
        headlineContent = { Text(name, style = LocalTextStyle.current.ja()) },
        supportingContent = {
            Column {
                if (deleting) {
                    Text(stringResource(Res.string.dictionary_deleting))
                } else {
                    Text(listOfNotNull(stringResource(details, count), age).joinToString(" · "))
                    if (update != null) {
                        Text(
                            text = stringResource(Res.string.dictionary_update_available, revisionText(update.revision)),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        },
        // The update button sits under the switch and the menu, at the right edge, so the
        // version lines on the left keep their full width.
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (deleting) {
                        MotionSpinner(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Switch(
                            checked = dictionary.enabled,
                            onCheckedChange = onSetEnabled,
                            // Read out with the dictionary's name, not just "switch".
                            modifier = Modifier.semantics { contentDescription = name },
                        )
                        DictionaryMenu(name, canMoveUp, canMoveDown, onMove, onMoveToTop, onDelete)
                    }
                }
                if (update != null && !deleting) {
                    if (updating) {
                        Text(
                            text = stringResource(Res.string.dictionary_updating),
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                        )
                    } else {
                        TextButton(onClick = { onUpdate(update) }) {
                            Text(stringResource(Res.string.action_update))
                        }
                    }
                }
            }
        },
    )
}

/** Order (the first dictionary's definitions show first in lookups) and delete. */
@Composable
private fun DictionaryMenu(
    title: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (up: Boolean) -> Unit,
    onMoveToTop: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.dictionary_menu, title))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (canMoveUp) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.action_move_top)) },
                    onClick = {
                        open = false
                        onMoveToTop()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.action_move_up)) },
                    onClick = {
                        open = false
                        onMove(true)
                    },
                )
            }
            if (canMoveDown) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.action_move_down)) },
                    onClick = {
                        open = false
                        onMove(false)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.action_delete)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}
