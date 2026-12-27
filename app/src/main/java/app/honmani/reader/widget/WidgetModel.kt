package app.honmani.reader.widget

import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.stats.GoalProgress
import kotlin.math.roundToInt

/** The book the widget offers to continue: the one opened last, as the library's "Continue reading". */
data class WidgetBook(val id: Long, val title: String, val percent: Int, val coverPath: String?)

/** Today against the daily reading goal; null in [WidgetModel] while the goal is off. */
data class WidgetGoal(val minutesToday: Int, val goalMinutes: Int, val met: Boolean, val fraction: Float)

/** What the home-screen widget shows. */
data class WidgetModel(val book: WidgetBook?, val due: Int, val goal: WidgetGoal?, val minutesToday: Int = 0) {
    companion object {
        /**
         * Puts the widget's content together from the library, the cards due today (within the
         * daily limit, as the Words tab's badge) and the goal; [coverPath] finds a book's cover file.
         */
        fun assemble(
            books: List<BookEntity>,
            coverPath: (BookEntity) -> String?,
            due: Int,
            goal: GoalProgress?,
            secondsToday: Long = 0,
        ): WidgetModel {
            val last = books.filter { !it.hidden && it.lastOpenedAt != null }.maxByOrNull { it.lastOpenedAt!! }
            return WidgetModel(
                book = last?.let {
                    WidgetBook(it.id, it.title, (it.progress.coerceIn(0f, 1f) * 100).roundToInt(), coverPath(it))
                },
                due = due.coerceAtLeast(0),
                goal = goal?.let {
                    WidgetGoal(
                        minutesToday = (it.secondsToday / 60).toInt(),
                        goalMinutes = it.goalMinutes,
                        met = it.met,
                        fraction = it.fraction,
                    )
                },
                minutesToday = (secondsToday / 60).toInt(),
            )
        }
    }
}

/** Whether the hourly refresh should be scheduled: only while the switch is on and a widget is placed. */
object HourlyRefreshRule {
    fun shouldSchedule(switchOn: Boolean, widgetCount: Int): Boolean = switchOn && widgetCount > 0
}
