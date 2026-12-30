package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.data.manga.MangaWatchedFolder
import app.honmani.reader.data.opds.OpdsCatalog
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_remove
import app.honmani.reader.sharedui.resources.catalog_add_manga_title
import app.honmani.reader.sharedui.resources.ic_book_file
import app.honmani.reader.sharedui.resources.ic_cloud
import app.honmani.reader.sharedui.resources.ic_folder
import app.honmani.reader.sharedui.resources.manga_add_folder
import app.honmani.reader.sharedui.resources.manga_add_folder_details
import app.honmani.reader.sharedui.resources.manga_add_server_details
import app.honmani.reader.sharedui.resources.manga_folder_backup
import app.honmani.reader.sharedui.resources.manga_folder_choose
import app.honmani.reader.sharedui.resources.manga_folder_choose_message
import app.honmani.reader.sharedui.resources.manga_folder_choose_title
import app.honmani.reader.sharedui.resources.manga_folder_no_backup
import app.honmani.reader.sharedui.resources.manga_folder_remove_message
import app.honmani.reader.sharedui.resources.manga_folder_remove_title
import app.honmani.reader.sharedui.resources.manga_folders_heading
import app.honmani.reader.sharedui.resources.manga_import_file
import app.honmani.reader.sharedui.resources.manga_import_file_details
import app.honmani.reader.sharedui.resources.manga_online_covers_agree
import app.honmani.reader.sharedui.resources.manga_online_covers_ask
import app.honmani.reader.sharedui.resources.manga_online_covers_ask_title
import app.honmani.reader.sharedui.resources.manga_open_mihon
import app.honmani.reader.sharedui.resources.manga_refresh
import app.honmani.reader.sharedui.resources.manga_refresh_details
import app.honmani.reader.sharedui.resources.manga_to_mihon
import app.honmani.reader.sharedui.resources.manga_to_mihon_count
import app.honmani.reader.sharedui.resources.manga_to_mihon_details
import app.honmani.reader.sharedui.resources.manga_to_mihon_message
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.library.CatalogRows
import app.honmani.reader.ui.settings.SettingsEntry
import app.honmani.reader.ui.settings.SettingsSwitchRow
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Picks a manga folder and looks through it. With Mihon on the phone and none of its folders added yet, it first says
 * which one is meant: the obvious one, downloads, doesn't tell what was read.
 */
@Composable
fun rememberMangaFolderAdder(): () -> Unit {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    var explaining by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(Res.string.manga_add_folder)
    fun pick() {
        scope.launch {
            val picked = actions.pickFolder(title) ?: return@launch
            container.mangaFolders.add(picked.handle, picked.displayName)
        }
    }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(Res.string.manga_folder_choose_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) { Text(stringResource(Res.string.manga_folder_choose_message)) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        explaining = false
                        pick()
                    },
                ) { Text(stringResource(Res.string.manga_folder_choose)) }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
    return {
        val folders = container.mangaLibraryStore.watchedFolders()
        if (actions.isMihonInstalled() && folders.all(MangaShelf::hidesMihonBackups)) explaining = true else pick()
    }
}

/** A watched folder with its path, what it knows of Mihon's backups, and a bin that asks first. */
@Composable
fun MangaFolderRow(folder: MangaWatchedFolder, newestBackup: Long?, onRemove: () -> Unit) {
    var asking by remember(folder.id) { mutableStateOf(false) }
    ListItem(
        leadingContent = { Icon(painterResource(Res.drawable.ic_folder), contentDescription = null) },
        headlineContent = { Text(folder.displayName) },
        supportingContent = {
            Column {
                WatchedFolder.pathOf(folder.treeHandle)?.takeIf { it != folder.displayName }?.let { Text(it) }
                when {
                    newestBackup != null && newestBackup > 0L ->
                        Text(stringResource(Res.string.manga_folder_backup, dateAndTime(newestBackup)))
                    // Only where one could be expected: a folder without Mihon has no read marks to miss.
                    MangaShelf.hidesMihonBackups(folder) || (newestBackup == 0L && folder.displayName.equals("mihon", ignoreCase = true)) ->
                        Text(stringResource(Res.string.manga_folder_no_backup), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        trailingContent = {
            IconButton(onClick = { asking = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.action_remove))
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(Res.string.manga_folder_remove_title, folder.displayName)) },
            text = { Text(stringResource(Res.string.manga_folder_remove_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        onRemove()
                    },
                ) { Text(stringResource(Res.string.action_remove)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
}

/** What the plus button of the manga page offers, and the folders it watches. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddMangaSheet(
    folders: List<MangaWatchedFolder>,
    backups: Map<String, Long>,
    readAhead: Boolean,
    onReadAhead: (Boolean) -> Unit,
    onAddFolder: () -> Unit,
    onImportFile: () -> Unit,
    servers: List<OpdsCatalog>,
    onOpenServer: (OpdsCatalog) -> Unit,
    onEditServer: (OpdsCatalog) -> Unit,
    onAddServer: () -> Unit,
    /** Null: no folder and no followed series could have something new. */
    onRefresh: (() -> Unit)?,
    /** Null: Mihon isn't installed, or none of its backups is in the folders. */
    onSendToMihon: (() -> Unit)?,
    onRemoveFolder: (MangaWatchedFolder) -> Unit,
    onDismiss: () -> Unit,
) {
    PullDownSheet(onDismiss = onDismiss) {
        val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(bottom = 8.dp),
        ) {
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_folder), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.manga_add_folder)) },
                supportingContent = { Text(stringResource(Res.string.manga_add_folder_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onAddFolder),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_book_file), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.manga_import_file)) },
                supportingContent = { Text(stringResource(Res.string.manga_import_file_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onImportFile),
            )
            CatalogRows(servers, onOpenServer, onEditServer, colors)
            ListItem(
                leadingContent = { Icon(if (servers.isEmpty()) painterResource(Res.drawable.ic_cloud) else rememberVectorPainter(Icons.Filled.Add), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.catalog_add_manga_title)) },
                supportingContent = { Text(stringResource(Res.string.manga_add_server_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onAddServer),
            )
            if (onRefresh != null) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    headlineContent = { Text(stringResource(Res.string.manga_refresh)) },
                    supportingContent = { Text(stringResource(Res.string.manga_refresh_details)) },
                    colors = colors,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onRefresh),
                )
            }
            if (onSendToMihon != null) {
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
                    headlineContent = { Text(stringResource(Res.string.manga_to_mihon)) },
                    supportingContent = { Text(stringResource(Res.string.manga_to_mihon_details)) },
                    colors = colors,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onSendToMihon),
                )
            }
            if (folders.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = stringResource(Res.string.manga_folders_heading),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                for (folder in folders) MangaFolderRow(folder, backups[folder.id], onRemove = { onRemoveFolder(folder) })
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SettingsSwitchRow(entry = SettingsEntry.MANGA_READ_AHEAD, checked = readAhead, onCheckedChange = onReadAhead, colors = colors)
            MangaOnlineCoversSwitch(colors)
        }
    }
}

/** Switching it on first says what is sent to whom. */
@Composable
internal fun MangaOnlineCoversSwitch(colors: ListItemColors = ListItemDefaults.colors()) {
    val container = LocalHonmaniContainer.current
    val on by container.mangaShelfSettings.onlineCovers.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf(false) }
    SettingsSwitchRow(
        entry = SettingsEntry.MANGA_ONLINE_COVERS,
        checked = on,
        onCheckedChange = { if (it) asking = true else container.setMangaOnlineCovers(false) },
        colors = colors,
    )
    if (asking) OnlineCoversDialog { asking = false }
}

/** Says what is sent to whom before the covers are looked for online; nothing starts without it. */
@Composable
internal fun OnlineCoversDialog(onClose: () -> Unit) {
    val container = LocalHonmaniContainer.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(Res.string.manga_online_covers_ask_title)) },
        text = { Text(stringResource(Res.string.manga_online_covers_ask)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    container.setMangaOnlineCovers(true)
                },
            ) { Text(stringResource(Res.string.manga_online_covers_agree)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/** Says what happens in Mihon before it opens. */
@Composable
internal fun SendToMihonDialog(progress: MihonProgress, onOpen: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(Res.string.manga_to_mihon)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(pluralStringResource(Res.plurals.manga_to_mihon_count, progress.chapterCount, progress.chapterCount, dateAndTime(progress.backupTime)))
                Text(stringResource(Res.string.manga_to_mihon_message), modifier = Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = { TextButton(onClick = onOpen) { Text(stringResource(Res.string.manga_open_mihon)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

internal fun dateAndTime(time: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))
