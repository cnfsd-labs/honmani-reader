package app.honmani.reader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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
    /** The reader's skill: a book that fits it has an edge and a soft glow in the accent colour. Still, not pulsing: several can be in sight. */
    skill: Int? = null,
    exact: Boolean = false,
) {
    val fits = skill != null && BookFit.of(difficulty, skill) == BookFit.FITS
    val spoken = if (fits) "$description, ${stringResource(Res.string.book_fit_fits)}" else description
    val eInk = LocalEInk.current
    // Paper shows no glow: there the badge is filled.
    val filled = fits && eInk
    val glow = if (fits && !eInk) MaterialTheme.colorScheme.primary else null
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = when {
            filled -> MaterialTheme.colorScheme.primary
            eInk -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        },
        contentColor = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        // An edge of its own: over a cover as light or dark as the theme the badge would melt into it.
        border = BorderStroke(
            width = if (glow != null) 1.5.dp else 1.dp,
            color = glow ?: if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        modifier = if (glow != null) modifier.drawBehind { drawGlow(glow) } else modifier,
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

/** Light around the badge that gets weaker outwards: rounded shapes laid over each other, each a little larger. */
private fun DrawScope.drawGlow(color: Color) {
    for (step in 1..GLOW_STEPS) {
        val out = step * 1.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(-out, -out),
            size = Size(size.width + 2 * out, size.height + 2 * out),
            cornerRadius = CornerRadius(8.dp.toPx() + out),
            alpha = 0.11f,
        )
    }
}

private const val GLOW_STEPS = 5
