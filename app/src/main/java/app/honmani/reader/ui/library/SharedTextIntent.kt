package app.honmani.reader.ui.library

import android.content.Intent

/**
 * The text of a "Share" intent that carries text and no file (a file goes through
 * [OpenedBooks.bookUris]); null for any other intent. A share with empty text is returned too,
 * so the reader hears that it was empty.
 */
fun SharedText.fromIntent(intent: Intent?): SharedText.Shared? {
    if (intent?.action != Intent.ACTION_SEND) return null
    if (intent.type?.startsWith("text/") != true) return null
    if (intent.hasExtra(Intent.EXTRA_STREAM)) return null
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
    val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
        ?: intent.getStringExtra(Intent.EXTRA_TITLE)
    return SharedText.Shared(text, title)
}
