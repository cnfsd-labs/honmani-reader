package app.honmani.reader.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.ui.library.exportResultText
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.data.backup.BackupCodec
import app.honmani.reader.data.backup.FolderBackupState
import app.honmani.reader.data.backup.RestoreSummary
import app.honmani.reader.data.backup.SyncFolderState
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/**
 * Settings → Back up and restore: settings, progress, statistics and saved words in one file the
 * reader keeps where they like (no network), for a new phone or after installing Honmani again.
 */
@Composable
fun BackupSection(viewModel: BackupViewModel = viewModel(factory = BackupViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tooLarge by viewModel.tooLarge.collectAsStateWithLifecycle()
    val folderState by viewModel.folderState.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupCodec.MIME_TYPE)) { uri ->
        uri?.let(viewModel::export)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::restore)
    }

    ListItem(
        headlineContent = { Text(stringResource(R.string.backup_title)) },
        supportingContent = {
            Column {
                Text(stringResource(R.string.backup_details))
                if (tooLarge) {
                    Text(stringResource(R.string.backup_too_large))
                    if (folderState is FolderBackupState.On) Text(stringResource(R.string.backup_too_large_folder))
                }
            }
        },
        modifier = Modifier.clickable { choosing = true },
    )
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.backup_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.backup_message))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    choosing = false
                    save.launch(viewModel.fileName())
                }) { Text(stringResource(R.string.backup_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.action_cancel)) }
                    TextButton(onClick = {
                        choosing = false
                        // Some file managers don't know zip's type, or call it something else.
                        open.launch(arrayOf(BackupCodec.MIME_TYPE, "application/x-zip-compressed", "application/octet-stream"))
                    }) { Text(stringResource(R.string.backup_restore)) }
                }
            },
        )
    }
    BackupStateDialog(
        state,
        onDismiss = viewModel::dismiss,
        onConfirm = { confirm, withCatalogs -> viewModel.confirmRestore(confirm.backup, withCatalogs) },
        onRetry = viewModel::retry,
    )
    FolderBackupRow()
    SyncFolderRow()
    ExportLibraryRow()
    // A backup that was already in a newly chosen backup folder: offered once, when nothing else shows.
    val found by viewModel.foundBackup.collectAsStateWithLifecycle()
    LaunchedEffect(found, state) {
        val current = found
        if (current != null && state == BackupState.Idle) viewModel.offerFound(current)
    }
}

/** Settings → Back up and restore → Back up to a folder: a copy of the automatic backup in a folder the reader picks. */
@Composable
private fun FolderBackupRow() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as HonmaniApplication).container }
    val folderBackup = container.folderBackup
    val state by folderBackup.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var backingUp by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        // Right away, so the folder has a copy before the next automatic backup is due.
        if (uri != null) {
            if (folderBackup.choose(uri.toString())) {
                container.saveAutoBackup(force = true)
            } else {
                Toast.makeText(context, R.string.settings_watched_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val on = state != FolderBackupState.Off
    ListItem(
        headlineContent = { Text(stringResource(R.string.backup_folder_title)) },
        supportingContent = {
            Column {
                Text(stringResource(R.string.backup_folder_summary))
                when (val current = state) {
                    FolderBackupState.Off -> null
                    FolderBackupState.Unavailable -> stringResource(R.string.backup_folder_unavailable)
                    is FolderBackupState.On -> current.lastAt?.let {
                        stringResource(
                            R.string.backup_folder_last,
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)),
                        )
                    } ?: stringResource(R.string.backup_folder_waiting)
                }?.let { Text(it) }
                if (state == FolderBackupState.Unavailable) {
                    TextButton(onClick = folderBackup::disable) { Text(stringResource(R.string.backup_folder_switch_off)) }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoAction(stringResource(R.string.backup_folder_title), stringResource(R.string.backup_folder_details))
                Switch(checked = on, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { _ ->
            // Off, or no longer reachable: pick the folder (again); otherwise switch off.
            if (state is FolderBackupState.On) folderBackup.disable() else pick.launch(null)
        },
    )
    if (state is FolderBackupState.On) {
        ListItem(
            headlineContent = {
                TextButton(
                    enabled = !backingUp,
                    onClick = {
                        backingUp = true
                        scope.launch {
                            try {
                                container.backUpNow()
                            } finally {
                                backingUp = false
                            }
                        }
                    },
                ) { Text(stringResource(if (backingUp) R.string.backup_folder_now_working else R.string.backup_folder_now)) }
            },
        )
    }
}

/**
 * Settings → Back up and restore → Sync folder: this phone's sync file in a folder the reader picks
 * (off by default), shared with their other phones; see `SyncFolder`.
 */
@Composable
private fun SyncFolderRow() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as HonmaniApplication).container }
    val syncFolder = container.syncFolder
    val scope = rememberCoroutineScope()
    val state by syncFolder.state.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        // Right away, so the folder has the file before the app next goes to the background.
        if (uri != null) {
            if (syncFolder.choose(uri.toString())) {
                container.syncWithFolder()
            } else {
                Toast.makeText(context, R.string.settings_watched_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val on = state != SyncFolderState.Off
    ListItem(
        headlineContent = { Text(stringResource(R.string.sync_folder_title)) },
        supportingContent = {
            Column {
                Text(stringResource(R.string.sync_folder_summary))
                when (val current = state) {
                    SyncFolderState.Off -> Unit
                    is SyncFolderState.On -> {
                        current.name?.let { Text(stringResource(R.string.sync_folder_folder, it)) }
                        val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        val syncedAt = current.syncedAt
                        Text(
                            if (current.syncedWith.isNotEmpty() && syncedAt != null) {
                                stringResource(R.string.sync_folder_synced, current.syncedWith.joinToString(", "), format.format(Date(syncedAt)))
                            } else {
                                current.lastAt?.let { stringResource(R.string.sync_folder_last, format.format(Date(it))) }
                                    ?: stringResource(R.string.sync_folder_waiting)
                            },
                        )
                        current.newerDevice?.let { Text(stringResource(R.string.sync_folder_newer, it)) }
                        current.unreadable?.let {
                            Text(
                                if (it.isEmpty()) stringResource(R.string.sync_folder_unreadable_unknown)
                                else stringResource(R.string.sync_folder_unreadable, it),
                            )
                        }
                        current.held?.let { held ->
                            Text(stringResource(R.string.sync_folder_held, held.device, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(held.latest))))
                            Row {
                                TextButton(onClick = { scope.launch { syncFolder.mergeHeld() } }) { Text(stringResource(R.string.sync_folder_held_merge)) }
                                TextButton(onClick = { scope.launch { syncFolder.skipHeld() } }) { Text(stringResource(R.string.sync_folder_held_skip)) }
                            }
                        }
                    }
                    is SyncFolderState.Unavailable -> {
                        current.name?.let { Text(stringResource(R.string.sync_folder_folder, it)) }
                        Text(stringResource(R.string.sync_folder_unavailable))
                    }
                }
                if (state is SyncFolderState.Unavailable) {
                    TextButton(onClick = syncFolder::disable) { Text(stringResource(R.string.backup_folder_switch_off)) }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoAction(stringResource(R.string.sync_folder_title), stringResource(R.string.sync_folder_details))
                Switch(checked = on, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { _ ->
            // Off, or no longer reachable: pick the folder (again); otherwise switch off.
            if (state is SyncFolderState.On) syncFolder.disable() else pick.launch(null)
        },
    )
}

/** While a backup is made or restored, and how it went. */
@Composable
fun BackupStateDialog(
    state: BackupState,
    onDismiss: () -> Unit,
    onConfirm: (BackupState.Confirm, Boolean) -> Unit = { _, _ -> },
    onRetry: () -> Unit = {},
) {
    when (val current = state) {
        BackupState.Idle -> Unit
        BackupState.Working -> AlertDialog(
            onDismissRequest = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text(stringResource(R.string.backup_working))
                }
            },
            confirmButton = {},
        )
        is BackupState.Confirm -> RestoreConfirmDialog(current, onConfirm, onDismiss)
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    stringResource(
                        when (current) {
                            BackupState.Saved -> R.string.backup_saved_title
                            is BackupState.Restored -> R.string.backup_restored_title
                            else -> R.string.backup_failed_title
                        },
                    ),
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    when (current) {
                        BackupState.Saved -> Text(stringResource(R.string.backup_saved))
                        is BackupState.Restored -> RestoredText(current.summary)
                        BackupState.NotABackup -> Text(stringResource(R.string.backup_not_a_backup))
                        is BackupState.Failed -> Text(
                            stringResource(if (current.noSpace) R.string.backup_failed_no_space else R.string.backup_failed),
                        )
                        else -> Text(stringResource(R.string.backup_failed))
                    }
                }
            },
            confirmButton = {
                if (current is BackupState.Failed) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                } else {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
                }
            },
            dismissButton = if (current is BackupState.Failed) {
                { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
            } else {
                null
            },
        )
    }
}

/**
 * Offers the backup Android brought back from the reader's previous phone ([app.honmani.reader.data.backup.AutoBackup]),
 * once, on the first start of a new install; the progress and result show as for a restore from a file.
 */
@Composable
fun AutoBackupOffer(viewModel: BackupViewModel = viewModel(factory = BackupViewModel.Factory)) {
    val context = LocalContext.current
    val autoBackup = remember { (context.applicationContext as HonmaniApplication).container.autoBackup }
    val offer by autoBackup.offer.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Its own restore's progress and result only: Settings shows those of its own.
    var restoring by rememberSaveable { mutableStateOf(false) }
    if (!restoring) offer?.let { found ->
        val date = remember(found) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(found.madeAt)) }
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.auto_backup_offer_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    val device = found.deviceName
                    Text(if (device.isNullOrBlank()) stringResource(R.string.auto_backup_offer, date) else stringResource(R.string.auto_backup_offer_device, date, device))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    restoring = true
                    viewModel.restoreAutoBackup()
                }) { Text(stringResource(R.string.auto_backup_restore)) }
            },
            dismissButton = {
                TextButton(onClick = autoBackup::answered) { Text(stringResource(R.string.auto_backup_start_fresh)) }
            },
        )
    }
    if (restoring) {
        BackupStateDialog(state, onDismiss = {
            restoring = false
            viewModel.dismiss()
        }, onRetry = viewModel::retry)
    }
}

/** What the file holds, before anything is restored; its book servers can be left out. */
@Composable
private fun RestoreConfirmDialog(state: BackupState.Confirm, onConfirm: (BackupState.Confirm, Boolean) -> Unit, onDismiss: () -> Unit) {
    val contents = state.contents
    var withCatalogs by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (state.found != null) R.string.backup_found_title else R.string.backup_confirm_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                state.found?.let { found ->
                    val date = remember(found) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(found.exportedAt)) }
                    val device = found.deviceName
                    Text(
                        if (device.isNullOrBlank()) stringResource(R.string.backup_found_message, date, found.name)
                        else stringResource(R.string.backup_found_message_device, date, found.name, device),
                    )
                }
                Text(stringResource(R.string.backup_confirm_intro))
                Text(pluralStringResource(R.plurals.backup_confirm_books, contents.books, contents.books))
                Text(pluralStringResource(R.plurals.backup_confirm_words, contents.words, contents.words))
                Text(pluralStringResource(R.plurals.backup_confirm_days, contents.readingDays, contents.readingDays))
                if (contents.hasReaderSettings) Text(stringResource(R.string.backup_confirm_reader_settings))
                if (contents.catalogs.isNotEmpty()) {
                    Text(stringResource(R.string.backup_confirm_catalogs))
                    for (catalog in contents.catalogs) {
                        Text(stringResource(R.string.backup_confirm_catalog, catalog.title, catalog.host))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(withCatalogs, role = Role.Checkbox) { withCatalogs = it },
                    ) {
                        Checkbox(checked = withCatalogs, onCheckedChange = null)
                        Text(
                            stringResource(R.string.backup_confirm_with_catalogs, contents.catalogs.size),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state, withCatalogs || contents.catalogs.isEmpty()) }) {
                Text(stringResource(R.string.backup_confirm_restore))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun RestoredText(summary: RestoreSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.backup_restored))
        if (summary.booksInLibrary > 0) {
            Text(pluralStringResource(R.plurals.backup_restored_books, summary.booksInLibrary, summary.booksInLibrary))
        }
        if (summary.wordsAdded > 0) {
            Text(pluralStringResource(R.plurals.backup_restored_words, summary.wordsAdded, summary.wordsAdded))
        }
        if (summary.booksWaiting > 0) {
            Text(pluralStringResource(R.plurals.backup_restored_waiting, summary.booksWaiting, summary.booksWaiting))
        }
        if (summary.catalogsAdded > 0) {
            Text(pluralStringResource(R.plurals.backup_restored_catalogs, summary.catalogsAdded, summary.catalogsAdded))
        }
        Text(stringResource(R.string.backup_restored_not_included))
    }
}

/**
 * Settings → Back up and restore → Export library: the book files themselves, which the backup
 * file leaves out. The same export as in the Library's + sheet ([LibraryExporter]).
 */
@Composable
private fun ExportLibraryRow() {
    val context = LocalContext.current
    val exporter = remember { (context.applicationContext as HonmaniApplication).container.libraryExporter }
    val progress by exporter.progress.collectAsStateWithLifecycle()
    val result by exporter.lastResult.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) exporter.start(uri.toString())
    }
    val running = progress
    ListItem(
        headlineContent = { Text(stringResource(R.string.library_export)) },
        supportingContent = {
            Column {
                Text(stringResource(R.string.library_export_backup_details))
                val total = running?.total
                when {
                    running != null && total == null -> Text(stringResource(R.string.library_exporting_start))
                    running != null && total != null ->
                        Text(stringResource(R.string.library_exporting, running.done + 1, total, running.current))
                    else -> result?.let { Text(exportResultText(it)) }
                }
                if (running != null) {
                    TextButton(onClick = exporter::cancel) { Text(stringResource(R.string.action_cancel)) }
                }
            }
        },
        modifier = Modifier.clickable(enabled = running == null) { pick.launch(null) },
    )
}
