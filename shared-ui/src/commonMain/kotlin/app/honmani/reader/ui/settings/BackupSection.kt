package app.honmani.reader.ui.settings

import app.honmani.reader.ui.theme.MotionSpinner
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.backup.BackupCodec
import app.honmani.reader.data.backup.FolderBackupState
import app.honmani.reader.data.backup.RestoreSummary
import app.honmani.reader.data.backup.SyncFolderState
import app.honmani.reader.sharedui.platform.FileKind
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.rememberFilePicker
import app.honmani.reader.sharedui.platform.rememberFolderPicker
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.rememberSavePicker
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.action_retry
import app.honmani.reader.sharedui.resources.auto_backup_offer
import app.honmani.reader.sharedui.resources.auto_backup_offer_device
import app.honmani.reader.sharedui.resources.auto_backup_offer_title
import app.honmani.reader.sharedui.resources.auto_backup_restore
import app.honmani.reader.sharedui.resources.auto_backup_start_fresh
import app.honmani.reader.sharedui.resources.backup_confirm_books
import app.honmani.reader.sharedui.resources.backup_confirm_catalog
import app.honmani.reader.sharedui.resources.backup_confirm_catalogs
import app.honmani.reader.sharedui.resources.backup_confirm_days
import app.honmani.reader.sharedui.resources.backup_confirm_decks
import app.honmani.reader.sharedui.resources.backup_confirm_intro
import app.honmani.reader.sharedui.resources.backup_confirm_manga
import app.honmani.reader.sharedui.resources.backup_confirm_reader_settings
import app.honmani.reader.sharedui.resources.backup_confirm_restore
import app.honmani.reader.sharedui.resources.backup_confirm_title
import app.honmani.reader.sharedui.resources.backup_confirm_with_catalogs
import app.honmani.reader.sharedui.resources.backup_confirm_words
import app.honmani.reader.sharedui.resources.backup_details
import app.honmani.reader.sharedui.resources.backup_failed
import app.honmani.reader.sharedui.resources.backup_failed_no_space
import app.honmani.reader.sharedui.resources.backup_failed_title
import app.honmani.reader.sharedui.resources.backup_folder_details
import app.honmani.reader.sharedui.resources.backup_folder_is_sync
import app.honmani.reader.sharedui.resources.backup_folder_last
import app.honmani.reader.sharedui.resources.backup_folder_now
import app.honmani.reader.sharedui.resources.backup_folder_now_working
import app.honmani.reader.sharedui.resources.backup_folder_summary
import app.honmani.reader.sharedui.resources.backup_folder_switch_off
import app.honmani.reader.sharedui.resources.backup_folder_title
import app.honmani.reader.sharedui.resources.backup_folder_unavailable
import app.honmani.reader.sharedui.resources.backup_folder_waiting
import app.honmani.reader.sharedui.resources.backup_found_message
import app.honmani.reader.sharedui.resources.backup_found_message_device
import app.honmani.reader.sharedui.resources.backup_found_title
import app.honmani.reader.sharedui.resources.backup_message
import app.honmani.reader.sharedui.resources.backup_not_a_backup
import app.honmani.reader.sharedui.resources.backup_restore
import app.honmani.reader.sharedui.resources.backup_restored
import app.honmani.reader.sharedui.resources.backup_restored_books
import app.honmani.reader.sharedui.resources.backup_restored_catalogs
import app.honmani.reader.sharedui.resources.backup_restored_not_included
import app.honmani.reader.sharedui.resources.backup_restored_title
import app.honmani.reader.sharedui.resources.backup_restored_waiting
import app.honmani.reader.sharedui.resources.backup_restored_words
import app.honmani.reader.sharedui.resources.backup_save
import app.honmani.reader.sharedui.resources.backup_saved
import app.honmani.reader.sharedui.resources.backup_saved_title
import app.honmani.reader.sharedui.resources.backup_title
import app.honmani.reader.sharedui.resources.backup_too_large
import app.honmani.reader.sharedui.resources.backup_too_large_folder
import app.honmani.reader.sharedui.resources.backup_working
import app.honmani.reader.sharedui.resources.history_confirm_add
import app.honmani.reader.sharedui.resources.history_confirm_title
import app.honmani.reader.sharedui.resources.history_import_choose
import app.honmani.reader.sharedui.resources.history_import_drive
import app.honmani.reader.sharedui.resources.history_import_hoshi
import app.honmani.reader.sharedui.resources.history_import_summary
import app.honmani.reader.sharedui.resources.history_import_title
import app.honmani.reader.sharedui.resources.history_import_ttu
import app.honmani.reader.sharedui.resources.history_import_what
import app.honmani.reader.sharedui.resources.history_restored
import app.honmani.reader.sharedui.resources.history_restored_title
import app.honmani.reader.sharedui.resources.history_restored_waiting
import app.honmani.reader.sharedui.resources.library_export
import app.honmani.reader.sharedui.resources.library_export_backup_details
import app.honmani.reader.sharedui.resources.library_exporting
import app.honmani.reader.sharedui.resources.library_exporting_start
import app.honmani.reader.sharedui.resources.settings_watched_failed
import app.honmani.reader.sharedui.resources.sync_folder_details
import app.honmani.reader.sharedui.resources.sync_folder_folder
import app.honmani.reader.sharedui.resources.sync_folder_held
import app.honmani.reader.sharedui.resources.sync_folder_held_merge
import app.honmani.reader.sharedui.resources.sync_folder_held_skip
import app.honmani.reader.sharedui.resources.sync_folder_last
import app.honmani.reader.sharedui.resources.sync_folder_newer
import app.honmani.reader.sharedui.resources.sync_folder_summary
import app.honmani.reader.sharedui.resources.sync_folder_synced
import app.honmani.reader.sharedui.resources.sync_folder_title
import app.honmani.reader.sharedui.resources.sync_folder_unavailable
import app.honmani.reader.sharedui.resources.sync_folder_unreadable
import app.honmani.reader.sharedui.resources.sync_folder_unreadable_unknown
import app.honmani.reader.sharedui.resources.sync_folder_waiting
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.ui.library.exportResultText
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Some file managers don't know zip's type, or call it something else. */
private val BACKUP_FILES = FileKind(
    listOf(BackupCodec.MIME_TYPE, "application/x-zip-compressed", "application/octet-stream"),
    listOf("zip"),
)

/**
 * Settings → Back up and restore: settings, progress, statistics and saved words in one file the
 * reader keeps where they like (no network), for a new phone or after installing Honmani again.
 */
@Composable
fun BackupSection(viewModel: BackupViewModel = viewModel(factory = BackupViewModel.factory(LocalHonmaniContainer.current))) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tooLarge by viewModel.tooLarge.collectAsStateWithLifecycle()
    val folderState by viewModel.folderState.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    val save = rememberSavePicker(BackupCodec.MIME_TYPE, viewModel::export)
    val open = rememberFilePicker(BACKUP_FILES) { viewModel.restore(it.handle) }

    ListItem(
        headlineContent = { Text(stringResource(Res.string.backup_title)) },
        supportingContent = {
            Column {
                Text(stringResource(Res.string.backup_details))
                // Android's own cloud backup has the limit.
                if (tooLarge && !LocalPlatformActions.current.isDesktop) {
                    Text(stringResource(Res.string.backup_too_large))
                    if (folderState is FolderBackupState.On) Text(stringResource(Res.string.backup_too_large_folder))
                }
            }
        },
        modifier = Modifier.clickable { choosing = true },
    )
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(Res.string.backup_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.backup_message))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    choosing = false
                    save(viewModel.fileName())
                }) { Text(stringResource(Res.string.backup_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { choosing = false }) { Text(stringResource(Res.string.action_cancel)) }
                    TextButton(onClick = {
                        choosing = false
                        open()
                    }) { Text(stringResource(Res.string.backup_restore)) }
                }
            },
        )
    }
    HistoryRow(open)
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

/** Settings → Backup → Bring your reading history: what an export of ッツ or Hoshi Reader knows, and how to make one. */
@Composable
private fun HistoryRow(open: () -> Unit) {
    var explaining by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(Res.string.history_import_title)) },
        supportingContent = { Text(stringResource(Res.string.history_import_summary)) },
        modifier = Modifier.clickable { explaining = true },
    )
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(Res.string.history_import_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.history_import_hoshi))
                    Text(stringResource(Res.string.history_import_ttu))
                    Text(stringResource(Res.string.history_import_drive))
                    Text(stringResource(Res.string.history_import_what))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    explaining = false
                    open()
                }) { Text(stringResource(Res.string.history_import_choose)) }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
}

/** Settings → Back up and restore → Back up to a folder: a copy of the automatic backup in a folder the reader picks. */
@Composable
private fun FolderBackupRow() {
    val messages = rememberMessages()
    val container = LocalHonmaniContainer.current
    val folderBackup = container.folderBackup
    val state by folderBackup.state.collectAsStateWithLifecycle()
    val syncState by container.syncFolder.state.collectAsStateWithLifecycle()
    val isSyncFolder = remember(state, syncState) { folderBackup.folder != null && folderBackup.folder == container.syncFolder.folder }
    val scope = rememberCoroutineScope()
    var backingUp by remember { mutableStateOf(false) }
    val pick = rememberFolderPicker { folder ->
        // Right away, so the folder has a copy before the next automatic backup is due.
        if (folderBackup.choose(folder.handle)) {
            container.saveAutoBackup(force = true)
        } else {
            container.showMessage(textOf(Res.string.settings_watched_failed))
        }
    }
    val on = state != FolderBackupState.Off
    ListItem(
        headlineContent = { Text(stringResource(Res.string.backup_folder_title)) },
        supportingContent = {
            Column {
                Text(stringResource(Res.string.backup_folder_summary))
                when (val current = state) {
                    FolderBackupState.Off -> null
                    FolderBackupState.Unavailable -> stringResource(Res.string.backup_folder_unavailable)
                    is FolderBackupState.On -> if (isSyncFolder) stringResource(Res.string.backup_folder_is_sync) else current.lastAt?.let {
                        stringResource(
                            Res.string.backup_folder_last,
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)),
                        )
                    } ?: stringResource(Res.string.backup_folder_waiting)
                }?.let { Text(it) }
                if (state == FolderBackupState.Unavailable) {
                    TextButton(onClick = folderBackup::disable) { Text(stringResource(Res.string.backup_folder_switch_off)) }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoAction(stringResource(Res.string.backup_folder_title), stringResource(Res.string.backup_folder_details))
                Switch(checked = on, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { _ ->
            // Off, or no longer reachable: pick the folder (again); otherwise switch off.
            if (state is FolderBackupState.On) folderBackup.disable() else pick()
        },
    )
    if (state is FolderBackupState.On && !isSyncFolder) {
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
                ) { Text(stringResource(if (backingUp) Res.string.backup_folder_now_working else Res.string.backup_folder_now)) }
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
    val container = LocalHonmaniContainer.current
    val syncFolder = container.syncFolder
    val scope = rememberCoroutineScope()
    val state by syncFolder.state.collectAsStateWithLifecycle()
    val pick = rememberFolderPicker { folder ->
        // Right away, so the folder has the file before the app next goes to the background.
        if (syncFolder.choose(folder.handle)) {
            container.syncWithFolder()
        } else {
            container.showMessage(textOf(Res.string.settings_watched_failed))
        }
    }
    val on = state != SyncFolderState.Off
    ListItem(
        headlineContent = { Text(stringResource(Res.string.sync_folder_title)) },
        supportingContent = {
            Column {
                Text(stringResource(Res.string.sync_folder_summary))
                when (val current = state) {
                    SyncFolderState.Off -> Unit
                    is SyncFolderState.On -> {
                        current.name?.let { Text(stringResource(Res.string.sync_folder_folder, it)) }
                        val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        val syncedAt = current.syncedAt
                        Text(
                            if (current.syncedWith.isNotEmpty() && syncedAt != null) {
                                stringResource(Res.string.sync_folder_synced, current.syncedWith.joinToString(", "), format.format(Date(syncedAt)))
                            } else {
                                current.lastAt?.let { stringResource(Res.string.sync_folder_last, format.format(Date(it))) }
                                    ?: stringResource(Res.string.sync_folder_waiting)
                            },
                        )
                        current.newerDevice?.let { Text(stringResource(Res.string.sync_folder_newer, it)) }
                        current.unreadable?.let {
                            Text(
                                if (it.isEmpty()) stringResource(Res.string.sync_folder_unreadable_unknown)
                                else stringResource(Res.string.sync_folder_unreadable, it),
                            )
                        }
                        current.held?.let { held ->
                            Text(stringResource(Res.string.sync_folder_held, held.device, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(held.latest))))
                            Row {
                                TextButton(onClick = { scope.launch { syncFolder.mergeHeld() } }) { Text(stringResource(Res.string.sync_folder_held_merge)) }
                                TextButton(onClick = { scope.launch { syncFolder.skipHeld() } }) { Text(stringResource(Res.string.sync_folder_held_skip)) }
                            }
                        }
                    }
                    is SyncFolderState.Unavailable -> {
                        current.name?.let { Text(stringResource(Res.string.sync_folder_folder, it)) }
                        Text(stringResource(Res.string.sync_folder_unavailable))
                    }
                }
                if (state is SyncFolderState.Unavailable) {
                    TextButton(onClick = syncFolder::disable) { Text(stringResource(Res.string.backup_folder_switch_off)) }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoAction(stringResource(Res.string.sync_folder_title), stringResource(Res.string.sync_folder_details))
                Switch(checked = on, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { _ ->
            // Off, or no longer reachable: pick the folder (again); otherwise switch off.
            if (state is SyncFolderState.On) syncFolder.disable() else pick()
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
                    MotionSpinner(modifier = Modifier.size(24.dp))
                    Text(stringResource(Res.string.backup_working))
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
                            BackupState.Saved -> Res.string.backup_saved_title
                            is BackupState.Restored -> if (current.history) Res.string.history_restored_title else Res.string.backup_restored_title
                            else -> Res.string.backup_failed_title
                        },
                    ),
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    when (current) {
                        BackupState.Saved -> Text(stringResource(Res.string.backup_saved))
                        is BackupState.Restored -> RestoredText(current.summary, current.history)
                        BackupState.NotABackup -> Text(stringResource(Res.string.backup_not_a_backup))
                        is BackupState.Failed -> Text(
                            stringResource(if (current.noSpace) Res.string.backup_failed_no_space else Res.string.backup_failed),
                        )
                        else -> Text(stringResource(Res.string.backup_failed))
                    }
                }
            },
            confirmButton = {
                if (current is BackupState.Failed) {
                    TextButton(onClick = onRetry) { Text(stringResource(Res.string.action_retry)) }
                } else {
                    TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_close)) }
                }
            },
            dismissButton = if (current is BackupState.Failed) {
                { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_close)) } }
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
fun AutoBackupOffer(viewModel: BackupViewModel = viewModel(factory = BackupViewModel.factory(LocalHonmaniContainer.current))) {
    val autoBackup = LocalHonmaniContainer.current.autoBackup
    val offer by autoBackup.offer.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Its own restore's progress and result only: Settings shows those of its own.
    var restoring by rememberSaveable { mutableStateOf(false) }
    if (!restoring) offer?.let { found ->
        val date = remember(found) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(found.madeAt)) }
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(Res.string.auto_backup_offer_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    val device = found.deviceName
                    Text(if (device.isNullOrBlank()) stringResource(Res.string.auto_backup_offer, date) else stringResource(Res.string.auto_backup_offer_device, date, device))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    restoring = true
                    viewModel.restoreAutoBackup()
                }) { Text(stringResource(Res.string.auto_backup_restore)) }
            },
            dismissButton = {
                TextButton(onClick = autoBackup::answered) { Text(stringResource(Res.string.auto_backup_start_fresh)) }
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
        title = {
            Text(
                stringResource(
                    when {
                        contents.history -> Res.string.history_confirm_title
                        state.found != null -> Res.string.backup_found_title
                        else -> Res.string.backup_confirm_title
                    },
                ),
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                state.found?.let { found ->
                    val date = remember(found) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(found.exportedAt)) }
                    val device = found.deviceName
                    Text(
                        if (device.isNullOrBlank()) stringResource(Res.string.backup_found_message, date, found.name)
                        else stringResource(Res.string.backup_found_message_device, date, found.name, device),
                    )
                }
                Text(stringResource(Res.string.backup_confirm_intro))
                Text(pluralStringResource(Res.plurals.backup_confirm_books, contents.books, contents.books))
                if (contents.mangaSeries > 0) {
                    Text(pluralStringResource(Res.plurals.backup_confirm_manga, contents.mangaSeries, contents.mangaSeries))
                }
                if (!contents.history) Text(pluralStringResource(Res.plurals.backup_confirm_words, contents.words, contents.words))
                if (contents.decks.isNotEmpty()) Text(stringResource(Res.string.backup_confirm_decks, contents.decks.joinToString()))
                Text(pluralStringResource(Res.plurals.backup_confirm_days, contents.readingDays, contents.readingDays))
                if (contents.hasReaderSettings) Text(stringResource(Res.string.backup_confirm_reader_settings))
                if (contents.catalogs.isNotEmpty()) {
                    Text(stringResource(Res.string.backup_confirm_catalogs))
                    for (catalog in contents.catalogs) {
                        Text(stringResource(Res.string.backup_confirm_catalog, catalog.title, catalog.host))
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
                            stringResource(Res.string.backup_confirm_with_catalogs, contents.catalogs.size),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state, withCatalogs || contents.catalogs.isEmpty()) }) {
                Text(stringResource(if (contents.history) Res.string.history_confirm_add else Res.string.backup_confirm_restore))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

@Composable
private fun RestoredText(summary: RestoreSummary, history: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (history) Res.string.history_restored else Res.string.backup_restored))
        if (summary.booksInLibrary > 0) {
            Text(pluralStringResource(Res.plurals.backup_restored_books, summary.booksInLibrary, summary.booksInLibrary))
        }
        if (summary.wordsAdded > 0) {
            Text(pluralStringResource(Res.plurals.backup_restored_words, summary.wordsAdded, summary.wordsAdded))
        }
        if (summary.booksWaiting > 0) {
            val waiting = if (history) Res.plurals.history_restored_waiting else Res.plurals.backup_restored_waiting
            Text(pluralStringResource(waiting, summary.booksWaiting, summary.booksWaiting))
        }
        if (summary.catalogsAdded > 0) {
            Text(pluralStringResource(Res.plurals.backup_restored_catalogs, summary.catalogsAdded, summary.catalogsAdded))
        }
        if (!history) Text(stringResource(Res.string.backup_restored_not_included))
    }
}

/**
 * Settings → Back up and restore → Export library: the book files themselves, which the backup
 * file leaves out. The same export as in the Library's + sheet ([LibraryExporter]).
 */
@Composable
private fun ExportLibraryRow() {
    val exporter = LocalHonmaniContainer.current.libraryExporter
    val progress by exporter.progress.collectAsStateWithLifecycle()
    val result by exporter.lastResult.collectAsStateWithLifecycle()
    val pick = rememberFolderPicker { exporter.start(it.handle) }
    val running = progress
    ListItem(
        headlineContent = { Text(stringResource(Res.string.library_export)) },
        supportingContent = {
            Column {
                Text(stringResource(Res.string.library_export_backup_details))
                val total = running?.total
                when {
                    running != null && total == null -> Text(stringResource(Res.string.library_exporting_start))
                    running != null && total != null ->
                        Text(stringResource(Res.string.library_exporting, running.done + 1, total, running.current))
                    else -> result?.let { Text(exportResultText(it)) }
                }
                if (running != null) {
                    TextButton(onClick = exporter::cancel) { Text(stringResource(Res.string.action_cancel)) }
                }
            }
        },
        modifier = Modifier.clickable(enabled = running == null) { pick() },
    )
}
