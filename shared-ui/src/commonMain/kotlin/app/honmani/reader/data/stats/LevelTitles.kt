package app.honmani.reader.data.stats

import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.level_title_1
import app.honmani.reader.sharedui.resources.level_title_10
import app.honmani.reader.sharedui.resources.level_title_100
import app.honmani.reader.sharedui.resources.level_title_15
import app.honmani.reader.sharedui.resources.level_title_20
import app.honmani.reader.sharedui.resources.level_title_25
import app.honmani.reader.sharedui.resources.level_title_30
import app.honmani.reader.sharedui.resources.level_title_35
import app.honmani.reader.sharedui.resources.level_title_40
import app.honmani.reader.sharedui.resources.level_title_45
import app.honmani.reader.sharedui.resources.level_title_5
import app.honmani.reader.sharedui.resources.level_title_50
import app.honmani.reader.sharedui.resources.level_title_55
import app.honmani.reader.sharedui.resources.level_title_60
import app.honmani.reader.sharedui.resources.level_title_65
import app.honmani.reader.sharedui.resources.level_title_70
import app.honmani.reader.sharedui.resources.level_title_75
import app.honmani.reader.sharedui.resources.level_title_80
import app.honmani.reader.sharedui.resources.level_title_85
import app.honmani.reader.sharedui.resources.level_title_90
import app.honmani.reader.sharedui.resources.level_title_95
import org.jetbrains.compose.resources.StringResource

/** A name for each five levels of [Progression]: only a title, nothing is locked by level. */
object LevelTitles {
    /** The last level that has a title of its own; every level from here on is a Honmani Legend. */
    const val LAST = LevelTitleBands.LAST

    private val TITLES = listOf(
        Res.string.level_title_1, Res.string.level_title_5, Res.string.level_title_10, Res.string.level_title_15,
        Res.string.level_title_20, Res.string.level_title_25, Res.string.level_title_30, Res.string.level_title_35,
        Res.string.level_title_40, Res.string.level_title_45, Res.string.level_title_50, Res.string.level_title_55,
        Res.string.level_title_60, Res.string.level_title_65, Res.string.level_title_70, Res.string.level_title_75,
        Res.string.level_title_80, Res.string.level_title_85, Res.string.level_title_90, Res.string.level_title_95,
        Res.string.level_title_100,
    )

    /** The level [level]'s title begins at: 1, 5, 10, ... 100. */
    fun startOf(level: Int): Int = LevelTitleBands.startOf(level)

    private fun indexOf(level: Int) = LevelTitleBands.indexOf(level)

    fun titleFor(level: Int): StringResource = TITLES[indexOf(level)]

    /** The level at which the next title comes, or null once the last one is reached. */
    fun nextStart(level: Int): Int? = LevelTitleBands.nextStart(level)

    /** The title that comes at [nextStart]; null once the last one is reached. */
    fun nextTitleFor(level: Int): StringResource? = nextStart(level)?.let(::titleFor)
}
