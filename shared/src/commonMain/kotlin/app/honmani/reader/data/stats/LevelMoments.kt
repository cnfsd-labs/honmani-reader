package app.honmani.reader.data.stats

/** A level the reader just reached, to announce once; [newTitle] when it also begins a new title. */
data class LevelMoment(val level: Int, val newTitle: Boolean)

/** What to do about the reading level: [remember] it silently, and/or [announce] a level-up. */
data class LevelDecision(val remember: Int? = null, val announce: LevelMoment? = null)

object LevelTitleBands {
    /** The last level that has a title of its own; every level from here on is a Honmani Legend. */
    const val LAST = 100

    /** The level [level]'s title begins at: 1, 5, 10, ... 100. */
    fun startOf(level: Int): Int = if (level < 5) 1 else minOf(level / 5 * 5, LAST)

    fun indexOf(level: Int): Int = if (level < 5) 0 else minOf(level / 5, LAST / 5)

    /** The level at which the next title comes, or null once the last one is reached. */
    fun nextStart(level: Int): Int? = if (level < 5) 5 else (startOf(level) + 5).takeIf { startOf(level) < LAST }
}

object LevelMoments {
    /**
     * [celebrated] is the last level announced (null before the first run, or on a fresh restore:
     * that level is taken as already known, so an upgrade or a restore announces nothing).
     * Several levels at once make one announcement for the current level.
     */
    fun decide(celebrated: Int?, current: Int): LevelDecision = when {
        celebrated == null -> LevelDecision(remember = current)
        current <= celebrated -> LevelDecision()
        else -> LevelDecision(announce = LevelMoment(current, newTitle = LevelTitleBands.startOf(current) > celebrated))
    }
}
