package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.manga.MangaMark
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaTracking
import app.honmani.reader.data.manga.TrackerManga
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_done
import app.honmani.reader.sharedui.resources.manga_tracking_ask
import app.honmani.reader.sharedui.resources.manga_tracking_chapter
import app.honmani.reader.sharedui.resources.manga_tracking_chapters
import app.honmani.reader.sharedui.resources.manga_tracking_checking
import app.honmani.reader.sharedui.resources.manga_tracking_choose
import app.honmani.reader.sharedui.resources.manga_tracking_chosen
import app.honmani.reader.sharedui.resources.manga_tracking_ended
import app.honmani.reader.sharedui.resources.manga_tracking_how
import app.honmani.reader.sharedui.resources.manga_tracking_next
import app.honmani.reader.sharedui.resources.manga_tracking_no_connection
import app.honmani.reader.sharedui.resources.manga_tracking_none
import app.honmani.reader.sharedui.resources.manga_tracking_not_found
import app.honmani.reader.sharedui.resources.manga_tracking_not_saved
import app.honmani.reader.sharedui.resources.manga_tracking_now
import app.honmani.reader.sharedui.resources.manga_tracking_open
import app.honmani.reader.sharedui.resources.manga_tracking_refused
import app.honmani.reader.sharedui.resources.manga_tracking_search
import app.honmani.reader.sharedui.resources.manga_tracking_sign_in
import app.honmani.reader.sharedui.resources.manga_tracking_sign_out
import app.honmani.reader.sharedui.resources.manga_tracking_signed_in
import app.honmani.reader.sharedui.resources.manga_tracking_skip
import app.honmani.reader.sharedui.resources.manga_tracking_skipped
import app.honmani.reader.sharedui.resources.manga_tracking_token
import app.honmani.reader.sharedui.resources.manga_tracking_volume
import app.honmani.reader.sharedui.resources.manga_tracking_waiting
import app.honmani.reader.sharedui.resources.settings_manga_tracking_summary
import app.honmani.reader.ui.settings.SettingsEntry
import app.honmani.reader.ui.theme.ja
import java.io.IOException
import org.jetbrains.compose.resources.stringResource

/** The row in Settings that signs in to AniList, or shows as whom. */
@Composable
internal fun MangaTrackingRow() {
    val tracking = LocalHonmaniContainer.current.mangaTracking
    val notes by tracking.notes.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val name = notes.name
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.MANGA_TRACKING.title)) },
        supportingContent = {
            Text(
                when {
                    name == null -> stringResource(Res.string.settings_manga_tracking_summary)
                    notes.signInEnded -> stringResource(Res.string.manga_tracking_ended)
                    else -> stringResource(Res.string.manga_tracking_signed_in, name)
                },
                color = if (notes.signInEnded) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
        },
        modifier = Modifier.clickable(role = Role.Button) { open = true },
    )
    if (open) MangaTrackingDialog(tracking, notes, onDismiss = { open = false })
}

@Composable
internal fun MangaTrackingDialog(tracking: MangaTracking, notes: MangaTracking.Notes, onDismiss: () -> Unit) {
    val actions = LocalPlatformActions.current
    val signIn by tracking.signIn.collectAsStateWithLifecycle()
    val signedIn = notes.name != null && !notes.signInEnded
    val page = MangaTracking.signInPage(actions.isDesktop) ?: return
    var token by remember { mutableStateOf("") }
    val open = {
        tracking.signInOpened()
        actions.openExternalUrl(page)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SettingsEntry.MANGA_TRACKING.title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (signedIn) {
                    Text(stringResource(Res.string.manga_tracking_signed_in, notes.name.orEmpty()), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(Res.string.manga_tracking_how))
                } else {
                    Text(stringResource(Res.string.manga_tracking_ask))
                    if (actions.isDesktop) {
                        TextButton(onClick = open) { Text(stringResource(Res.string.manga_tracking_open)) }
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            singleLine = true,
                            label = { Text(stringResource(Res.string.manga_tracking_token)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                val trouble = when (signIn) {
                    MangaTracking.SignIn.REFUSED -> Res.string.manga_tracking_refused
                    MangaTracking.SignIn.NO_CONNECTION -> Res.string.manga_tracking_no_connection
                    MangaTracking.SignIn.NOT_SAVED -> Res.string.manga_tracking_not_saved
                    MangaTracking.SignIn.IDLE, MangaTracking.SignIn.CHECKING -> null
                }
                if (signIn == MangaTracking.SignIn.CHECKING) Text(stringResource(Res.string.manga_tracking_checking))
                if (trouble != null) Text(stringResource(trouble), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            when {
                signedIn -> TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_done)) }
                actions.isDesktop -> TextButton(enabled = token.isNotBlank() && signIn != MangaTracking.SignIn.CHECKING, onClick = { tracking.signIn(token) }) {
                    Text(stringResource(Res.string.manga_tracking_sign_in))
                }
                else -> TextButton(enabled = signIn != MangaTracking.SignIn.CHECKING, onClick = open) { Text(stringResource(Res.string.manga_tracking_sign_in)) }
            }
        },
        dismissButton = {
            if (signedIn) {
                TextButton(onClick = tracking::signOut) { Text(stringResource(Res.string.manga_tracking_sign_out)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
            }
        },
    )
}

/** On a manga's page, while signed in: what AniList was told about it; a tap chooses its entry there. */
@Composable
internal fun MangaTrackingLine(series: MangaSeries, modifier: Modifier = Modifier) {
    val tracking = LocalHonmaniContainer.current.mangaTracking
    val notes by tracking.notes.collectAsStateWithLifecycle()
    if (notes.name == null) return
    var choosing by rememberSaveable(series.seriesId) { mutableStateOf(false) }
    val link = notes.links[series.seriesId]
    val told = notes.told[series.seriesId] ?: MangaMark()
    val text = when {
        notes.signInEnded -> stringResource(Res.string.manga_tracking_ended)
        series.seriesId in notes.skipped -> stringResource(Res.string.manga_tracking_skipped)
        series.seriesId in notes.notFound -> stringResource(Res.string.manga_tracking_not_found)
        link == null -> stringResource(Res.string.manga_tracking_next)
        told.chapter > 0 -> stringResource(Res.string.manga_tracking_chapter, told.chapter)
        told.volume > 0 -> stringResource(Res.string.manga_tracking_volume, told.volume)
        else -> stringResource(Res.string.manga_tracking_waiting)
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.clickable(role = Role.Button) { choosing = true }.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
    )
    if (choosing) MangaTrackingSheet(series, link, tracking, onDismiss = { choosing = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MangaTrackingSheet(series: MangaSeries, link: MangaTracking.Link?, tracking: MangaTracking, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf(series.title) }
    var searches by remember { mutableIntStateOf(1) }
    var found by remember { mutableStateOf<List<TrackerManga>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(searches) {
        if (query.isBlank()) return@LaunchedEffect
        found = null
        failed = false
        try {
            found = tracking.search(query.trim())
        } catch (_: IOException) {
            failed = true
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(Res.string.manga_tracking_choose), style = MaterialTheme.typography.titleLarge)
            if (link != null) {
                Text(
                    stringResource(Res.string.manga_tracking_now, link.title),
                    style = MaterialTheme.typography.bodyMedium.ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text(stringResource(Res.string.manga_tracking_search)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { searches++ }),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(vertical = 8.dp)) {
            val results = found
            if (results.isNullOrEmpty()) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                        when {
                            failed -> Text(stringResource(Res.string.manga_tracking_no_connection))
                            results == null -> CircularProgressIndicator()
                            else -> Text(stringResource(Res.string.manga_tracking_none))
                        }
                    }
                }
            }
            items(results.orEmpty(), key = { it.id }) { manga ->
                val about = listOfNotNull(
                    manga.title.takeIf { manga.native != null },
                    manga.year?.toString(),
                    manga.chapters?.let { stringResource(Res.string.manga_tracking_chapters, it) },
                ).joinToString(" · ")
                ListItem(
                    headlineContent = { Text(manga.native ?: manga.title, style = MaterialTheme.typography.bodyLarge.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = if (about.isEmpty()) null else ({ Text(about) }),
                    trailingContent = if (manga.id == link?.id) ({ Text(stringResource(Res.string.manga_tracking_chosen)) }) else null,
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(role = Role.Button) {
                        tracking.choose(series.seriesId, manga)
                        onDismiss()
                    },
                )
            }
        }
        TextButton(
            onClick = {
                tracking.skip(series.seriesId)
                onDismiss()
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        ) { Text(stringResource(Res.string.manga_tracking_skip)) }
    }
}
