package app.honmani.reader.ui.reader

import androidx.compose.ui.graphics.Color
import app.honmani.reader.R

/**
 * The colours of the reader's highlights, in the order of [HighlightEntity.color]: yellow, green,
 * blue, pink. `assets/honmani/highlights.js` draws them with the same hues.
 */
val HIGHLIGHT_SWATCHES = listOf(Color(0xFFFFD500), Color(0xFF3CC864), Color(0xFF4696FF), Color(0xFFFF5AA0))

/** The names of [HIGHLIGHT_SWATCHES] for TalkBack, in the same order. */
val HIGHLIGHT_NAMES = listOf(R.string.highlight_yellow, R.string.highlight_green, R.string.highlight_blue, R.string.highlight_pink)
