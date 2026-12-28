package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.review.ReviewLimit
import app.honmani.reader.data.settings.ReviewAutoPlay
import app.honmani.reader.data.settings.ReviewAutoPlayContent
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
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
import app.honmani.reader.sharedui.resources.review_settings_no_limit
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
    }
    SettingsSwitchRow(
        SettingsEntry.NEW_STARRED_ONLY,
        checked = newStarredOnly,
        onCheckedChange = settings::setNewStarredOnly,
        colors = itemColors,
    )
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
    }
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
        }
    }
    RowsHeading(Res.string.review_settings_heading_answers)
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
}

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
