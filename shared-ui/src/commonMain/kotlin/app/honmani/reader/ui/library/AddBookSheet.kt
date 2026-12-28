package app.honmani.reader.ui.library

import app.honmani.reader.sharedui.resources.library_refresh_details
import app.honmani.reader.sharedui.resources.library_refresh
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.opds.OpdsCatalog
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.add_book_aozora
import app.honmani.reader.sharedui.resources.add_book_aozora_details
import app.honmani.reader.sharedui.resources.add_book_catalog_details
import app.honmani.reader.sharedui.resources.add_book_files
import app.honmani.reader.sharedui.resources.add_book_files_details
import app.honmani.reader.sharedui.resources.add_book_folder
import app.honmani.reader.sharedui.resources.add_book_folder_details
import app.honmani.reader.sharedui.resources.add_book_paste
import app.honmani.reader.sharedui.resources.add_book_paste_details
import app.honmani.reader.sharedui.resources.catalog_add_title
import app.honmani.reader.sharedui.resources.catalog_edit_title
import app.honmani.reader.sharedui.resources.catalog_password_needed
import app.honmani.reader.sharedui.resources.ic_book_file
import app.honmani.reader.sharedui.resources.ic_cloud
import app.honmani.reader.sharedui.resources.ic_export
import app.honmani.reader.sharedui.resources.ic_folder
import app.honmani.reader.sharedui.resources.ic_paste
import app.honmani.reader.sharedui.resources.library_export
import app.honmani.reader.sharedui.resources.library_export_details
import app.honmani.reader.ui.PullDownSheet
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Where to add a book from: files on the phone, or one of the user's book catalogues. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBookSheet(
    catalogs: List<OpdsCatalog>,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onPasteText: () -> Unit,
    onFreeBooks: () -> Unit,
    onExport: () -> Unit,
    onOpenCatalog: (OpdsCatalog) -> Unit,
    onEditCatalog: (OpdsCatalog) -> Unit,
    onAddCatalog: () -> Unit,
    /** Null: nothing is set up that could have new books. */
    onRefresh: (() -> Unit)? = null,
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
                leadingContent = { Icon(painterResource(Res.drawable.ic_book_file), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.add_book_files)) },
                supportingContent = { Text(stringResource(Res.string.add_book_files_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onPickFiles),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_folder), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.add_book_folder)) },
                supportingContent = { Text(stringResource(Res.string.add_book_folder_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onPickFolder),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_paste), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.add_book_paste)) },
                supportingContent = { Text(stringResource(Res.string.add_book_paste_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onPasteText),
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_cloud), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.add_book_aozora)) },
                supportingContent = { Text(stringResource(Res.string.add_book_aozora_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onFreeBooks),
            )
            CatalogRows(catalogs, onOpenCatalog, onEditCatalog, colors)
            ListItem(
                leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.catalog_add_title)) },
                supportingContent = { Text(stringResource(Res.string.add_book_catalog_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onAddCatalog),
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            // Not ways to add a book, so below the line.
            if (onRefresh != null) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    headlineContent = { Text(stringResource(Res.string.library_refresh)) },
                    supportingContent = { Text(stringResource(Res.string.library_refresh_details)) },
                    colors = colors,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onRefresh),
                )
            }
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_export), contentDescription = null) },
                headlineContent = { Text(stringResource(Res.string.library_export)) },
                supportingContent = { Text(stringResource(Res.string.library_export_details)) },
                colors = colors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onExport),
            )
        }
    }
}

/** The reader's own servers, to browse or change. */
@Composable
internal fun CatalogRows(catalogs: List<OpdsCatalog>, onOpenCatalog: (OpdsCatalog) -> Unit, onEditCatalog: (OpdsCatalog) -> Unit, colors: ListItemColors) {
    for (catalog in catalogs) {
        ListItem(
            leadingContent = { Icon(painterResource(Res.drawable.ic_cloud), contentDescription = null) },
            headlineContent = { Text(catalog.title) },
            supportingContent = {
                if (catalog.needsPassword) {
                    Text(stringResource(Res.string.catalog_password_needed), color = MaterialTheme.colorScheme.error)
                } else {
                    Text(catalog.url.substringAfter("://"))
                }
            },
            trailingContent = {
                IconButton(onClick = { onEditCatalog(catalog) }) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = stringResource(Res.string.catalog_edit_title),
                    )
                }
            },
            colors = colors,
            // Opening it would only fail for the missing password: ask for it instead.
            modifier = Modifier.clickable(role = Role.Button) {
                if (catalog.needsPassword) onEditCatalog(catalog) else onOpenCatalog(catalog)
            },
        )
    }
}
