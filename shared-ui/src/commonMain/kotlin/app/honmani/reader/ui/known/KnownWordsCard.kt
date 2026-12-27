package app.honmani.reader.ui.known

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.known_card_details
import app.honmani.reader.sharedui.resources.known_card_open
import app.honmani.reader.sharedui.resources.known_card_text
import app.honmani.reader.sharedui.resources.known_title
import app.honmani.reader.sharedui.resources.words_card_hide
import app.honmani.reader.ui.theme.motionSpring
import org.jetbrains.compose.resources.stringResource

/** Below this many Known words, the Words screen offers [KnownWordsSheet]. */
private const val CARD_BELOW = 50

private const val PREFS = "known_words"
private const val KEY_CARD_DISMISSED = "card_dismissed"

/** The offer in the Words list for readers who have told Honmani little: gone for good once dismissed. */
@Composable
fun KnownWordsCard(onOpenDictionaries: (() -> Unit)? = null) {
    val container = LocalHonmaniContainer.current
    val preferences = remember { container.smallStore(PREFS) }
    var dismissed by remember { mutableStateOf(preferences.getBoolean(KEY_CARD_DISMISSED, false)) }
    val known by LocalHonmaniContainer.current.knownWords.batches.knownCount
        .collectAsState(initial = Int.MAX_VALUE)
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) KnownWordsSheet(onDismiss = { open = false }, onOpenDictionaries = onOpenDictionaries)
    // Shrinks away when closed (a jump without animations); Words ⋮ and Settings keep the sheet.
    AnimatedVisibility(
        visible = !dismissed && known < CARD_BELOW,
        enter = EnterTransition.None,
        exit = shrinkVertically(motionSpring()) + fadeOut(motionSpring()),
    ) {
        Row(modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.known_card_text), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(Res.string.known_card_details), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { open = true }) { Text(stringResource(Res.string.known_card_open)) }
            }
            IconButton(
                onClick = {
                    preferences.edit { putBoolean(KEY_CARD_DISMISSED, true) }
                    dismissed = true
                },
            ) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.words_card_hide)) }
        }
    }
}

/** Whether [KnownWordsCard] is there, as this screen opened. */
@Composable
internal fun rememberKnownCardShown(): Boolean {
    val container = LocalHonmaniContainer.current
    val closed = remember { container.smallStore(PREFS).getBoolean(KEY_CARD_DISMISSED, false) }
    val known by container.knownWords.batches.knownCount.collectAsState(initial = 0)
    return !closed && known < CARD_BELOW
}

/** The settings row that opens [KnownWordsSheet]. */
@Composable
fun KnownWordsSettingsRow(onOpenDictionaries: (() -> Unit)? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) KnownWordsSheet(onDismiss = { open = false }, onOpenDictionaries = onOpenDictionaries)
    ListItem(
        headlineContent = { Text(stringResource(Res.string.known_title)) },
        supportingContent = { Text(stringResource(Res.string.known_card_details)) },
        modifier = Modifier.clickable { open = true },
    )
}
