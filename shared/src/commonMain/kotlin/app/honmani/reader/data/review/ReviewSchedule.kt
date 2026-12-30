package app.honmani.reader.data.review

import java.util.Locale
import kotlin.math.ln

/**
 * What the review intervals are worked out from: the share of words to remember, FSRS's parameters (its own, or those Anki
 * fitted to the reader) and the longest gap between two reviews. A change counts from each card's next answer; when a word retires, at once.
 */
class ReviewSchedule(
    val retention: Double = Fsrs.DESIRED_RETENTION,
    val weights: DoubleArray = Fsrs.DEFAULT_WEIGHTS,
    val longestDays: Int = Fsrs.MAX_INTERVAL_DAYS,
    /** A word remembered for so many days is not asked any more. */
    val retireAfter: Double = ReviewRules.RETIRE_AFTER_DAYS.toDouble(),
) {
    fun retires(card: ReviewCardEntity): Boolean = card.stability >= retireAfter

    fun interval(stability: Double): Int = Fsrs.interval(stability, retention, weights).coerceAtMost(longestDays)

    companion object {
        val STANDARD = ReviewSchedule()
    }
}

/** FSRS parameters as Anki shows and stores them: 21 numbers, or the 19 and 17 of its versions 5 and 4.5. */
object FsrsParameters {
    /** The least and most each may be, as Anki's own optimizer keeps them (`fsrs-rs`, `parameter_clipper.rs`). */
    private val RANGES = listOf(
        0.001 to 100.0, 0.001 to 100.0, 0.001 to 100.0, 0.001 to 100.0, 1.0 to 10.0, 0.001 to 4.0, 0.001 to 4.0, 0.001 to 0.75, 0.0 to 4.5, 0.0 to 0.8, 0.001 to 3.5,
        0.001 to 5.0, 0.001 to 0.25, 0.001 to 0.9, 0.0 to 4.0, 0.0 to 1.0, 1.0 to 6.0, 0.0 to 2.0, 0.0 to 2.0, 0.0 to 0.8, 0.1 to 0.8,
    )

    /** The forgetting curve before FSRS-6 had one fixed shape. */
    private const val OLD_DECAY = 0.5

    /** The numbers in [text] in any notation Anki or a person writes ("0.21, 1.17, …"); null if they are not FSRS parameters. */
    fun parse(text: String): DoubleArray? {
        val parts = text.trim().trim('[', ']').split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
        val numbers = parts.map { it.toDoubleOrNull() ?: return null }
        return of(numbers)
    }

    /** [numbers] as today's 21, older sets carried over as Anki does it (`check_and_fill_parameters`). */
    fun of(numbers: List<Double>): DoubleArray? {
        if (numbers.any { !it.isFinite() }) return null
        val filled = when (numbers.size) {
            21 -> numbers
            19 -> numbers + listOf(0.0, OLD_DECAY)
            17 -> numbers.toMutableList().also {
                it[4] = numbers[5] * 2 + numbers[4]
                it[5] = ln(numbers[5].coerceAtLeast(0.0) * 3 + 1) / 3
                it[6] = numbers[6] + 0.5
            } + listOf(0.0, 0.0, 0.0, OLD_DECAY)
            else -> return null
        }
        return DoubleArray(filled.size) { filled[it].coerceIn(RANGES[it].first, RANGES[it].second) }
    }

    fun text(weights: DoubleArray): String = weights.joinToString(", ") { String.format(Locale.ROOT, "%.4f", it).trimEnd('0').trimEnd('.') }
}
