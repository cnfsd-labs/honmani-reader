package app.honmani.reader.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.AppContainer
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.widget.WidgetRefreshWorker
import kotlinx.coroutines.flow.StateFlow

// The settings that are one plain switch. Each reads and writes its own store; the text comes from the
// setting's SettingsEntry (SettingsIndex.kt), the same one Settings search shows.

@Composable
private fun rememberContainer(): AppContainer {
    val context = LocalContext.current
    return remember { (context.applicationContext as HonmaniApplication).container }
}

/** A switch row for [entry] that shows [value] and calls [onChange] when toggled. */
@Composable
private fun SwitchSection(entry: SettingsEntry, value: StateFlow<Boolean>, onChange: (Boolean) -> Unit) {
    val on by value.collectAsStateWithLifecycle()
    SettingsSwitchRow(entry, checked = on, onCheckedChange = onChange)
}

/** Settings → Reading: "Keep playing with the screen off" for read aloud and audiobooks (on by default). */
@Composable
fun KeepPlayingSection() {
    val settings = rememberContainer().readAloudSettings
    SwitchSection(SettingsEntry.KEEP_PLAYING, settings.keepPlaying, settings::setKeepPlaying)
}

/** Settings → Reading: the previous sentence, dimmed, in the lookup panel (off by default). */
@Composable
fun PreviousSentenceSection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.PREVIOUS_SENTENCE, settings.showPreviousSentence, settings::setShowPreviousSentence)
}

/** Settings → Reading: whether the lookup panel animates open (on by default; off opens it instantly). */
@Composable
fun LookupAnimationSection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.LOOKUP_ANIMATION, settings.lookupAnimation, settings::setLookupAnimation)
}

/** Settings → Reading: the pitch accent in the lookup panel (on by default). */
@Composable
fun LookupPitchSection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.PITCH, settings.showPitch, settings::setShowPitch)
}

/** Settings → Reading: the count of a word's uses in the open book in the lookup panel (on by default). */
@Composable
fun LookupBookCountSection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.BOOK_COUNT, settings.showBookCount, settings::setShowBookCount)
}

/** Settings → Appearance: the short interface sounds (off by default). */
@Composable
fun SoundsSection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.SOUNDS, settings.sounds, settings::setSounds)
}

/** Settings → Appearance: the interface's animations (on by default). */
@Composable
fun AnimationsSection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.ANIMATIONS, settings.animations, settings::setAnimations)
}

/** Settings → Appearance: each book's difficulty on its cover (on by default). */
@Composable
fun CoverDifficultySection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.COVER_DIFFICULTY, settings.showDifficulty, settings::setShowDifficulty)
}

/** Settings → Appearance: how common each saved word is, in Words (on by default). */
@Composable
fun WordFrequencySection() {
    val settings = rememberContainer().appearanceSettings
    SwitchSection(SettingsEntry.WORD_FREQUENCY, settings.showWordFrequency, settings::setShowWordFrequency)
}

/** Settings → Goal and time: whether the reading timer runs while the lookup panel is open (on by default). */
@Composable
fun ReadingTimeSection() {
    val settings = rememberContainer().readingTimeSettings
    SwitchSection(SettingsEntry.READING_TIME, settings.countDuringLookup, settings::setCountDuringLookup)
}

/** Settings → Goal and time: "Refresh the widget every hour" (off by default; also asked as a widget is placed). */
@Composable
fun WidgetRefreshSection() {
    val context = LocalContext.current
    val settings = rememberContainer().widgetSettings
    SwitchSection(SettingsEntry.WIDGET_HOURLY, settings.hourly) {
        settings.setHourly(it)
        WidgetRefreshWorker.sync(context)
    }
}

/** Settings → Books and sync: whether the automatic import from book servers runs on mobile data. */
@Composable
fun MobileDataSection() {
    val settings = rememberContainer().downloadSettings
    SwitchSection(SettingsEntry.MOBILE_DATA, settings.overMobileData, settings::setOverMobileData)
}
