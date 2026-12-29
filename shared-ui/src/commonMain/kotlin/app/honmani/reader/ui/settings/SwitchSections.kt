package app.honmani.reader.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import kotlinx.coroutines.flow.StateFlow

// The settings that are one plain switch. Each reads and writes its own store; the text comes from the
// setting's SettingsEntry (SettingsIndex.kt), the same one Settings search shows.

/** A switch row for [entry] that shows [value] and calls [onChange] when toggled. */
@Composable
private fun SwitchSection(entry: SettingsEntry, value: StateFlow<Boolean>, onChange: (Boolean) -> Unit) {
    val on by value.collectAsStateWithLifecycle()
    SettingsSwitchRow(entry, checked = on, onCheckedChange = onChange)
}

/** Settings → Reading: "Read aloud with the screen off" for read aloud and audiobooks (on by default). */
@Composable
fun KeepPlayingSection() {
    val settings = LocalHonmaniContainer.current.readAloudSettings
    SwitchSection(SettingsEntry.KEEP_PLAYING, settings.keepPlaying, settings::setKeepPlaying)
}

/** Settings → Reading: the previous sentence, dimmed, in the lookup panel (off by default). */
@Composable
fun PreviousSentenceSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.PREVIOUS_SENTENCE, settings.showPreviousSentence, settings::setShowPreviousSentence)
}

/** Settings → Reading: whether the lookup panel animates open (on by default; off opens it instantly). */
@Composable
fun LookupAnimationSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.LOOKUP_ANIMATION, settings.lookupAnimation, settings::setLookupAnimation)
}

/** Settings → Reading: the pitch accent in the lookup panel (on by default). */
@Composable
fun LookupPitchSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.PITCH, settings.showPitch, settings::setShowPitch)
}

/** Settings → Reading: the lookup panel opens with everything the dictionaries say (off by default). */
@Composable
fun FullMeaningsSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.FULL_MEANINGS, settings.fullMeanings, settings::setFullMeanings)
}

/** Settings → Reading: a lookup panel that covers a third of the page (off by default). */
@Composable
fun LowPanelSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.LOW_PANEL, settings.lowPanel, settings::setLowPanel)
}

/** Settings → Reading: the count of a word's uses in the open book in the lookup panel (on by default). */
@Composable
fun LookupBookCountSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.BOOK_COUNT, settings.showBookCount, settings::setShowBookCount)
}

/** Settings → Appearance: the short interface sounds (off by default). */
@Composable
fun SoundsSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.SOUNDS, settings.sounds, settings::setSounds)
}

/** Settings → Appearance: the interface's animations (on by default). */
@Composable
fun AnimationsSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.ANIMATIONS, settings.animations, settings::setAnimations)
}

/** Settings → Appearance: each book's difficulty on its cover (on by default). */
@Composable
fun CoverDifficultySection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.COVER_DIFFICULTY, settings.showDifficulty, settings::setShowDifficulty)
}

/** Settings → Appearance: how common each saved word is, in Words (on by default). */
@Composable
fun WordFrequencySection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    SwitchSection(SettingsEntry.WORD_FREQUENCY, settings.showWordFrequency, settings::setShowWordFrequency)
}

/** Settings → Goal and time: whether the reading timer runs while the lookup panel is open (on by default). */
@Composable
fun ReadingTimeSection() {
    val settings = LocalHonmaniContainer.current.readingTimeSettings
    SwitchSection(SettingsEntry.READING_TIME, settings.countDuringLookup, settings::setCountDuringLookup)
}

/** Settings → Goal and time: "Refresh the widget every hour" (off by default; also asked as a widget is placed). */
@Composable
fun WidgetRefreshSection() {
    val actions = LocalPlatformActions.current
    val settings = LocalHonmaniContainer.current.widgetSettings
    SwitchSection(SettingsEntry.WIDGET_HOURLY, settings.hourly) {
        settings.setHourly(it)
        actions.widgetRefreshChanged()
    }
}

/** Settings → Books, manga and sync: whether the automatic import from book servers runs on mobile data. */
@Composable
fun MobileDataSection() {
    val settings = LocalHonmaniContainer.current.downloadSettings
    SwitchSection(SettingsEntry.MOBILE_DATA, settings.overMobileData, settings::setOverMobileData)
}
