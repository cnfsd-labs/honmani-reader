package app.honmani.reader.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.library_book_not_selected
import app.honmani.reader.sharedui.resources.library_book_selected
import app.honmani.reader.sharedui.resources.library_filter_finished
import app.honmani.reader.sharedui.resources.library_opening
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.sharedui.resources.library_select_toggle
import app.honmani.reader.sharedui.resources.library_selection_details
import app.honmani.reader.ui.DifficultyBadge
import app.honmani.reader.ui.onSecondaryClick
import app.honmani.reader.ui.progress.SEAL_PAPER
import app.honmani.reader.ui.progress.SealStamp
import app.honmani.reader.ui.reader.BookPlace
import app.honmani.reader.ui.shownWhilePointed
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.pressScale
import java.io.File
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookCard(
    modifier: Modifier,
    book: LibraryBook,
    opening: Boolean,
    onOpen: () -> Unit,
    /** Opens book details (or toggles selection while selecting). */
    onLongPress: () -> Unit,
    difficulty: Int? = null,
    skill: Int? = null,
    /** Whether books are being selected: a tap then selects instead of opening. */
    selecting: Boolean = false,
    selected: Boolean = false,
    /** Marked for a moment: the book "Show" took the reader to. */
    highlighted: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    val selectedState = stringResource(Res.string.library_book_selected)
    val notSelectedState = stringResource(Res.string.library_book_not_selected)
    val openingState = stringResource(Res.string.library_opening)
    val inProgressPercent = if (book.progress > 0f && book.status != ReadingStatus.FINISHED) {
        BookPlace.percent(book.progress).coerceIn(1, 99)
    } else {
        null
    }
    val progressState = inProgressPercent?.let { stringResource(Res.string.library_progress, it) }
    Column(
        modifier = modifier
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = if (selecting) stringResource(Res.string.library_select_toggle) else null,
                onClick = onOpen,
                onLongClickLabel = stringResource(if (selecting) Res.string.library_select_toggle else Res.string.library_selection_details),
                onLongClick = onLongPress,
            )
            .onSecondaryClick(onLongPress)
            .semantics {
                if (selecting) {
                    this.selected = selected
                    stateDescription = if (selected) selectedState else notSelectedState
                } else if (opening) {
                    stateDescription = openingState
                } else if (progressState != null) {
                    stateDescription = progressState
                }
            },
    ) {
        val eInk = LocalEInk.current
        // A ring that fades in and out, and a small lift while it shows (a jump when animations are off).
        val ring by animateFloatAsState(if (highlighted) 1f else 0f, motionEffects(), label = "added ring")
        val lift by animateFloatAsState(if (highlighted) 1.04f else 1f, motionSpatial(), label = "added lift")
        Box(
            Modifier
                .pressScale(interactions)
                .graphicsLayer {
                    scaleX = lift
                    scaleY = lift
                },
        ) {
            Cover(book, elevation = if (eInk) 0.dp else 3.dp)
            if (ring > 0f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = ring }
                        .border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                )
            }
            // The bar alone: the percentage stands beside the author, off the artwork.
            if (inProgressPercent != null) CoverProgress(book.progress, Modifier.align(Alignment.BottomCenter))
            if (selected) {
                SelectedCover()
            }
            if (difficulty != null) {
                // In the corner that holds neither a cover's seal nor the finished one, at the same height with a progress bar below it as without.
                DifficultyBadge(
                    difficulty,
                    skill = skill,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = COVER_LEVEL_BOTTOM),
                )
            }
            if (book.status == ReadingStatus.FINISHED) {
                FinishedSeal(book.id.hashCode(), Modifier.align(Alignment.TopEnd))
            }
            if (opening) {
                MotionSpinner(modifier = Modifier.align(Alignment.Center))
            }
        }
        Row {
            BookTitle(
                book.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                modifier = Modifier.weight(1f).padding(top = 6.dp),
            )
            // With a mouse nobody thinks of a long press.
            if (LocalPlatformActions.current.isDesktop && !selecting) {
                IconButton(onClick = onLongPress, modifier = Modifier.padding(top = 2.dp).size(28.dp).shownWhilePointed(interactions)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.library_selection_details))
                }
            }
        }
        if (book.author != null || inProgressPercent != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = book.author.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.ja(),
                    color = quietText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (inProgressPercent != null) {
                    Text(
                        text = stringResource(Res.string.library_progress, inProgressPercent),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        // The card's state says it already.
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

/** The seal a book or series got when it was finished, for the upper right corner of its cover. */
@Composable
internal fun FinishedSeal(seed: Int, modifier: Modifier = Modifier) {
    val finished = stringResource(Res.string.library_filter_finished)
    SealStamp(
        columns = FINISHED_SEAL,
        round = true,
        seed = seed,
        fresh = false,
        paper = SEAL_PAPER,
        modifier = modifier
            .padding(5.dp)
            .size(28.dp)
            .clearAndSetSemantics { contentDescription = finished },
    )
}

/** For the line under a title: in some colour themes [androidx.compose.material3.ColorScheme.onSurfaceVariant] is nearly the title's colour. */
@Composable
internal fun quietText(): Color = MaterialTheme.colorScheme.onSurfaceVariant.let { if (LocalEInk.current) it else it.copy(alpha = 0.72f) }

/**
 * How far a book or series is read: a slim line at the foot of its cover, on a shadow that rises from the edge so that it
 * shows on light and dark pictures alike. E-ink has no half tones for that: a plain bar with an outline.
 */
@Composable
internal fun CoverProgress(progress: Float, modifier: Modifier = Modifier) {
    val done = progress.coerceIn(0.06f, 1f)
    if (LocalEInk.current) {
        Box(
            modifier
                .padding(start = 7.dp, end = 7.dp, bottom = 4.dp)
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ) { Box(Modifier.fillMaxWidth(done).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary)) }
        return
    }
    val accent = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
    ) {
        Box(
            Modifier
                .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.35f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(done)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(accent, lerp(accent, Color.White, 0.35f)))),
            )
        }
    }
}

@Composable
internal fun Cover(book: LibraryBook, corner: Dp = 10.dp, elevation: Dp = 0.dp) = Cover(book.title, book.cover, corner, elevation)

@Composable
internal fun Cover(title: String, file: File?, corner: Dp = 10.dp, elevation: Dp = 0.dp) {
    val shape = RoundedCornerShape(corner)
    val eInk = LocalEInk.current
    val modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(COVER_ASPECT_RATIO)
        .then(if (!eInk && elevation > 0.dp) Modifier.shadow(elevation, shape) else Modifier)
        .clip(shape)
        .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier)
    val cover by rememberCover(file)
    val bitmap = cover?.picture
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else if (cover == null) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    } else {
        // Books without a cover get a stitched binding with their title on a slip.
        PlaceholderCover(title, modifier)
    }
}

/** Where a cover's level stands: clear of [CoverProgress], whether there is one or not. */
internal val COVER_LEVEL_BOTTOM = 14.dp

internal const val COVER_ASPECT_RATIO = 2f / 3f

/** 了: read to the end. */
private val FINISHED_SEAL = listOf("了")

/** What marks a selected cover, over all of it. */
@Composable
internal fun BoxScope.SelectedCover() {
    // A tint and an outline over the whole cover (crisp border only on E-ink), and a check in its middle.
    val eInk = LocalEInk.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .matchParentSize()
            .then(
                if (eInk) {
                    Modifier
                        .border(3.dp, MaterialTheme.colorScheme.primary, shape)
                        .padding(3.dp)
                        .border(1.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(7.dp))
                } else {
                    Modifier
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), shape)
                        .border(3.dp, MaterialTheme.colorScheme.primary, shape)
                },
            ),
    )
    Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .align(Alignment.Center)
            .size(40.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape),
    )
}
