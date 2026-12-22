package app.honmani.reader.ui.settings

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import app.honmani.reader.data.sync.SyncFailure
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.sync_fail_hotspot
import app.honmani.reader.sharedui.resources.sync_fail_network
import app.honmani.reader.sharedui.resources.sync_fail_network_http
import app.honmani.reader.sharedui.resources.sync_fail_other
import app.honmani.reader.sharedui.resources.sync_fail_server
import app.honmani.reader.sharedui.resources.sync_fail_server_http
import app.honmani.reader.sharedui.resources.sync_fail_unauthorized
import app.honmani.reader.sharedui.resources.words_just_now
import org.jetbrains.compose.resources.stringResource

/** A short human reason for [failure] ("server unreachable"), lower case, for use in a sentence. */
@Composable
fun syncFailureReason(failure: SyncFailure): String = when (failure.reason) {
    SyncFailure.Kind.UNAUTHORIZED -> stringResource(Res.string.sync_fail_unauthorized)
    SyncFailure.Kind.NETWORK ->
        failure.status?.let { stringResource(Res.string.sync_fail_network_http, it) } ?: stringResource(Res.string.sync_fail_network)
    SyncFailure.Kind.SERVER ->
        failure.status?.let { stringResource(Res.string.sync_fail_server_http, it) } ?: stringResource(Res.string.sync_fail_server)
    SyncFailure.Kind.HOTSPOT -> stringResource(Res.string.sync_fail_hotspot)
    SyncFailure.Kind.OTHER -> stringResource(Res.string.sync_fail_other)
}

/** "2 minutes ago" (Android says "0 minutes ago" for the first minute). */
@Composable
fun syncAgo(at: Long, now: Long = System.currentTimeMillis()): String =
    if (now - at < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(Res.string.words_just_now)
    } else {
        DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
