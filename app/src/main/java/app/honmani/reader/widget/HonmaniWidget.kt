package app.honmani.reader.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.HonmaniActivity
import app.honmani.reader.R
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.stats.GoalProgress
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.ui.search.SearchRequests
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The home-screen widget: continue reading (cover, title, % read), cards due today and today's
 * reading goal. Small: the book and the due count; large: all three, with the cover. Everything
 * comes from this phone's database; nothing goes over the network.
 */
class HonmaniWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, TALL, TALLER, WIDER, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // A running session (about 45 s) is only recomposed by later updates, never started
        // again: it reloads on each [update], so a refresh shows the new figures.
        val loadedAt = updates.value
        val first = loadShown(context)
        provideContent {
            val shown by remember {
                updates.dropWhile { it == loadedAt }.map { loadShown(context) }
            }.collectAsState(first)
            GlanceTheme { Content(shown.first, shown.second) }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)

        /** Two columns wide on a phone, two rows high: no room for the cover, but for the bar and a tile. */
        val TALL = DpSize(110.dp, 150.dp)

        /** The same with a little more height: today's goal or reading time (up to 26 dp) fits in between, the rest being about 128 dp. */
        val TALLER = DpSize(110.dp, 158.dp)

        // A 3x2 widget is about 250x180 dp on common launchers (less on some): the large layout
        // fits from 2 rows, the small one stays for 1-row and narrow widgets.
        // Height: padding 16 + book 72 (cover, or three text lines) + 6 + one row of due and goal
        // side by side, each a 48 dp tap target = 142 dp, so it shows from 150 dp: a 2-row
        // widget on the OnePlus launcher is a little over 150 dp tall. Stacked 48 dp rows would
        // not fit there.
        val LARGE = DpSize(180.dp, 150.dp)

        /** Two columns on most phones: wide enough for the review tile's number and label in one line. */
        val WIDER = DpSize(132.dp, 158.dp)

        /** Bumped by [update]: a running session reloads its figures on each change. */
        internal val updates = MutableStateFlow(0L)

        /** Reloads every placed widget, including a session that is still running. */
        suspend fun update(context: Context) {
            updates.update { it + 1 }
            HonmaniWidget().updateAll(context)
            WordWidget().updateAll(context)
        }

        private suspend fun loadShown(context: Context): Pair<WidgetModel, Bitmap?> = withContext(Dispatchers.IO) {
            val model = load(context)
            model to model.book?.coverPath?.let(::thumbnail)
        }

        /**
         * Brings every placed widget up to date (nothing to do when none is placed): after
         * reading, a review session, a goal change, when the app goes to the background and every
         * hour if the reader chose that.
         */
        fun refresh(context: Context) {
            val app = context.applicationContext as HonmaniApplication
            app.container.applicationScope.launch {
                try {
                    val placed = GlanceAppWidgetManager(app)
                    if (listOf(HonmaniWidget::class.java, WordWidget::class.java).any { placed.getGlanceIds(it).isNotEmpty() }) {
                        update(app)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The widget keeps its last figures until the next refresh; the app goes on.
                    logWarning(TAG, "Widget refresh failed", e)
                }
            }
        }

        internal suspend fun load(context: Context): WidgetModel {
            val container = (context.applicationContext as HonmaniApplication).container
            val books = container.bookDao.observeAll().first()
            // The number the review screen opens with ("17 left"): due cards and today's new ones.
            val due = container.reviewRepository.sessionSize(
                container.reviewSettings.reviewsPerDay.value,
                container.reviewSettings.newPerDay.value,
                withNew = container.reviewScope.value != ReviewScope.DueOnly,
            )
            // Only today's sum: the widget shows no streak, so no need to load all history.
            val secondsToday = container.readingDao.secondsOn(container.dayClock.today().toString())
            val goal = container.readingGoalSettings.goalMinutes.first()?.let { minutes ->
                GoalProgress(minutes.coerceAtLeast(1), secondsToday, streak = 0)
            }
            return WidgetModel.assemble(books, { container.bookImporter.coverFile(it)?.path }, due, goal, secondsToday)
        }

        /** The cover cut down to thumbnail size: a widget's bitmaps travel to the launcher in one parcel. */
        private fun thumbnail(path: String): Bitmap? {
            val file = File(path)
            if (!file.isFile) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outHeight / (sample * 2) >= THUMBNAIL_HEIGHT) sample *= 2
            return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }

        private const val THUMBNAIL_HEIGHT = 240
        internal const val TAG = "Honmani.widget"
    }
}

/** A tap on the goal: the widget refreshes. */
class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        HonmaniWidget.update(context)
    }
}

@Composable
private fun Content(model: WidgetModel, cover: Bitmap?) {
    val context = LocalContext.current
    val large = LocalSize.current.width >= HonmaniWidget.LARGE.width && LocalSize.current.height >= HonmaniWidget.LARGE.height
    val openApp = actionStartActivity(Intent(context, HonmaniActivity::class.java))
    Column(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp).clickable(openApp),
    ) {
        val tall = LocalSize.current.height >= HonmaniWidget.TALL.height
        BookPart(model.book, if (large) cover else null, roomy = tall)
        if (large) {
            Spacer(GlanceModifier.height(6.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                DuePart(model.due, GlanceModifier.defaultWeight(), maxLines = 2, tile = true)
                Spacer(GlanceModifier.width(8.dp))
                GoalPart(model.goal, model.minutesToday, GlanceModifier.defaultWeight())
            }
        } else if (tall) {
            Spacer(GlanceModifier.defaultWeight())
            if (LocalSize.current.height >= HonmaniWidget.TALLER.height) {
                if (model.goal != null) {
                    GoalFigures(model.goal, GlanceTheme.colors.onSurfaceVariant, GlanceTheme.colors.surfaceVariant)
                } else {
                    Text(readToday(context, model.minutesToday), style = bodyStyle(), maxLines = 1)
                }
                Spacer(GlanceModifier.defaultWeight())
            }
            DuePart(model.due, GlanceModifier.fillMaxWidth(), maxLines = 2, tile = true)
            Spacer(GlanceModifier.height(4.dp))
        } else {
            DuePart(model.due, GlanceModifier.fillMaxWidth(), maxLines = 1)
        }
    }
}

@Composable
private fun BookPart(book: WidgetBook?, cover: Bitmap?, roomy: Boolean) {
    val context = LocalContext.current
    if (book == null) {
        Text(context.getString(R.string.widget_no_book), style = bodyStyle(), maxLines = 2)
        return
    }
    val open = actionStartActivity(
        Intent(context, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_OPEN_BOOK)
            .putExtra(SearchRequests.EXTRA_BOOK_ID, book.id),
    )
    Row(modifier = GlanceModifier.fillMaxWidth().clickable(open), verticalAlignment = Alignment.CenterVertically) {
        if (cover != null) {
            Image(
                provider = ImageProvider(cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier.size(48.dp, 72.dp).cornerRadius(4.dp),
            )
            Spacer(GlanceModifier.width(10.dp))
        }
        Column {
            Text(
                context.getString(R.string.widget_continue_reading),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp),
                maxLines = 1,
            )
            Text(
                book.title,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                maxLines = if (roomy) 2 else 1,
                modifier = GlanceModifier.padding(top = if (roomy) 2.dp else 0.dp),
            )
            if (!roomy) {
                Text(context.getString(R.string.widget_percent_read, book.percent), style = bodyStyle(), maxLines = 1)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp)) {
                    Box(modifier = GlanceModifier.defaultWeight()) {
                        LinearProgressIndicator(
                            progress = book.percent / 100f,
                            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                            color = GlanceTheme.colors.primary,
                            backgroundColor = GlanceTheme.colors.surfaceVariant,
                        )
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Text(context.getString(R.string.widget_percent, book.percent), style = bodyStyle(), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DuePart(due: Int, modifier: GlanceModifier, maxLines: Int, tile: Boolean = false) {
    val context = LocalContext.current
    val review = actionStartActivity(Intent(context, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_REVIEW))
    val text = if (due == 0) {
        context.getString(R.string.widget_no_cards_due)
    } else {
        context.resources.getQuantityString(R.plurals.widget_cards_due, due, due)
    }
    // At least 48 dp high: a tap target, the text centred in it.
    val shape = if (tile) modifier.tile(if (due > 0) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.secondaryContainer) else modifier
    Box(modifier = shape.height(TAP_HEIGHT).clickable(review).semantics { contentDescription = text }, contentAlignment = Alignment.CenterStart) {
        if (tile && due > 0) {
            // The number is what a glance is for.
            val number = @Composable { size: Int ->
                Text(
                    due.toString(),
                    style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = size.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
            val label = @Composable {
                Text(
                    context.getString(R.string.widget_to_review),
                    style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
            // Beside each other where both fit: below each other they fill the tile to its edges.
            val width = LocalSize.current.width
            if (width >= HonmaniWidget.WIDER.width && width < HonmaniWidget.LARGE.width && due < 100) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    number(22)
                    Spacer(GlanceModifier.width(6.dp))
                    label()
                }
            } else {
                Column {
                    number(17)
                    label()
                }
            }
            return@Box
        }
        Text(
            text,
            style = TextStyle(
                color = if (tile) GlanceTheme.colors.onSecondaryContainer else GlanceTheme.colors.onSurface,
                fontSize = if (tile) 13.sp else 14.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = maxLines,
        )
    }
}

@Composable
private fun GoalPart(goal: WidgetGoal?, minutesToday: Int, modifier: GlanceModifier) {
    val context = LocalContext.current
    // Without a goal the time read stands alone, and a tap opens Progress; with one it refreshes.
    val action = if (goal == null) {
        actionStartActivity(Intent(context, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_PROGRESS))
    } else {
        actionRunCallback<RefreshWidgetAction>()
    }
    Column(
        modifier = modifier.tile(GlanceTheme.colors.secondaryContainer).height(TAP_HEIGHT).clickable(action),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (goal == null) {
            Text(readToday(context, minutesToday), style = tileStyle(), maxLines = 2)
            return@Column
        }
        GoalFigures(goal, GlanceTheme.colors.onSecondaryContainer, GlanceTheme.colors.widgetBackground)
    }
}

@Composable
private fun GoalFigures(goal: WidgetGoal, text: ColorProvider, track: ColorProvider) {
    val context = LocalContext.current
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            if (goal.met) {
                context.getString(R.string.widget_goal_met, goal.minutesToday)
            } else {
                context.getString(R.string.widget_goal_progress, goal.minutesToday, goal.goalMinutes)
            },
            style = TextStyle(color = text, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 2,
        )
        Spacer(GlanceModifier.height(4.dp))
        LinearProgressIndicator(
            progress = goal.fraction,
            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
            color = GlanceTheme.colors.primary,
            backgroundColor = track,
        )
    }
}

private fun readToday(context: Context, minutes: Int): String =
    if (minutes > 0) context.getString(R.string.widget_read_today, minutes) else context.getString(R.string.widget_nothing_today)

/** The height of the due and goal rows: Android's minimum tap target. */
private val TAP_HEIGHT = 48.dp

@Composable
private fun tileStyle() = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 13.sp, fontWeight = FontWeight.Medium)

/** A soft tile in the widget: due cards and the goal each have one. */
private fun GlanceModifier.tile(color: ColorProvider) = background(color).cornerRadius(12.dp).padding(horizontal = 10.dp)

@Composable
private fun bodyStyle() = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)
