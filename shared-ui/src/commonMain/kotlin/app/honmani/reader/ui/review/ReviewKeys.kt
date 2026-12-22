package app.honmani.reader.ui.review

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key

/** What a key does on a review card. */
enum class ReviewKey { SHOW, FORGOT, GOT_IT, SPEAK }

/** What [event]'s key does; an answer only counts once the card is [revealed]. */
internal fun reviewKey(event: KeyEvent, revealed: Boolean): ReviewKey? =
    if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) null else reviewKey(event.key, revealed)

fun reviewKey(key: Key, revealed: Boolean): ReviewKey? = when (key) {
    Key.Spacebar, Key.Enter, Key.NumPadEnter -> ReviewKey.SHOW.takeIf { !revealed }
    Key.One, Key.NumPad1 -> ReviewKey.FORGOT.takeIf { revealed }
    Key.Two, Key.NumPad2 -> ReviewKey.GOT_IT.takeIf { revealed }
    Key.R -> ReviewKey.SPEAK
    else -> null
}
