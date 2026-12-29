package app.honmani.reader.ui

import androidx.compose.runtime.Composable
import app.honmani.reader.data.difficulty.DifficultyBand
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.difficulty_band
import app.honmani.reader.sharedui.resources.difficulty_beyond_n1
import app.honmani.reader.sharedui.resources.difficulty_jlpt
import app.honmani.reader.sharedui.resources.difficulty_jlpt_beyond
import app.honmani.reader.sharedui.resources.difficulty_n1
import app.honmani.reader.sharedui.resources.difficulty_n2
import app.honmani.reader.sharedui.resources.difficulty_n3
import app.honmani.reader.sharedui.resources.difficulty_n4
import app.honmani.reader.sharedui.resources.difficulty_n5
import app.honmani.reader.sharedui.resources.difficulty_short
import app.honmani.reader.sharedui.resources.difficulty_short_beyond
import org.jetbrains.compose.resources.stringResource

/** "Upper intermediate · ≈ JLPT N2", for a score on the 1–100 difficulty scale (books and skill). */
@Composable
fun difficultyBand(score: Int): String {
    val band = DifficultyBand.of(score)
    val name = stringResource(
        when (band) {
            DifficultyBand.N5 -> Res.string.difficulty_n5
            DifficultyBand.N4 -> Res.string.difficulty_n4
            DifficultyBand.N3 -> Res.string.difficulty_n3
            DifficultyBand.N2 -> Res.string.difficulty_n2
            DifficultyBand.N1 -> Res.string.difficulty_n1
            DifficultyBand.BEYOND_N1 -> Res.string.difficulty_beyond_n1
        },
    )
    return stringResource(Res.string.difficulty_band, name, difficultyLevel(score))
}

/** "≈ N2", for the same score, where there is little room. */
@Composable
fun difficultyShort(score: Int): String {
    val band = DifficultyBand.of(score)
    return if (band == DifficultyBand.BEYOND_N1) stringResource(Res.string.difficulty_short_beyond) else stringResource(Res.string.difficulty_short, band.name)
}

/** "≈ JLPT N2", for the same score. */
@Composable
fun difficultyLevel(score: Int): String {
    val band = DifficultyBand.of(score)
    return if (band == DifficultyBand.BEYOND_N1) {
        stringResource(Res.string.difficulty_jlpt_beyond)
    } else {
        stringResource(Res.string.difficulty_jlpt, band.name)
    }
}
