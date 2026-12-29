package app.honmani.reader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.book_difficulty
import app.honmani.reader.sharedui.resources.book_fit_fits
import app.honmani.reader.ui.library.BookFit
import app.honmani.reader.ui.theme.LocalEInk
import org.jetbrains.compose.resources.stringResource

/**
 * How hard a book is, as a small rounded label for a cover corner or a list row: the JLPT level it is about, "≈ N3",
 * which says something to a beginner; the exact number (1–100) with [exact], where words beside it explain it.
 * [description] is what a screen reader says instead.
 */
@Composable
fun DifficultyBadge(
    difficulty: Int,
    modifier: Modifier = Modifier,
    description: String = stringResource(Res.string.book_difficulty, difficulty),
    /** The reader's skill: a book that fits it stands out, in the colours of the book sheet's "Fits you". */
    skill: Int? = null,
    exact: Boolean = false,
) {
    val fits = skill != null && BookFit.of(difficulty, skill) == BookFit.FITS
    val spoken = if (fits) "$description, ${stringResource(Res.string.book_fit_fits)}" else description
    val eInk = LocalEInk.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = when {
            fits -> MaterialTheme.colorScheme.primary
            eInk -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        },
        contentColor = if (fits) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        // An edge of its own: over a cover as light or dark as the theme the badge would melt into it.
        border = BorderStroke(1.dp, if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Text(
            text = if (exact) "$difficulty" else difficultyShort(difficulty),
            maxLines = 1,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .clearAndSetSemantics { contentDescription = spoken },
        )
    }
}
