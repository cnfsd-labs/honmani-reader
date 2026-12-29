package app.honmani.reader.ui.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.Sense
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A word's next meanings after the one a card shows ([gloss], the first of [senses]), as short lines.
 * Empty when [gloss] is something else: the reader's own wording or an Anki deck's stands alone. A deck's over the sentence
 * of a book ([beside]) is followed by the dictionary's first ones: the book may mean another.
 */
fun furtherMeanings(gloss: String, senses: List<Sense>, beside: Boolean = false): List<String> {
    val texts = senses.map { it.glosses.joinToString("; ") }
    if (beside) return texts.filter { it.isNotBlank() && !it.equals(gloss, ignoreCase = true) }.take(FURTHER_MEANINGS)
    if (gloss.isBlank() || texts.firstOrNull()?.take(WordRepository.MAX_GLOSS_LENGTH) != gloss) return emptyList()
    return texts.drop(1).filter { it.isNotBlank() }.take(FURTHER_MEANINGS)
}

/** [furtherMeanings] of the word on a card, looked up here while its front is read. */
@Composable
internal fun rememberFurtherMeanings(expression: String, reading: String, gloss: String, wanted: Boolean = true, beside: Boolean = false): List<String> {
    val container = LocalHonmaniContainer.current
    val found by produceState(emptyList<String>(), expression, reading, gloss, wanted, beside) {
        value = if (!wanted) emptyList() else withContext(Dispatchers.Default) {
            val group = LookupGroups.from(container.dictionaryLookup.lookup(expression))
                .firstOrNull { it.expression == expression && it.reading == reading }
            furtherMeanings(gloss, group?.sections?.firstOrNull()?.senses.orEmpty(), beside)
        }
    }
    return found
}

/** What the reader's first dictionary with the word says, sense by sense, to choose a card's meaning from; empty until found. */
@Composable
internal fun rememberSenses(expression: String, reading: String): List<String> {
    val container = LocalHonmaniContainer.current
    val found by produceState(emptyList<String>(), expression, reading) {
        value = withContext(Dispatchers.Default) {
            LookupGroups.from(container.dictionaryLookup.lookup(expression))
                .firstOrNull { it.expression == expression && it.reading == reading }
                ?.sections?.firstOrNull()?.senses.orEmpty()
                .map { it.glosses.joinToString("; ").take(WordRepository.MAX_GLOSS_LENGTH) }.filter { it.isNotBlank() }.distinct()
        }
    }
    return found
}

/** Another word that can stand where one was saved; [length]: how much of the sentence it covers. */
class OtherWord(val expression: String, val reading: String, val meaning: String, val length: Int)

/** The other words the dictionaries find in [sentence] where [expression] was looked up, best first; null until looked up. */
@Composable
internal fun rememberOtherWords(expression: String, reading: String, sentence: ReviewSentence): List<OtherWord>? {
    val container = LocalHonmaniContainer.current
    val found by produceState<List<OtherWord>?>(null, expression, reading, sentence) {
        value = withContext(Dispatchers.Default) {
            LookupGroups.from(container.dictionaryLookup.lookup(sentence.text.substring(sentence.start)))
                .filter { it.expression != expression || it.reading != reading }
                .map { group -> OtherWord(group.expression, group.reading, group.sections.firstOrNull()?.senses?.firstOrNull()?.glosses.orEmpty().joinToString("; "), group.source.length) }
                .take(OTHER_WORDS)
        }
    }
    return found
}

private const val OTHER_WORDS = 20
private const val FURTHER_MEANINGS = 2
