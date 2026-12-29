package app.honmani.reader.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.FOLDER_NAME_MAX
import app.honmani.reader.data.library.FolderResult
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.book_folder_new
import app.honmani.reader.sharedui.resources.book_folder_none
import app.honmani.reader.sharedui.resources.book_folder_title
import app.honmani.reader.sharedui.resources.folder_delete
import app.honmani.reader.sharedui.resources.folder_delete_message
import app.honmani.reader.sharedui.resources.folder_delete_title
import app.honmani.reader.sharedui.resources.folder_error_blank
import app.honmani.reader.sharedui.resources.folder_error_duplicate
import app.honmani.reader.sharedui.resources.folder_name_label
import app.honmani.reader.sharedui.resources.folder_new_title
import app.honmani.reader.sharedui.resources.folder_rename
import app.honmani.reader.sharedui.resources.ic_folder
import app.honmani.reader.sharedui.resources.library_folder_all
import app.honmani.reader.sharedui.resources.library_folder_chip
import app.honmani.reader.sharedui.resources.library_show_all
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The folders as a row of chips above the toolbar (scrolling when there are many): All, then each
 * folder with its books, then "New folder"; the chosen folder shows rename and delete buttons.
 */
@Composable
internal fun FolderBar(
    folders: List<LibraryFolder>,
    chosen: Long?,
    allCount: Int,
    onChoose: (Long?) -> Unit,
    onRename: (LibraryFolder) -> Unit,
    onDelete: (LibraryFolder) -> Unit,
    onNew: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "all") {
                FilterChip(
                    colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    selected = chosen == null,
                    onClick = { onChoose(null) },
                    label = { Text(stringResource(Res.string.library_folder_all, allCount), maxLines = 1) },
                )
            }
            items(folders, key = { it.id }) { folder ->
                FilterChip(
                    colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    selected = chosen == folder.id,
                    // Tapping the chosen folder again shows all, like the status filters.
                    onClick = { onChoose(if (chosen == folder.id) null else folder.id) },
                    label = {
                        Text(
                            text = stringResource(Res.string.library_folder_chip, folder.name, folder.count),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 200.dp),
                        )
                    },
                    leadingIcon = {
                        Icon(painterResource(Res.drawable.ic_folder), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                    },
                )
            }
            item(key = "new") {
                AssistChip(
                    // Tonal, unlike the folders, so it reads as an action.
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    border = null,
                    onClick = onNew,
                    label = { Text(stringResource(Res.string.folder_new_title), maxLines = 1) },
                    leadingIcon = {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                    },
                )
            }
        }
        // The chosen folder's actions stay visible (not behind a menu), so deleting one is easy to find.
        val current = folders.firstOrNull { it.id == chosen }
        if (current != null) {
            IconButton(onClick = { onRename(current) }) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.folder_rename))
            }
            IconButton(onClick = { onDelete(current) }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.folder_delete))
            }
        }
    }
}

/**
 * The chosen folder as one small chip while the folder row is closed, so a filter is never
 * invisible; the cross shows all books again. Rename and delete sit beside it, as in [FolderBar],
 * where someone looking at the folder would look for them.
 */
@Composable
internal fun ActiveFolderChip(name: String, onClear: () -> Unit, onRename: (() -> Unit)?, onDelete: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
    ) {
        FilterChip(
            colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            selected = true,
            onClick = onClear,
            label = {
                Text(text = name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 240.dp))
            },
            leadingIcon = {
                Icon(painterResource(Res.drawable.ic_folder), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
            },
            trailingIcon = {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.library_show_all),
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            },
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.weight(1f))
        if (onRename != null) IconButton(onClick = onRename) {
            Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.folder_rename))
        }
        if (onDelete != null) IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.folder_delete))
        }
    }
}

/**
 * Asks for a folder name, [initial] filled in. [onSave] hands the name on and reports back what
 * came of it; a refused name (blank, taken) is explained in the dialog, which stays open.
 */
@Composable
internal fun FolderNameDialog(
    title: String,
    initial: String,
    confirm: String,
    onSave: (name: String, done: (FolderResult) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    var problem by remember { mutableStateOf<FolderResult?>(null) }
    val save = {
        onSave(name) { result ->
            if (result is FolderResult.Done) onDismiss() else problem = result
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(FOLDER_NAME_MAX)
                    problem = null
                },
                label = { Text(stringResource(Res.string.folder_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                isError = problem != null,
                supportingText = problem?.let { result ->
                    {
                        Text(
                            stringResource(
                                if (result == FolderResult.Blank) Res.string.folder_error_blank else Res.string.folder_error_duplicate,
                            ),
                        )
                    }
                },
            )
        },
        confirmButton = {
            Button(onClick = save) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/** Deleting a folder is confirmed first, and says that the books stay. */
@Composable
internal fun DeleteFolderDialog(folder: LibraryFolder, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.folder_delete_title, folder.name), maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = { Text(stringResource(Res.string.folder_delete_message)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDelete()
                    onDismiss()
                },
            ) { Text(stringResource(Res.string.action_delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/** Picks a book's folder: none, one of [folders] (scrolls when there are many), or a new one. */
@Composable
internal fun FolderPickerDialog(
    folders: List<LibraryFolder>,
    chosen: Long?,
    onPick: (Long?) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.book_folder_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                FolderChoice(stringResource(Res.string.book_folder_none), chosen == null) { onPick(null) }
                for (folder in folders) {
                    FolderChoice(folder.name, chosen == folder.id) { onPick(folder.id) }
                }
                FilledTonalButton(
                    onClick = onNew,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Text(stringResource(Res.string.book_folder_new), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

@Composable
private fun FolderChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        // A check at the chosen one, room for it at the others.
        Box(modifier = Modifier.size(24.dp)) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Text(
            text = label,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.Unspecified,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}
