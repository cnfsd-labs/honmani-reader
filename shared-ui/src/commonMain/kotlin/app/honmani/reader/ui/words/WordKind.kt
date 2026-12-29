package app.honmani.reader.ui.words

import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.words_kind_due
import app.honmani.reader.sharedui.resources.words_kind_forgotten
import app.honmani.reader.sharedui.resources.words_kind_new
import app.honmani.reader.sharedui.resources.words_kind_paused
import app.honmani.reader.sharedui.resources.words_kind_starred
import org.jetbrains.compose.resources.StringResource

/** What the Words lists can be narrowed to, as Anki's browser does. */
enum class WordKind(val label: StringResource) {
    DUE(Res.string.words_kind_due),
    FORGOTTEN(Res.string.words_kind_forgotten),
    NEW(Res.string.words_kind_new),
    STARRED(Res.string.words_kind_starred),
    PAUSED(Res.string.words_kind_paused),
    ;

    fun has(word: WordEntity, card: ReviewCardEntity?, due: Boolean): Boolean = when (this) {
        DUE -> due
        FORGOTTEN -> card != null && card.lapses >= OFTEN
        NEW -> card == null || card.state == ReviewState.NEW
        STARRED -> word.starred
        PAUSED -> card?.state == ReviewState.SUSPENDED
    }

    companion object {
        /** Forgotten so many times is often. */
        const val OFTEN = 3
    }
}
