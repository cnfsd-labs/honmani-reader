package app.honmani.reader.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.ui.DifficultyBadge
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.pressScale
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    /** Whether books are being selected: a tap then selects instead of opening. */
    selecting: Boolean = false,
    selected: Boolean = false,
    /** Marked for a moment: the book "Show" took the reader to. */
    highlighted: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    val selectedState = stringResource(R.string.library_book_selected)
    val notSelectedState = stringResource(R.string.library_book_not_selected)
    val openingState = stringResource(R.string.library_opening)
    val inProgressPercent = if (book.progress > 0f && book.status != ReadingStatus.FINISHED) {
        (book.progress * 100).roundToInt().coerceIn(1, 99)
    } else {
        null
    }
    val progressState = inProgressPercent?.let { stringResource(R.string.library_progress, it) }
    Column(
        modifier = modifier
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = if (selecting) stringResource(R.string.library_select_toggle) else null,
                onClick = onOpen,
                onLongClickLabel = stringResource(if (selecting) R.string.library_select_toggle else R.string.library_selection_details),
                onLongClick = onLongPress,
            )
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
            // Inset progress pill + % badge at the bottom of the cover, clear of the 10 dp corner curves.
            if (inProgressPercent != null) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 7.dp, vertical = 7.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = if (eInk) 1f else 0.85f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                    ) {
                        Text(
                            text = "$inProgressPercent%",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                .clearAndSetSemantics {},
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (eInk) 1f else 0.85f))
                            .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier)
                            .padding(1.dp)
                            .clip(CircleShape)
                            .background(
                                if (eInk) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)
                                },
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(book.progress.coerceIn(0.08f, 1f))
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
            if (selected) {
                // A tint and an outline over the whole cover (crisp border only on E-ink), and a check in its middle.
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
            if (difficulty != null) {
                // The book's difficulty, small, in the corner the finished check doesn't use.
                DifficultyBadge(difficulty, modifier = Modifier.align(Alignment.TopStart).padding(4.dp))
            }
            if (book.status == ReadingStatus.FINISHED) {
                // A finished book carries a check on its cover, like the filter.
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.library_filter_finished),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
            if (opening) {
                MotionSpinner(modifier = Modifier.align(Alignment.Center))
            }
        }
        BookTitle(
            book.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            modifier = Modifier.padding(top = 6.dp),
        )
        book.author?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall.ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun Cover(book: LibraryBook, corner: Dp = 10.dp, elevation: Dp = 0.dp) {
    val shape = RoundedCornerShape(corner)
    val eInk = LocalEInk.current
    val modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(COVER_ASPECT_RATIO)
        .then(if (!eInk && elevation > 0.dp) Modifier.shadow(elevation, shape) else Modifier)
        .clip(shape)
        .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier)
    val image by produceState<ImageBitmap?>(CoverCache.get(book.cover), book.cover) {
        if (value == null) value = CoverCache.load(book.cover)
    }
    val bitmap = image
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        // Books without a cover get a stitched binding with their title on a slip.
        PlaceholderCover(book.title, modifier)
    }
}

private const val COVER_ASPECT_RATIO = 2f / 3f

/** Decoded covers, downsampled to grid size, kept while the process lives. */
internal object CoverCache {
    private const val TARGET_WIDTH_PX = 360
    private val cache = LruCache<String, ImageBitmap>(64)

    fun get(file: File?): ImageBitmap? = file?.let { cache.get(it.path) }

    suspend fun load(file: File?): ImageBitmap? {
        if (file == null) return null
        return withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0) return@withContext null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= TARGET_WIDTH_PX) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
        }?.also { cache.put(file.path, it) }
    }

    /** The cover's average colour (null without a cover), for a wash behind it. */
    suspend fun averageColor(file: File?): Color? {
        val bitmap = get(file) ?: load(file) ?: return null
        return withContext(Dispatchers.Default) {
            Color(Bitmap.createScaledBitmap(bitmap.asAndroidBitmap(), 1, 1, true).getPixel(0, 0))
        }
    }
}
