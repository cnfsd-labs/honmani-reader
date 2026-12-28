/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.manga_categories
import app.honmani.reader.sharedui.resources.manga_category_delete
import app.honmani.reader.sharedui.resources.manga_category_delete_details
import app.honmani.reader.sharedui.resources.manga_category_edit
import app.honmani.reader.sharedui.resources.manga_category_name
import app.honmani.reader.sharedui.resources.manga_category_new
import app.honmani.reader.sharedui.resources.manga_filter_all
import org.jetbrains.compose.resources.stringResource

/** The reader's categories above the shelf's buttons, one tap each; the chosen one can be renamed or taken away. */
@Composable
internal fun CategoryRow(categories: List<String>, chosen: String?, onChoose: (String?) -> Unit, onRename: (from: String, to: String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    LazyRow(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "all") {
            FilterChip(selected = chosen == null, onClick = { onChoose(null) }, label = { Text(stringResource(Res.string.manga_filter_all)) })
        }
        items(categories, key = { "c-$it" }) { name ->
            FilterChip(selected = name == chosen, onClick = { onChoose(if (name == chosen) null else name) }, label = { Text(name, maxLines = 1) })
        }
        if (chosen != null) {
            item(key = "edit") {
                IconButton(onClick = { editing = chosen }) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.manga_category_edit), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    editing?.let { name ->
        CategoryDialog(
            name = name,
            onName = { onRename(name, it) },
            onDelete = { onRename(name, "") },
            onDismiss = { editing = null },
        )
    }
}

/** Which categories a series is in, and a chip for a new one. */
@Composable
internal fun CategoryChooser(categories: List<String>, chosen: List<String>, onChange: (List<String>) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.manga_categories), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (name in (categories + chosen).distinct()) {
                val on = name in chosen
                FilterChip(
                    selected = on,
                    onClick = { onChange(if (on) chosen - name else chosen + name) },
                    label = { Text(name) },
                    leadingIcon = if (on) ({ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
                )
            }
            AssistChip(
                onClick = { adding = true },
                label = { Text(stringResource(Res.string.manga_category_new)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
    }
    if (adding) CategoryDialog(name = null, onName = { onChange(chosen + it) }, onDelete = null, onDismiss = { adding = false })
}

/** Asks for the name of a category; [name] is the one it has, null for a new one. */
@Composable
private fun CategoryDialog(name: String?, onName: (String) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var text by remember(name) { mutableStateOf(name.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (name == null) Res.string.manga_category_new else Res.string.manga_category_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(MangaLibraryStore.MAX_CATEGORY_LENGTH) },
                    label = { Text(stringResource(Res.string.manga_category_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onDelete()
                        },
                    ) { Text(stringResource(Res.string.manga_category_delete), color = MaterialTheme.colorScheme.error) }
                    Text(
                        stringResource(Res.string.manga_category_delete_details),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    onDismiss()
                    onName(text.trim())
                },
            ) { Text(stringResource(if (name == null) Res.string.action_add else Res.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}
