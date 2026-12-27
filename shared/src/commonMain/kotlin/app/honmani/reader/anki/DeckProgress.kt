package app.honmani.reader.anki

/** How well Anki says a word is remembered: its interval as [stability] in days, and its next review in [dueInDays] (0 = now). */
data class AnkiProgress(val stability: Double, val dueInDays: Int)

/** The notes of a deck by how far the reader got: [known] by Honmani's own line, still [learning]; every other note was not studied yet. */
data class DeckProgress(val known: Set<Long>, val learning: Map<Long, AnkiProgress>)

/**
 * Reads how far the reader got with a deck. Neither AnkiDroid nor AnkiConnect hands out the
 * schedule of many cards quickly, but both take Anki's search, so the notes are asked for in
 * ranges of the interval and of the due day: a few searches however large the deck is.
 */
internal object DeckProgressReader {
    /** The first day of each range of intervals; the last range ends at the known line. */
    private val INTERVALS = listOf(1, 2, 3, 4, 6, 9, 14, 21, 30, 45, 60, 90, 120, 180, 270)

    /** Due days asked for one by one; later ones follow from the interval. */
    private const val DUE_DAYS = 7

    /** A suspended card is not to be reviewed anywhere; another card of its note still counts. */
    private const val ACTIVE = "-is:suspended"

    /** Null if Anki does not answer such searches. A note counts with its best card, and is due with its first. */
    fun read(anki: AnkiApi, deck: String, knownAfterDays: Int): DeckProgress? {
        val known = anki.deckNoteIds(deck, "prop:ivl>=$knownAfterDays") ?: return null
        val stability = HashMap<Long, Double>()
        val starts = INTERVALS.filter { it < knownAfterDays }
        for (i in starts.indices.reversed()) {
            val end = starts.getOrElse(i + 1) { knownAfterDays }
            val ids = anki.deckNoteIds(deck, "prop:ivl>=${starts[i]} prop:ivl<$end $ACTIVE") ?: return null
            for (id in ids) if (id !in known) stability.putIfAbsent(id, (starts[i] + end - 1) / 2.0)
        }
        for (id in anki.deckNoteIds(deck, "is:learn $ACTIVE") ?: return null) if (id !in known) stability.putIfAbsent(id, 1.0)
        val due = HashMap<Long, Int>()
        if (stability.isNotEmpty()) {
            for (day in 0..DUE_DAYS) {
                val ids = anki.deckNoteIds(deck, (if (day == 0) "prop:due<=0" else "prop:due=$day") + " $ACTIVE") ?: return null
                for (id in ids) due.putIfAbsent(id, day)
            }
        }
        return DeckProgress(
            known,
            stability.mapValues { (id, days) ->
                AnkiProgress(days, due[id] ?: if (days <= 1.0) 0 else maxOf(days.toInt(), DUE_DAYS + 1))
            },
        )
    }
}
