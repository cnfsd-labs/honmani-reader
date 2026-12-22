package app.honmani.reader.ui

import androidx.compose.runtime.Composable

/**
 * Wraps an action that starts background work with a progress notification (dictionary
 * downloads and imports). From Android 13 apps need a permission to show notifications at all;
 * without it the work runs unseen. The question comes when the reader starts such work, and the
 * action runs whatever the answer: the notification is a convenience, not a requirement.
 */
@Composable
expect fun rememberWithNotifications(): (() -> Unit) -> Unit
