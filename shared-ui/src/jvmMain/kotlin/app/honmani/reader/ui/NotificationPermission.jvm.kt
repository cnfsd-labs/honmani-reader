package app.honmani.reader.ui

import androidx.compose.runtime.Composable

@Composable
actual fun rememberWithNotifications(): (() -> Unit) -> Unit = { action -> action() }
