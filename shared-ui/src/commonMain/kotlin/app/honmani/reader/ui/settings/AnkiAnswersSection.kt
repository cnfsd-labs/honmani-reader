package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.anki_answers_add_again
import app.honmani.reader.sharedui.resources.anki_answers_came
import app.honmani.reader.sharedui.resources.anki_answers_last
import app.honmani.reader.sharedui.resources.anki_answers_no_deck
import app.honmani.reader.ui.anki.rememberAnkiAccess
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The switch for sharing answers with AnkiDroid, and below it what it did or what it still lacks. */
@Composable
internal fun AnkiAnswersSection() {
    val container = LocalHonmaniContainer.current
    if (container.ankiAnswers == null) return
    val settings = container.ankiAnswerSettings
    val on by settings.on.collectAsStateWithLifecycle()
    val sent by settings.lastCount.collectAsStateWithLifecycle()
    val came by settings.lastCame.collectAsStateWithLifecycle()
    val decks by container.deckStore.decks.collectAsStateWithLifecycle(null)
    val anki = rememberAnkiAccess()
    Column {
        SettingsSwitchRow(
            SettingsEntry.ANKI_ANSWERS,
            checked = on,
            onCheckedChange = { if (it) anki.whenReady {
                    settings.setOn(true)
                    container.fetchAnkiAnswers()
                } else settings.setOn(false) },
        )
        val status = decks?.takeIf { on }?.let { added ->
            // Decks added before their notes' numbers were kept.
            val old = added.filter { deck -> deck.cards.none { it.ankiNote != null } }
            when {
                added.isEmpty() -> stringResource(Res.string.anki_answers_no_deck)
                old.isNotEmpty() -> stringResource(Res.string.anki_answers_add_again, old.joinToString { it.name })
                else -> listOfNotNull(
                    if (sent > 0) pluralStringResource(Res.plurals.anki_answers_last, sent, sent) else null,
                    if (came > 0) pluralStringResource(Res.plurals.anki_answers_came, came, came) else null,
                ).joinToString("\n").ifEmpty { null }
            }
        }
        if (status != null) {
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
}
