package app.honmani.reader.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_clear
import app.honmani.reader.sharedui.resources.settings_search_hint
import app.honmani.reader.sharedui.resources.settings_search_none
import app.honmani.reader.ui.ClearFocusWithKeyboard
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A row with an on/off switch, the one every plain switch in Settings uses: the whole row toggles. The
 * text comes from the setting's [SettingsEntry], the same text Settings search shows; an entry marked
 * `summaryInInfo` keeps its details behind an ⓘ button instead of under the title.
 */
@Composable
fun SettingsSwitchRow(
    entry: SettingsEntry,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    colors: ListItemColors = ListItemDefaults.colors(),
) {
    SettingsSwitchRow(
        title = entry.title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        summary = entry.summary,
        summaryInInfo = entry.summaryInInfo,
        modifier = modifier,
        colors = colors,
    )
}

/** The same row for a text that is not in the index; a switch that [enabled] is off greys out. */
@Composable
fun SettingsSwitchRow(
    title: StringResource,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: StringResource? = null,
    summaryInInfo: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    colors: ListItemColors = ListItemDefaults.colors(),
) {
    val titleText = stringResource(title)
    val rowColors = if (enabled) {
        colors
    } else {
        ListItemDefaults.colors(
            headlineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            supportingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
        )
    }
    ListItem(
        headlineContent = { Text(titleText) },
        supportingContent = if (summary != null && !summaryInInfo) {
            { Text(stringResource(summary)) }
        } else {
            null
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (summary != null && summaryInInfo) InfoAction(titleText, stringResource(summary))
                Switch(checked = checked, onCheckedChange = null, enabled = enabled)
            }
        },
        colors = rowColors,
        modifier = modifier.shownIfSought(title).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

/** A row that opens something: [entry]'s title and details, the whole row a button. */
@Composable
fun SettingsActionRow(entry: SettingsEntry, onClick: () -> Unit, modifier: Modifier = Modifier, opensPage: Boolean = false) {
    ListItem(
        trailingContent = if (opensPage) {
            { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
        } else {
            null
        },
        headlineContent = { Text(stringResource(entry.title)) },
        supportingContent = if (entry.summary != null) {
            { Text(stringResource(entry.summary)) }
        } else {
            null
        },
        modifier = modifier.shownIfSought(entry.title).clickable(role = Role.Button, onClick = onClick),
    )
}

/** The search field below the main Settings list, or above it in a wide window. */
@Composable
fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    ClearFocusWithKeyboard()
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.settings_search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_clear))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboard?.hide()
            focusManager.clearFocus()
        }),
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** One search result: the setting's title and details, under the path to it ("Flashcards › Anki"). */
@Composable
fun SettingsSearchResult(entry: SettingsEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val path = entry.page.trail().map { stringResource(it.title) }.joinToString(" › ")
    ListItem(
        overlineContent = { Text(path) },
        headlineContent = { Text(stringResource(entry.title)) },
        supportingContent = if (entry.summary != null) {
            { Text(stringResource(entry.summary), maxLines = 2) }
        } else {
            null
        },
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** Said, politely, when nothing matches, so a screen reader hears the answer to what was typed. */
@Composable
fun SettingsSearchNone(query: String, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.settings_search_none, query.trim()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * A row that only names a setting whose choices (chips, a slider) follow under it: [entry]'s title and details.
 * [info] is the longer explanation behind an ⓘ button, if the setting has one.
 */
@Composable
fun SettingsTextRow(
    entry: SettingsEntry,
    modifier: Modifier = Modifier,
    info: StringResource? = null,
    colors: ListItemColors = ListItemDefaults.colors(),
) {
    ListItem(
        headlineContent = { Text(stringResource(entry.title)) },
        supportingContent = if (entry.summary != null) {
            { Text(stringResource(entry.summary)) }
        } else {
            null
        },
        trailingContent = if (info != null) {
            { InfoAction(stringResource(entry.title), stringResource(info)) }
        } else {
            null
        },
        colors = colors,
        modifier = modifier.shownIfSought(entry.title),
    )
}

/** The name of the setting a search in Settings was after: the screen opens scrolled to it. */
internal val LocalSoughtSetting = staticCompositionLocalOf<StringResource?> { null }

/** Brings the setting called [name] into sight if it is the one searched for, framed in the accent colour for a moment so the eye finds it. */
@Composable
internal fun Modifier.shownIfSought(name: StringResource?): Modifier {
    if (name == null || LocalSoughtSetting.current != name) return this
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val mark = remember { Animatable(1f) }
    val moves = LocalMotionEnabled.current
    LaunchedEffect(size != IntSize.Zero) {
        if (size == IntSize.Zero) return@LaunchedEffect
        // With room above and below, so that it stands clear of the screen's edge.
        requester.bringIntoView(Rect(0f, -2f * size.height, size.width.toFloat(), 3f * size.height))
        if (moves) {
            mark.animateTo(0f, tween(durationMillis = 700, delayMillis = SOUGHT_MS))
        } else {
            delay(SOUGHT_MS.toLong())
            mark.snapTo(0f)
        }
    }
    val color = MaterialTheme.colorScheme.primary
    return bringIntoViewRequester(requester).onSizeChanged { size = it }.drawWithContent {
        drawContent()
        if (mark.value > 0f) {
            val stroke = 2.dp.toPx()
            val inset = 4.dp.toPx()
            val topLeft = Offset(inset, inset)
            val frame = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            val corner = CornerRadius(16.dp.toPx())
            drawRoundRect(color, topLeft, frame, corner, alpha = SOUGHT_TINT * mark.value)
            drawRoundRect(color, topLeft, frame, corner, style = Stroke(stroke), alpha = mark.value)
        }
    }
}

private const val SOUGHT_TINT = 0.12f

/** How long the frame stays before it fades. */
private const val SOUGHT_MS = 2_000
