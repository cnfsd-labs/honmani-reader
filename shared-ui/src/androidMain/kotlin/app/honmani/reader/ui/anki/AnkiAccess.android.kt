package app.honmani.reader.ui.anki

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.anki_explain_continue
import app.honmani.reader.sharedui.resources.anki_explain_read_text
import app.honmani.reader.sharedui.resources.anki_explain_read_title
import app.honmani.reader.sharedui.resources.anki_explain_text
import app.honmani.reader.sharedui.resources.anki_explain_title
import app.honmani.reader.sharedui.resources.anki_no_permission
import app.honmani.reader.sharedui.resources.anki_no_permission_settings
import app.honmani.reader.sharedui.resources.anki_not_installed
import app.honmani.reader.sharedui.resources.anki_permission_granted_tap_again
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** AnkiDroid's permission to add cards; the app's manifest asks for it. */
const val ANKIDROID_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
const val ANKIDROID_STORE_URL = "https://play.google.com/store/apps/details?id=com.ichi2.anki"

@Composable
actual fun rememberAnkiAccess(reads: Boolean): AnkiAccess {
    val context = LocalContext.current
    val messages = rememberMessages()
    val container = LocalHonmaniContainer.current
    val anki = container.ankiApi
    val pending = remember { arrayOfNulls<() -> Unit>(1) }
    // Saved, like the launcher's result, across a recreation while the dialog is open.
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pending[0]
        pending[0] = null
        val devicePreferences = container.deviceStore
        val rationaleAfter = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, ANKIDROID_PERMISSION)
        val refusedBefore = devicePreferences.getBoolean(KEY_REFUSED_WITHOUT_RATIONALE, false)
        if (!granted && activity != null) {
            devicePreferences.edit { putBoolean(KEY_REFUSED_WITHOUT_RATIONALE, !rationaleAfter) }
        }
        when {
            // The screen was recreated while the dialog was open: the tapped action is gone.
            granted -> action?.invoke() ?: container.showMessage(textOf(Res.string.anki_permission_granted_tap_again))
            activity != null && deniedForGood(rationaleBefore, rationaleAfter, refusedBefore) -> {
                container.showMessage(textOf(Res.string.anki_no_permission_settings))
                openAppSettings(context)
            }
            else -> container.showMessage(textOf(Res.string.anki_no_permission))
        }
    }
    // Android's own question names neither Anki nor why: told first.
    var explaining by rememberSaveable { mutableStateOf(false) }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(if (reads) Res.string.anki_explain_read_title else Res.string.anki_explain_title)) },
            text = { Text(stringResource(if (reads) Res.string.anki_explain_read_text else Res.string.anki_explain_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        explaining = false
                        rationaleBefore = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, ANKIDROID_PERMISSION)
                        launcher.launch(ANKIDROID_PERMISSION)
                    },
                ) { Text(stringResource(Res.string.anki_explain_continue)) }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
    return remember(launcher) {
        AnkiAccess { action ->
            when {
                anki.packageName() == null -> {
                    container.showMessage(textOf(ankiMissing))
                    openStore(context)
                }
                anki.hasPermission() -> action()
                else -> {
                    pending[0] = action
                    explaining = true
                }
            }
        }
    }
}

/** Device preference: the last refusal left Android without a rationale to show. */
private const val KEY_REFUSED_WITHOUT_RATIONALE = "anki_permission_refused_without_rationale"

@Composable
actual fun rememberAnkiInstalled(): Boolean {
    val anki = LocalHonmaniContainer.current.ankiApi
    // Looked up again when the screen resumes.
    var installed by remember { mutableStateOf(anki.packageName() != null) }
    LifecycleResumeEffect(Unit) {
        installed = anki.packageName() != null
        onPauseOrDispose {}
    }
    return installed
}

actual val ankiMissing: StringResource get() = Res.string.anki_not_installed

/**
 * Whether a refused permission request means Android shows no dialog any more ("Don't ask again",
 * or a second Deny on Android 11+), so only the app's settings can allow it. Android gives no
 * rationale both then and when the dialog was only dismissed (Back, outside tap) before any Deny:
 * - a rationale now: the reader denied once, the dialog still comes next time;
 * - a rationale before but none now: this refusal was the final one;
 * - none before or now: final only if the previous refusal also ended without one (a first
 *   dismissal doesn't send the reader to the settings; a refusal with no dialog shown does).
 */
fun deniedForGood(rationaleBefore: Boolean, rationaleAfter: Boolean, refusedWithoutRationaleBefore: Boolean): Boolean =
    !rationaleAfter && (rationaleBefore || refusedWithoutRationaleBefore)

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // A trimmed system without that page; the message says where to allow it.
    }
}

private fun openStore(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ANKIDROID_STORE_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No browser or store; the message already says what to install.
    }
}
