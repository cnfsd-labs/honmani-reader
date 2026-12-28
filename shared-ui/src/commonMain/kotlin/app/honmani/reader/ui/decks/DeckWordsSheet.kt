package app.honmani.reader.ui.decks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.decks.DeckCard
import app.honmani.reader.data.decks.StudyDeck
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.lookup.Romaji
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.deck_word_known
import app.honmani.reader.sharedui.resources.deck_word_learning
import app.honmani.reader.sharedui.resources.deck_words_hint
import app.honmani.reader.sharedui.resources.deck_words_know
import app.honmani.reader.sharedui.resources.deck_words_none
import app.honmani.reader.sharedui.resources.deck_words_search
import app.honmani.reader.sharedui.resources.deck_words_search_clear
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.stringResource

/** The cards of a deck whose word, reading or meaning has [query] in it, those with it as a whole word first; all of them for a blank one. */
fun searchDeck(cards: List<DeckCard>, query: String): List<DeckCard> {
    val text = query.trim()
    if (text.isEmpty()) return cards
    val whole = Regex("(?<!\\p{L})" + Regex.escape(text) + "(?!\\p{L})", RegexOption.IGNORE_CASE)
    // "mizu" finds みず, as in the word list.
    val romaji = if (Romaji.isRomaji(text)) Romaji.loose(text).takeIf { it.length >= 2 } else null
    return cards.mapNotNull { card ->
        val sounds = romaji?.let { Romaji.loose(Romaji.fromKana(card.reading.ifEmpty { card.expression })) }
        when {
            card.expression == text || card.reading == text || sounds != null && sounds == romaji || whole.containsMatchIn(card.gloss) -> card to 0
            card.expression.contains(text) || card.reading.contains(text) || card.gloss.contains(text, ignoreCase = true) -> card to 1
            sounds != null && sounds.startsWith(romaji) -> card to 1
            else -> null
        }
    }.sortedBy { it.second }.map { it.first }
}

/** Every word of [deck] in its order, with a search; a tick tells Honmani that a word still to come is known. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeckWordsSheet(deck: StudyDeck, decks: ReviewDecks, onDismiss: () -> Unit) {
    val flow = remember(deck.id) { decks.words(deck) }
    val status = flow?.collectAsStateWithLifecycle(emptyMap())?.value.orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(deck.id, query) { searchDeck(deck.cards, query) }
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Text(
                deck.name,
                style = MaterialTheme.typography.titleLarge.ja(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
            )
            Text(
                stringResource(Res.string.deck_words_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.deck_words_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) {
                    null
                } else {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.deck_words_search_clear)) } }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LazyColumn(overscrollEffect = null, modifier = Modifier.weight(1f)) {
                if (shown.isEmpty()) item { Text(stringResource(Res.string.deck_words_none), modifier = Modifier.padding(24.dp)) }
                items(shown, key = { it.key }) { card -> DeckWordRow(card, status[card.key]) { decks.onKnow(deck, card) } }
            }
        }
    }
}

@Composable
private fun DeckWordRow(card: DeckCard, status: WordStatus?, onKnow: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(if (card.reading.isNotEmpty() && card.reading != card.expression) "${card.expression}  ${card.reading}" else card.expression, style = LocalTextStyle.current.ja())
        },
        supportingContent = { Text(card.gloss, style = LocalTextStyle.current.ja(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            when (status) {
                WordStatus.LEARNED -> Text(stringResource(Res.string.deck_word_known), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                WordStatus.LEARNING -> Text(stringResource(Res.string.deck_word_learning), style = MaterialTheme.typography.labelMedium)
                null -> {
                    val label = stringResource(Res.string.deck_words_know, card.expression)
                    Checkbox(checked = false, onCheckedChange = { onKnow() }, modifier = Modifier.semantics { contentDescription = label })
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    HorizontalDivider()
}
