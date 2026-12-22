package app.honmani.reader.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.data.library.DEVICE_STORAGE_URI
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.settings_watched_change
import app.honmani.reader.sharedui.resources.settings_watched_choose
import app.honmani.reader.sharedui.resources.settings_watched_failed
import app.honmani.reader.sharedui.resources.settings_watched_none
import app.honmani.reader.sharedui.resources.settings_watched_stop
import app.honmani.reader.sharedui.resources.settings_watched_stop_details
import app.honmani.reader.sharedui.resources.settings_watched_title
import app.honmani.reader.sharedui.resources.settings_watched_unavailable
import app.honmani.reader.sharedui.resources.settings_watched_watching
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Books and sync: the optional folder the library looks in for new books when it opens.
 * It says plainly when the folder can no longer be read.
 */
@Composable
fun WatchedFolderSection() {
    val context = LocalContext.current
    val messages = rememberMessages()
    val watched = remember { (context.applicationContext as HonmaniApplication).container.watchedFolder }
    var state by remember { mutableStateOf(watched.state()) }
    // A scan (the library opened meanwhile) or a permission taken back elsewhere changes it too.
    DisposableEffect(watched) {
        val stop = watched.observe { state = watched.state() }
        onDispose(stop)
    }
    LifecycleResumeEffect(Unit) {
        state = watched.state()
        onPauseOrDispose {}
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            if (!watched.choose(uri.toString())) {
                messages.show(textOf(Res.string.settings_watched_failed))
            }
            state = watched.state()
        }
    }
    val watching = state != WatchedFolder.State.None
    ListItem(
        headlineContent = { Text(stringResource(if (watching) Res.string.settings_watched_change else Res.string.settings_watched_choose)) },
        overlineContent = { Text(stringResource(Res.string.settings_watched_title)) },
        supportingContent = {
            when (val current = state) {
                WatchedFolder.State.None -> Text(stringResource(Res.string.settings_watched_none))
                is WatchedFolder.State.Watching -> Text(stringResource(Res.string.settings_watched_watching, current.name))
                is WatchedFolder.State.Unavailable -> Text(
                    stringResource(Res.string.settings_watched_unavailable, current.name),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        modifier = Modifier.clickable { picker.launch(DEVICE_STORAGE_URI) },
    )
    if (watching) {
        ListItem(
            headlineContent = { Text(stringResource(Res.string.settings_watched_stop)) },
            supportingContent = { Text(stringResource(Res.string.settings_watched_stop_details)) },
            modifier = Modifier.clickable {
                watched.stop()
                state = watched.state()
            },
        )
    }
}
