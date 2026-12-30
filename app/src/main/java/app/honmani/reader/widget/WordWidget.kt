package app.honmani.reader.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.HonmaniActivity
import app.honmani.reader.R
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** What the word widget shows: one of the reader's own words, first as a question, then with its answer. */
data class WidgetWord(val expression: String, val reading: String, val gloss: String, val sentence: String = "") {
    companion object {
        /** The words that take turns on a day: the ones looked up most and last. */
        const val WORDS = 40

        /**
         * The words of [day] (days since 1970), one after another with each tap. [learning] comes with the most wanted
         * first; the day shuffles them, so each day begins with another one.
         * What a hidden book says ([fromHiddenBook]) stays off the home screen.
         */
        suspend fun ofDay(learning: List<WordEntity>, day: Long, fromHiddenBook: suspend (WordEntity) -> Boolean = { false }): List<WidgetWord> =
            learning.filter { it.gloss.isNotBlank() }
                .take(WORDS)
                .shuffled(Random(day))
                .map {
                    WidgetWord(
                        it.expression,
                        it.reading.takeIf { reading -> reading != it.expression }.orEmpty(),
                        it.gloss,
                        if (fromHiddenBook(it)) "" else around(it.lastSentence, it.lastSurfaceStart, it.lastSurfaceEnd),
                    )
                }

        /** Of a book that is hidden, or no longer here to say whether it was: only [shown] books, manga and other apps give a sentence. */
        internal fun isPrivate(lookup: WordLookupEntity?, shown: Set<Long>): Boolean =
            lookup == null || lookup.bookId?.let { it !in shown } ?: false

        /** The words around [start] until [end] of [sentence], as much as fits a widget. */
        internal fun around(sentence: String, start: Int, end: Int): String {
            // A sentence that is hardly more than the word says nothing.
            if (start !in 0..end || end > sentence.length || sentence.length < end - start + 3) return ""
            if (sentence.length <= SENTENCE) return sentence
            val from = (start - (SENTENCE - (end - start)) / 2).coerceIn(0, maxOf(0, sentence.length - SENTENCE))
            val to = minOf(sentence.length, maxOf(from + SENTENCE, end))
            return (if (from > 0) "…" else "") + sentence.substring(from, to) + (if (to < sentence.length) "…" else "")
        }

        private const val SENTENCE = 24
    }
}

/**
 * A second home-screen widget: a word the reader is learning. A tap shows how it is read and what it means, the next
 * tap brings another word. It asks nothing and counts nothing: the review keeps its own schedule.
 */
class WordWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // As in [HonmaniWidget]: a session still running reloads.
        val loadedAt = HonmaniWidget.updates.value
        val first = load(context)
        provideContent {
            val (day, words) = remember { HonmaniWidget.updates.dropWhile { it == loadedAt }.map { load(context) } }.collectAsState(first).value
            val state = currentState<Preferences>()
            val today = state[DAY] == day
            val word = words.takeIf { it.isNotEmpty() }?.let { it[(if (today) state[STEP] ?: 0 else 0) % it.size] }
            GlanceTheme { WordContent(word, open = today && state[OPEN] == true, day) }
        }
    }

    /** Today and its words. */
    private suspend fun load(context: Context): Pair<Long, List<WidgetWord>> {
        val container = (context.applicationContext as HonmaniApplication).container
        val day = container.dayClock.today().toEpochDay()
        return day to withContext(Dispatchers.IO) {
            val shown = container.bookDao.observeAll().first().filterNot { it.hidden }.mapTo(HashSet()) { it.id }
            WidgetWord.ofDay(container.wordRepository.learning.first(), day) { WidgetWord.isPrivate(container.wordRepository.lastLookup(it.id), shown) }
        }
    }

    companion object {
        internal val DAY = longPreferencesKey("day")
        internal val STEP = intPreferencesKey("step")
        internal val OPEN = booleanPreferencesKey("open")

        /** The day whose word a tap is on: yesterday's stands there until the widget is drawn anew. */
        internal val SHOWN_DAY = ActionParameters.Key<Long>("shown_day")

        /** What a tap on the word of [shown] does on [day]: the answer first, then the next word; today's first word if it was yesterday's. */
        internal fun MutablePreferences.tapped(day: Long, shown: Long = day) {
            if (shown != day) {
                this[DAY] = day
                this[STEP] = 0
                this[OPEN] = false
                return
            }
            val today = this[DAY] == day
            val step = if (today) this[STEP] ?: 0 else 0
            val open = today && this[OPEN] == true
            this[DAY] = day
            this[STEP] = if (open) step + 1 else step
            this[OPEN] = !open
        }
    }
}

class WordWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WordWidget()
}

/** A tap on the word: its answer, or the next word. */
class TurnWordAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val day = (context.applicationContext as HonmaniApplication).container.dayClock.today().toEpochDay()
        val shown = parameters[WordWidget.SHOWN_DAY] ?: day
        updateAppWidgetState(context, glanceId) { state -> with(WordWidget) { state.tapped(day, shown) } }
        if (shown != day) HonmaniWidget.updates.update { it + 1 }
        WordWidget().update(context, glanceId)
    }
}

@Composable
private fun WordContent(word: WidgetWord?, open: Boolean, day: Long) {
    val context = LocalContext.current
    val tap = if (word == null) actionStartActivity(Intent(context, HonmaniActivity::class.java)) else actionRunCallback<TurnWordAction>(actionParametersOf(WordWidget.SHOWN_DAY to day))
    // One row of the home screen is about 60 dp high: the answer takes the word's place.
    val low = LocalSize.current.height < LOW
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp).clickable(tap),
    ) {
        if (word == null) {
            Text(context.getString(R.string.word_widget_none), style = small(), maxLines = 3)
            return@Column
        }
        if (open && word.reading.isNotEmpty()) {
            Text(word.reading, style = small().copy(color = GlanceTheme.colors.primary), maxLines = 1)
        }
        if (!(open && low)) {
            Text(
                word.expression,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    // Long words smaller, so they stay on one line.
                    fontSize = if (low) 20.sp else if (word.expression.length <= 4) 34.sp else if (word.expression.length <= 7) 24.sp else 18.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
        if (!open && word.sentence.isNotEmpty() && LocalSize.current.height >= ROOMY) {
            // Where it was met: enough to try and remember.
            Text(word.sentence, style = small(), maxLines = 3, modifier = GlanceModifier.padding(top = 4.dp, bottom = 8.dp))
            Text(context.getString(R.string.word_widget_ask), style = small().copy(fontSize = 11.sp), maxLines = 1)
            return@Column
        }
        Text(if (open) word.gloss else context.getString(R.string.word_widget_ask), style = small(), maxLines = if (low) 1 else 2)
        if (open && LocalSize.current.height >= ROOMY) {
            Text(context.getString(R.string.word_widget_next), style = small().copy(fontSize = 11.sp), maxLines = 1, modifier = GlanceModifier.padding(top = 8.dp))
        }
    }
}

private val LOW = 90.dp
private val ROOMY = 150.dp

@Composable
private fun small() = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
