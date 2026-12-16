package app.honmani.reader.ui.words

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.ui.known.KnownWordsSheet

/**
 * Exports the list shown as a file for Anki on a computer, from a small rounded menu like the
 * library's order: a package with audio, or text.
 */
/** The top bar's overflow menu (three dots): this session's words and the exports. */
@Composable
internal fun WordsMenu(
    onShowHelp: () -> Unit,
    onShowSession: () -> Unit,
    onShowIgnored: () -> Unit,
    /** Opens the book filter's picker; null while no book has a lookup. */
    onPickBook: (() -> Unit)?,
    onExport: () -> Unit,
    onExportPackage: () -> Unit,
    onExportCsv: () -> Unit,
    exportEnabled: Boolean,
    ankiEnabled: Boolean = true,
    onOpenDictionaries: (() -> Unit)? = null,
    /** Opens the list's order menu. */
    onSort: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    var showKnown by rememberSaveable { mutableStateOf(false) }
    if (showKnown) KnownWordsSheet(onDismiss = { showKnown = false }, onOpenDictionaries = onOpenDictionaries)
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more_options))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            if (onSort != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.words_sort), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_sort), contentDescription = null) },
                    colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    onClick = {
                        open = false
                        onSort()
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.how_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onShowHelp()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.session_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onShowSession()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ignored_words_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_hidden), contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onShowIgnored()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            if (onPickBook != null) DropdownMenuItem(
                text = { Text(stringResource(R.string.words_pick_book_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_book_file), contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onPickBook()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.known_title), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    showKnown = true
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            HorizontalDivider()
            Text(
                text = stringResource(R.string.words_export),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            )
            if (ankiEnabled) ExportItem(
                title = R.string.export_package,
                detail = R.string.export_package_detail,
                icon = R.drawable.ic_add_card,
                enabled = exportEnabled,
                onClick = {
                    open = false
                    onExportPackage()
                },
            )
            if (ankiEnabled) ExportItem(
                title = R.string.export_text,
                detail = R.string.export_text_detail,
                icon = R.drawable.ic_export,
                enabled = exportEnabled,
                onClick = {
                    open = false
                    onExport()
                },
            )
            HorizontalDivider()
            ExportItem(
                title = R.string.export_csv,
                detail = R.string.export_csv_detail,
                icon = R.drawable.ic_export,
                enabled = exportEnabled,
                onClick = {
                    open = false
                    onExportCsv()
                },
            )
        }
    }
}

@Composable
private fun ExportItem(title: Int, detail: Int, icon: Int, enabled: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        enabled = enabled,
        text = {
            Column {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp)),
    )
}
