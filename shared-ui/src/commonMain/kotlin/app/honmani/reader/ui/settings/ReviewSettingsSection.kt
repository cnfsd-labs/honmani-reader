package app.honmani.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.review.FsrsParameters
import app.honmani.reader.data.review.ReviewLimit
import app.honmani.reader.data.settings.NewOrder
import app.honmani.reader.data.settings.ReminderSettings
import app.honmani.reader.data.settings.ReviewAutoPlay
import app.honmani.reader.data.settings.ReviewAutoPlayContent
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.hourText
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_collapse
import app.honmani.reader.sharedui.resources.action_expand
import app.honmani.reader.sharedui.resources.action_ok
import app.honmani.reader.sharedui.resources.review_reminder_off
import app.honmani.reader.sharedui.resources.review_settings_advanced
import app.honmani.reader.sharedui.resources.review_settings_advanced_details
import app.honmani.reader.sharedui.resources.review_settings_auto_play_both
import app.honmani.reader.sharedui.resources.review_settings_auto_play_content
import app.honmani.reader.sharedui.resources.review_settings_auto_play_details
import app.honmani.reader.sharedui.resources.review_settings_auto_play_off
import app.honmani.reader.sharedui.resources.review_settings_auto_play_reveal
import app.honmani.reader.sharedui.resources.review_settings_auto_play_sentence
import app.honmani.reader.sharedui.resources.review_settings_auto_play_show
import app.honmani.reader.sharedui.resources.review_settings_auto_play_word
import app.honmani.reader.sharedui.resources.review_settings_days
import app.honmani.reader.sharedui.resources.review_settings_front_sentence
import app.honmani.reader.sharedui.resources.review_settings_front_word
import app.honmani.reader.sharedui.resources.review_settings_heading_answers
import app.honmani.reader.sharedui.resources.review_settings_heading_card
import app.honmani.reader.sharedui.resources.review_settings_heading_day
import app.honmani.reader.sharedui.resources.review_settings_heading_sound
import app.honmani.reader.sharedui.resources.review_settings_new_order_decks
import app.honmani.reader.sharedui.resources.review_settings_new_order_own
import app.honmani.reader.sharedui.resources.review_settings_new_order_turns
import app.honmani.reader.sharedui.resources.review_settings_no_limit
import app.honmani.reader.sharedui.resources.review_settings_other
import app.honmani.reader.sharedui.resources.review_settings_other_range
import app.honmani.reader.sharedui.resources.review_settings_other_range_from
import app.honmani.reader.sharedui.resources.review_settings_parameters_hint
import app.honmani.reader.sharedui.resources.review_settings_parameters_own
import app.honmani.reader.sharedui.resources.review_settings_parameters_reset
import app.honmani.reader.sharedui.resources.review_settings_parameters_standard
import app.honmani.reader.sharedui.resources.review_settings_parameters_wrong
import app.honmani.reader.sharedui.resources.review_settings_percent
import app.honmani.reader.sharedui.resources.review_settings_remember_fewer
import app.honmani.reader.sharedui.resources.review_settings_remember_more
import app.honmani.reader.sharedui.resources.review_settings_remember_standard
import app.honmani.reader.ui.rememberWithNotifications
import org.jetbrains.compose.resources.stringResource

/** Settings → Flashcards: new words and reviews a day, the front of a card, and when a word counts as known. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewSettingsSection(inSheet: Boolean = false) {
    val settings = LocalHonmaniContainer.current.reviewSettings
    val itemColors = if (inSheet) ListItemDefaults.colors(containerColor = Color.Transparent) else ListItemDefaults.colors()
    val newPerDay by settings.newPerDay.collectAsStateWithLifecycle()
    val reviewsPerDay by settings.reviewsPerDay.collectAsStateWithLifecycle()
    val showSentence by settings.showSentence.collectAsStateWithLifecycle()
    val speakers by settings.speakers.collectAsStateWithLifecycle()
    val autoPlay by settings.autoPlay.collectAsStateWithLifecycle()
    val autoPlayContent by settings.autoPlayContent.collectAsStateWithLifecycle()
    val knownAfter by settings.knownAfterDays.collectAsStateWithLifecycle()
    val reviewInPanel by settings.reviewInPanel.collectAsStateWithLifecycle()
    val mangaPicture by settings.mangaPicture.collectAsStateWithLifecycle()
    val swipeBeforeReveal by settings.swipeBeforeReveal.collectAsStateWithLifecycle()
    val newStarredOnly by settings.newStarredOnly.collectAsStateWithLifecycle()
    val newOrder by settings.newOrder.collectAsStateWithLifecycle()
    val newTwice by settings.newTwice.collectAsStateWithLifecycle()
    RowsHeading(Res.string.review_settings_heading_day)
    SettingsTextRow(SettingsEntry.NEW_PER_DAY, colors = itemColors)
    Chips {
        // A value restored from a backup that isn't a preset is shown as one more chip.
        for (choice in (ReviewSettings.NEW_PER_DAY_CHOICES + newPerDay).distinct().sorted()) {
            FilterChip(
                selected = choice == newPerDay,
                onClick = { settings.setNewPerDay(choice) },
                label = { ChipNumber(choice.toString()) },
            )
        }
        OtherNumber(SettingsEntry.NEW_PER_DAY, newPerDay, ReviewSettings.MAX_NEW_PER_DAY, settings::setNewPerDay)
    }
    SettingsSwitchRow(
        SettingsEntry.NEW_STARRED_ONLY,
        checked = newStarredOnly,
        onCheckedChange = settings::setNewStarredOnly,
        colors = itemColors,
    )
    SettingsTextRow(SettingsEntry.NEW_ORDER, colors = itemColors)
    Chips {
        for ((order, label) in listOf(
            NewOrder.TURNS to Res.string.review_settings_new_order_turns,
            NewOrder.OWN_FIRST to Res.string.review_settings_new_order_own,
            NewOrder.DECKS_FIRST to Res.string.review_settings_new_order_decks,
        )) FilterChip(selected = newOrder == order, onClick = { settings.setNewOrder(order) }, label = { Text(stringResource(label)) })
    }
    SettingsSwitchRow(SettingsEntry.NEW_TWICE, checked = newTwice, onCheckedChange = settings::setNewTwice, colors = itemColors)
    SettingsTextRow(SettingsEntry.REVIEWS_PER_DAY, colors = itemColors)
    Chips {
        // A value restored from a backup that isn't a preset is shown as one more chip.
        val choices = (ReviewLimit.CHOICES + reviewsPerDay).distinct()
        for (choice in choices.filter { it != ReviewLimit.NO_LIMIT }.sorted() + choices.filter { it == ReviewLimit.NO_LIMIT }) {
            FilterChip(
                selected = choice == reviewsPerDay,
                onClick = { settings.setReviewsPerDay(choice) },
                label = {
                    ChipNumber(if (choice == ReviewLimit.NO_LIMIT) stringResource(Res.string.review_settings_no_limit) else choice.toString())
                },
            )
        }
        OtherNumber(SettingsEntry.REVIEWS_PER_DAY, reviewsPerDay, MAX_REVIEWS_PER_DAY, settings::setReviewsPerDay)
    }
    if (LocalPlatformActions.current.hasReviewReminder) ReminderChoice(itemColors)
    RowsHeading(Res.string.review_settings_heading_card)
    SettingsTextRow(SettingsEntry.CARD_FRONT, colors = itemColors)
    Chips {
        FilterChip(
            selected = showSentence,
            onClick = { settings.setShowSentence(true) },
            label = { Text(stringResource(Res.string.review_settings_front_sentence)) },
        )
        FilterChip(
            selected = !showSentence,
            onClick = { settings.setShowSentence(false) },
            label = { Text(stringResource(Res.string.review_settings_front_word)) },
        )
    }
    SettingsSwitchRow(SettingsEntry.MANGA_PICTURE, checked = mangaPicture, onCheckedChange = settings::setMangaPicture, colors = itemColors)
    RowsHeading(Res.string.review_settings_heading_sound)
    SettingsSwitchRow(SettingsEntry.SPEAKERS, checked = speakers, onCheckedChange = settings::setSpeakers, colors = itemColors)
    SettingsTextRow(SettingsEntry.AUTO_PLAY, colors = itemColors, info = Res.string.review_settings_auto_play_details)
    Chips {
        val modes = listOf(
            ReviewAutoPlay.OFF to Res.string.review_settings_auto_play_off,
            ReviewAutoPlay.ON_REVEAL to Res.string.review_settings_auto_play_reveal,
            ReviewAutoPlay.ON_SHOW to Res.string.review_settings_auto_play_show,
        )
        for ((mode, label) in modes) {
            FilterChip(
                selected = mode == autoPlay,
                onClick = { settings.setAutoPlay(mode) },
                enabled = speakers,
                label = { Text(stringResource(label)) },
            )
        }
    }
    if (autoPlay != ReviewAutoPlay.OFF) {
        ListItem(headlineContent = { Text(stringResource(Res.string.review_settings_auto_play_content)) }, colors = itemColors)
        Chips {
            FilterChip(
                selected = autoPlayContent == ReviewAutoPlayContent.WORD,
                onClick = { settings.setAutoPlayContent(ReviewAutoPlayContent.WORD) },
                enabled = speakers,
                label = { Text(stringResource(Res.string.review_settings_auto_play_word)) },
            )
            FilterChip(
                selected = autoPlayContent == ReviewAutoPlayContent.SENTENCE,
                onClick = { settings.setAutoPlayContent(ReviewAutoPlayContent.SENTENCE) },
                enabled = speakers,
                label = { Text(stringResource(Res.string.review_settings_auto_play_sentence)) },
            )
            FilterChip(
                selected = autoPlayContent == ReviewAutoPlayContent.BOTH,
                onClick = { settings.setAutoPlayContent(ReviewAutoPlayContent.BOTH) },
                enabled = speakers,
                label = { Text(stringResource(Res.string.review_settings_auto_play_both)) },
            )
        }
    }
    RowsHeading(Res.string.review_settings_heading_answers)
    SettingsTextRow(SettingsEntry.REMEMBER, colors = itemColors)
    Chips {
        val retention by settings.retention.collectAsStateWithLifecycle()
        val named = listOf(
            ReviewSettings.FEWER_RETENTION to Res.string.review_settings_remember_fewer,
            ReviewSettings.STANDARD_RETENTION to Res.string.review_settings_remember_standard,
            ReviewSettings.MORE_RETENTION to Res.string.review_settings_remember_more,
        )
        for ((percent, label) in named) {
            FilterChip(selected = retention == percent, onClick = { settings.setRetention(percent) }, label = { Text(stringResource(label)) })
        }
        if (named.none { it.first == retention }) FilterChip(selected = true, onClick = {}, label = { Text(stringResource(Res.string.review_settings_percent, retention)) })
    }
    SettingsTextRow(SettingsEntry.KNOWN_AFTER, colors = itemColors)
    Chips {
        for (choice in ReviewSettings.KNOWN_AFTER_CHOICES) {
            FilterChip(
                selected = choice == knownAfter,
                onClick = { settings.setKnownAfterDays(choice) },
                label = { Text(stringResource(Res.string.review_settings_days, choice)) },
            )
        }
    }
    SettingsSwitchRow(
        SettingsEntry.REVIEW_IN_PANEL,
        checked = reviewInPanel,
        onCheckedChange = settings::setReviewInPanel,
        colors = itemColors,
    )
    SettingsSwitchRow(
        SettingsEntry.SWIPE_BEFORE_REVEAL,
        checked = swipeBeforeReveal,
        onCheckedChange = settings::setSwipeBeforeReveal,
        colors = itemColors,
    )
    AdvancedSchedule(settings, itemColors)
}

/** What Anki's deck options have and few want to see: folded away, open if a search in Settings was after one of them. */
@Composable
private fun AdvancedSchedule(settings: ReviewSettings, colors: ListItemColors) {
    val sought = LocalSoughtSetting.current
    var open by rememberSaveable { mutableStateOf(listOf(SettingsEntry.RETENTION, SettingsEntry.FSRS_PARAMETERS, SettingsEntry.LONGEST_GAP, SettingsEntry.RETIRES).any { it.title == sought }) }
    ListItem(
        headlineContent = { Text(stringResource(Res.string.review_settings_advanced)) },
        supportingContent = { Text(stringResource(Res.string.review_settings_advanced_details)) },
        trailingContent = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.rotate(if (open) 180f else 0f)) },
        colors = colors,
        modifier = Modifier.clickable(role = Role.Button, onClickLabel = stringResource(if (open) Res.string.action_collapse else Res.string.action_expand)) { open = !open },
    )
    if (!open) return
    val retention by settings.retention.collectAsStateWithLifecycle()
    val longest by settings.longestGap.collectAsStateWithLifecycle()
    SettingsTextRow(SettingsEntry.RETENTION, colors = colors)
    Chips {
        FilterChip(selected = true, onClick = {}, label = { Text(stringResource(Res.string.review_settings_percent, retention)) })
        OtherNumber(SettingsEntry.RETENTION, retention, ReviewSettings.MAX_RETENTION, settings::setRetention, min = ReviewSettings.MIN_RETENTION)
    }
    Parameters(settings, colors)
    SettingsTextRow(SettingsEntry.LONGEST_GAP, colors = colors)
    Chips {
        FilterChip(selected = longest == 0, onClick = { settings.setLongestGap(0) }, label = { Text(stringResource(Res.string.review_settings_no_limit)) })
        for (days in (ReviewSettings.LONGEST_GAP_CHOICES + longest).distinct().filter { it > 0 }.sorted()) {
            FilterChip(selected = days == longest, onClick = { settings.setLongestGap(days) }, label = { Text(stringResource(Res.string.review_settings_days, days)) })
        }
        OtherNumber(SettingsEntry.LONGEST_GAP, longest.takeIf { it > 0 } ?: 365, MAX_REVIEWS_PER_DAY, settings::setLongestGap)
    }
    val retires by settings.retires.collectAsStateWithLifecycle()
    SettingsSwitchRow(SettingsEntry.RETIRES, checked = retires, onCheckedChange = settings::setRetires, colors = colors)
}

@Composable
private fun Parameters(settings: ReviewSettings, colors: ListItemColors) {
    val own by settings.parameters.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.FSRS_PARAMETERS.title)) },
        supportingContent = { Text(stringResource(if (own.isEmpty()) Res.string.review_settings_parameters_standard else Res.string.review_settings_parameters_own)) },
        colors = colors,
        modifier = Modifier.clickable(role = Role.Button) { editing = true }.shownIfSought(SettingsEntry.FSRS_PARAMETERS.title),
    )
    if (!editing) return
    var typed by rememberSaveable { mutableStateOf(own) }
    val weights = FsrsParameters.parse(typed)
    AlertDialog(
        onDismissRequest = { editing = false },
        title = { Text(stringResource(SettingsEntry.FSRS_PARAMETERS.title)) },
        text = {
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                isError = typed.isNotBlank() && weights == null,
                supportingText = { Text(stringResource(if (typed.isBlank() || weights != null) Res.string.review_settings_parameters_hint else Res.string.review_settings_parameters_wrong)) },
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = weights != null, onClick = {
                settings.setParameters(weights)
                editing = false
            }) { Text(stringResource(Res.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = {
                if (own.isNotEmpty()) settings.setParameters(null)
                editing = false
            }) { Text(stringResource(if (own.isNotEmpty()) Res.string.review_settings_parameters_reset else Res.string.action_cancel)) }
        },
    )
}

/** The hour of the daily reminder; Android asks for the notification permission with the first choice. */
@Composable
private fun ReminderChoice(colors: ListItemColors) {
    val reminder = LocalHonmaniContainer.current.reminderSettings
    val actions = LocalPlatformActions.current
    val withNotifications = rememberWithNotifications()
    val hour by reminder.hour.collectAsStateWithLifecycle()
    fun set(value: Int?) {
        reminder.setHour(value)
        actions.reviewReminderChanged()
    }
    SettingsTextRow(SettingsEntry.REVIEW_REMINDER, colors = colors)
    Chips {
        FilterChip(selected = hour == null, onClick = { set(null) }, label = { Text(stringResource(Res.string.review_reminder_off)) })
        for (choice in ReminderSettings.CHOICES) {
            FilterChip(selected = choice == hour, onClick = { withNotifications { set(choice) } }, label = { Text(hourText(choice)) })
        }
    }
}

/** "Other…": any number up to [max] for a daily limit. */
@Composable
private fun OtherNumber(entry: SettingsEntry, current: Int, max: Int, onSet: (Int) -> Unit, min: Int = 1) {
    var asking by rememberSaveable { mutableStateOf(false) }
    AssistChip(onClick = { asking = true }, label = { Text(stringResource(Res.string.review_settings_other)) })
    if (!asking) return
    // Opened with the old number selected: typing replaces it.
    var typed by remember { mutableStateOf(TextFieldValue(current.toString(), TextRange(0, current.toString().length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val number = typed.text.toIntOrNull()?.takeIf { it in min..max }
    fun done() {
        if (number == null) return
        onSet(number)
        asking = false
    }
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(entry.title)) },
        text = {
            OutlinedTextField(
                value = typed,
                onValueChange = { new -> if (new.text.length <= 4 && new.text.all(Char::isDigit)) typed = new },
                singleLine = true,
                isError = typed.text.isNotEmpty() && number == null,
                supportingText = { Text(if (min == 1) stringResource(Res.string.review_settings_other_range, max) else stringResource(Res.string.review_settings_other_range_from, min, max)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = ::done, enabled = number != null) { Text(stringResource(Res.string.action_ok)) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

private const val MAX_REVIEWS_PER_DAY = 2000

/** A single digit makes a chip as wide as two do: narrower ones stand apart, as a touch target needs its width. */
@Composable
private fun ChipNumber(text: String) = Text(text, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 20.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}
