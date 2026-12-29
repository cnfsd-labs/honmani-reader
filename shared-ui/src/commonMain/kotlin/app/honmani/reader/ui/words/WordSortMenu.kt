package app.honmani.reader.ui.words

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.words_kind_all
import org.jetbrains.compose.resources.stringResource

/**
 * The Words lists' order menu, like the library's: opened from the ⋮ menu ("Sort words"), anchored
 * where it sits, so the filter chips keep the room for their counts.
 */
@Composable
internal fun WordSortMenu(filter: WordFilter, current: WordSort, expanded: Boolean, onDismiss: () -> Unit, onSelect: (WordSort) -> Unit) {
    Box {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            for (sort in WordSort.options(filter)) {
                DropdownMenuItem(
                    text = { Text(stringResource(sort.label), style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = if (sort == current) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    colors = MenuDefaults.itemColors(trailingIconColor = MaterialTheme.colorScheme.primary),
                    onClick = {
                        onDismiss()
                        onSelect(sort)
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .semantics { selected = sort == current },
                )
            }
        }
    }
}

/** The menu "Show only…": one kind of words ([WordKind]), or all again. */
@Composable
internal fun WordKindMenu(current: WordKind?, expanded: Boolean, onDismiss: () -> Unit, onSelect: (WordKind?) -> Unit) {
    Box {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            for (kind in listOf(null) + WordKind.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(kind?.label ?: Res.string.words_kind_all), style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = if (kind == current) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                    colors = MenuDefaults.itemColors(trailingIconColor = MaterialTheme.colorScheme.primary),
                    onClick = {
                        onDismiss()
                        onSelect(kind)
                    },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .semantics { selected = kind == current },
                )
            }
        }
    }
}
