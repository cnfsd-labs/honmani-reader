package app.honmani.reader.ui.reader

import androidx.compose.ui.graphics.Color
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.highlight_blue
import app.honmani.reader.sharedui.resources.highlight_green
import app.honmani.reader.sharedui.resources.highlight_pink
import app.honmani.reader.sharedui.resources.highlight_yellow

/**
 * The colours of the reader's highlights, in the order of [HighlightEntity.color]: yellow, green,
 * blue, pink. `assets/honmani/highlights.js` draws them with the same hues.
 */
val HIGHLIGHT_SWATCHES = listOf(Color(0xFFFFD500), Color(0xFF3CC864), Color(0xFF4696FF), Color(0xFFFF5AA0))

/** The names of [HIGHLIGHT_SWATCHES] for TalkBack, in the same order. */
val HIGHLIGHT_NAMES = listOf(Res.string.highlight_yellow, Res.string.highlight_green, Res.string.highlight_blue, Res.string.highlight_pink)
