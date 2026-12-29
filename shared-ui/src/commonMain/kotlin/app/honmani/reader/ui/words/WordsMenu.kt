package app.honmani.reader.ui.words

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_all_to_anki
import app.honmani.reader.sharedui.resources.action_check_against_anki
import app.honmani.reader.sharedui.resources.action_more_options
import app.honmani.reader.sharedui.resources.deck_add
import app.honmani.reader.sharedui.resources.export_csv
import app.honmani.reader.sharedui.resources.export_csv_detail
import app.honmani.reader.sharedui.resources.export_own
import app.honmani.reader.sharedui.resources.export_own_detail
import app.honmani.reader.sharedui.resources.export_package
import app.honmani.reader.sharedui.resources.export_package_detail
import app.honmani.reader.sharedui.resources.export_package_detail_decks
import app.honmani.reader.sharedui.resources.export_text
import app.honmani.reader.sharedui.resources.export_text_detail
import app.honmani.reader.sharedui.resources.how_open
import app.honmani.reader.sharedui.resources.ic_add_card
import app.honmani.reader.sharedui.resources.ic_book_file
import app.honmani.reader.sharedui.resources.ic_export
import app.honmani.reader.sharedui.resources.ic_hidden
import app.honmani.reader.sharedui.resources.ic_sort
import app.honmani.reader.sharedui.resources.ic_tune
import app.honmani.reader.sharedui.resources.ignored_words_open
import app.honmani.reader.sharedui.resources.known_title
import app.honmani.reader.sharedui.resources.session_open
import app.honmani.reader.sharedui.resources.words_export
import app.honmani.reader.sharedui.resources.words_export_open
import app.honmani.reader.sharedui.resources.words_kind_open
import app.honmani.reader.sharedui.resources.words_pick_book_open
import app.honmani.reader.sharedui.resources.words_review_here
import app.honmani.reader.sharedui.resources.words_sort
import app.honmani.reader.ui.known.KnownWordsSheet
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
    /** The package without the words that came from an Anki deck and were never looked up; null while there are none. */
    onExportOwnPackage: (() -> Unit)? = null,
    onExportCsv: () -> Unit,
    exportEnabled: Boolean,
    ankiEnabled: Boolean = true,
    /** Makes a card of every Learning word that has none ([notInAnki] of them); null while it can't. */
    onAddAllToAnki: (() -> Unit)? = null,
    notInAnki: Int = 0,
    /** Asks Anki whether the cards marked here are still there; null while it can't. */
    onCheckAnki: (() -> Unit)? = null,
    /** Reviews the [waitingForAnki] words here that are Anki's without a card; null while there are none. */
    onReviewHere: (() -> Unit)? = null,
    waitingForAnki: Int = 0,
    onOpenDictionaries: (() -> Unit)? = null,
    /** Opens the list's order menu. */
    onSort: (() -> Unit)? = null,
    /** Opens the choice of one kind of words. */
    onPickKind: (() -> Unit)? = null,
    /** Asks for the file of an Anki deck to study here. */
    onAddDeck: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    /** The menu shows the exports. */
    var exporting by remember { mutableStateOf(false) }
    var showKnown by rememberSaveable { mutableStateOf(false) }
    if (showKnown) KnownWordsSheet(onDismiss = { showKnown = false }, onOpenDictionaries = onOpenDictionaries)
    Box {
        IconButton(onClick = {
            exporting = false
            open = true
        }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.action_more_options))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            if (exporting) {
                Text(
                    text = stringResource(Res.string.words_export),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                )
                if (ankiEnabled) ExportItem(
                    title = Res.string.export_package,
                    detail = if (onExportOwnPackage != null) Res.string.export_package_detail_decks else Res.string.export_package_detail,
                    icon = Res.drawable.ic_add_card,
                    enabled = exportEnabled,
                    onClick = {
                        open = false
                        onExportPackage()
                    },
                )
                if (ankiEnabled && onExportOwnPackage != null) ExportItem(
                    title = Res.string.export_own,
                    detail = Res.string.export_own_detail,
                    icon = Res.drawable.ic_add_card,
                    enabled = exportEnabled,
                    onClick = {
                        open = false
                        onExportOwnPackage()
                    },
                )
                if (ankiEnabled) ExportItem(
                    title = Res.string.export_text,
                    detail = Res.string.export_text_detail,
                    icon = Res.drawable.ic_export,
                    enabled = exportEnabled,
                    onClick = {
                        open = false
                        onExport()
                    },
                )
                HorizontalDivider()
                ExportItem(
                    title = Res.string.export_csv,
                    detail = Res.string.export_csv_detail,
                    icon = Res.drawable.ic_export,
                    enabled = exportEnabled,
                    onClick = {
                        open = false
                        onExportCsv()
                    },
                )
                return@DropdownMenu
            }
            if (onSort != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.words_sort), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_sort), contentDescription = null) },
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
            if (onPickKind != null) DropdownMenuItem(
                text = { Text(stringResource(Res.string.words_kind_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_tune), contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onPickKind()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.how_open), style = MaterialTheme.typography.bodyLarge) },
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
                text = { Text(stringResource(Res.string.session_open), style = MaterialTheme.typography.bodyLarge) },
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
                text = { Text(stringResource(Res.string.ignored_words_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_hidden), contentDescription = null) },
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
                text = { Text(stringResource(Res.string.words_pick_book_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_book_file), contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onPickBook()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            if (onAddDeck != null) DropdownMenuItem(
                text = { Text(stringResource(Res.string.deck_add), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_add_card), contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onAddDeck()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.known_title), style = MaterialTheme.typography.bodyLarge) },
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
            // Also without Anki on this device: that is when it is needed.
            if (onReviewHere != null) DropdownMenuItem(
                text = {
                    Text(pluralStringResource(Res.plurals.words_review_here, waitingForAnki, waitingForAnki), style = MaterialTheme.typography.bodyLarge)
                },
                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = {
                    open = false
                    onReviewHere()
                },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            if (ankiEnabled) {
                HorizontalDivider()
                if (onAddAllToAnki != null) DropdownMenuItem(
                    text = { Text(stringResource(Res.string.action_add_all_to_anki, notInAnki), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_add_card), contentDescription = null) },
                    colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    onClick = {
                        open = false
                        onAddAllToAnki()
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
                DropdownMenuItem(
                    enabled = onCheckAnki != null,
                    text = { Text(stringResource(Res.string.action_check_against_anki), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    onClick = {
                        open = false
                        onCheckAnki?.invoke()
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.words_export_open), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_export), contentDescription = null) },
                colors = MenuDefaults.itemColors(leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant),
                onClick = { exporting = true },
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
        }
    }
}

@Composable
private fun ExportItem(title: StringResource, detail: StringResource, icon: DrawableResource, enabled: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        enabled = enabled,
        text = {
            Column(Modifier.padding(vertical = 6.dp)) {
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
