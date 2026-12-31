package app.honmani.reader.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.platform.AndroidKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppearanceSettingsTest {
    private fun preferences() = AndroidKeyValueStore(
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("settings-test", Context.MODE_PRIVATE),
    )

    private fun device() = AndroidKeyValueStore(
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("device-test", Context.MODE_PRIVATE),
    )

    @Test
    fun randomAccentIsOffByDefault_andChangesNothing() {
        val settings = AppearanceSettings(preferences(), device())
        assertEquals(AccentRandom.OFF, settings.randomAccent.value)
        settings.refreshRandomAccent(today = 100, newLaunch = true) { 0 }
        assertEquals(Accent.DEFAULT, settings.accent.value)
    }

    @Test
    fun everyLaunchPicksOnANewLaunchOnly_andIsRemembered() {
        val settings = AppearanceSettings(preferences(), device())
        settings.setRandomAccent(AccentRandom.LAUNCH, today = 100) { 0 }
        val first = settings.accent.value
        assertNotEquals(Accent.DEFAULT, first)
        // A resume on the same day is no launch.
        settings.refreshRandomAccent(today = 100, newLaunch = false) { 0 }
        assertEquals(first, settings.accent.value)
        settings.refreshRandomAccent(today = 100, newLaunch = true) { 0 }
        assertNotEquals(first, settings.accent.value)
        assertEquals(settings.accent.value, AppearanceSettings(preferences(), device()).accent.value)
    }

    @Test
    fun everyDayKeepsTheColourWithinTheDay() {
        val settings = AppearanceSettings(preferences(), device())
        settings.setRandomAccent(AccentRandom.DAILY, today = 100) { 0 }
        val picked = settings.accent.value
        settings.refreshRandomAccent(today = 100, newLaunch = true) { 0 }
        assertEquals(picked, settings.accent.value)
        // A new process on the same day keeps it too (the day is remembered).
        val restarted = AppearanceSettings(preferences(), device())
        restarted.refreshRandomAccent(today = 100, newLaunch = true) { 0 }
        assertEquals(picked, restarted.accent.value)
        restarted.refreshRandomAccent(today = 101, newLaunch = false) { 0 }
        assertNotEquals(picked, restarted.accent.value)
    }

    @Test
    fun choosingAColourByHandTurnsRandomOff() {
        val settings = AppearanceSettings(preferences(), device())
        settings.setRandomAccent(AccentRandom.LAUNCH, today = 100) { 0 }
        settings.setAccent(Accent.RED)
        assertEquals(AccentRandom.OFF, settings.randomAccent.value)
        assertEquals(AccentRandom.OFF, AppearanceSettings(preferences(), device()).randomAccent.value)
        settings.refreshRandomAccent(today = 200, newLaunch = true) { 0 }
        assertEquals(Accent.RED, settings.accent.value)
    }

    @Test
    fun mangaSharesTheAccentUntilSwitchedOn_andStartsWithAContrastingOne() {
        val settings = AppearanceSettings(preferences(), device())
        assertEquals(false, settings.mangaAccentOn.value)
        settings.setAccent(Accent.BLUE)
        settings.setMangaAccentOn(true)
        val first = settings.mangaAccent.value
        assertEquals(contrastingAccent(Accent.BLUE, 0f), first)
        // Fixed from then on: another colour for books leaves manga's alone.
        settings.setAccent(Accent.ORANGE)
        settings.setMangaCustomHue(42f)
        val again = AppearanceSettings(preferences(), device())
        assertEquals(true, again.mangaAccentOn.value)
        assertEquals(first, again.mangaAccent.value)
        assertEquals(42f, again.mangaCustomHue.value, 0f)
        // Off and on again keeps the colour the reader chose.
        again.setMangaAccent(Accent.GREEN)
        again.setMangaAccentOn(false)
        again.setMangaAccentOn(true)
        assertEquals(Accent.GREEN, again.mangaAccent.value)
    }

    @Test
    fun theContrastingAccentIsFarAwayOnTheColourCircle() {
        assertEquals(Accent.AMBER, contrastingAccent(Accent.PURPLE, 0f))
        // The icon of a custom colour is the closest there is.
        assertEquals(Accent.RED, nearestAccent(355f))
        assertEquals(Accent.GREEN, nearestAccent(135f))
        for (accent in Accent.entries) assertNotEquals(accent, contrastingAccent(accent, 120f))
    }

    @Test
    fun theIconTakesTheBooksColourOrTheOneClosestToTheWallpaper() {
        val settings = AppearanceSettings(preferences(), device())
        settings.setAccent(Accent.SYSTEM)
        assertEquals("off", Accent.DEFAULT, settings.iconAccent(0xFF3F7F4F))
        settings.setAccentIcon(true)
        assertEquals(Accent.GREEN, settings.iconAccent(0xFF3F7F4F))
        assertEquals("a grey wallpaper", Accent.SLATE, settings.iconAccent(0xFF777777))
        assertEquals("no colours of the system", Accent.DEFAULT, settings.iconAccent(null))
        settings.setAccent(Accent.RED)
        settings.setMangaAccentOn(true)
        settings.setMangaAccent(Accent.BLUE)
        assertEquals(Accent.RED, settings.iconAccent(0xFF3F7F4F))
    }

    @Test
    fun theRandomAccentLeavesMangasAloneAndNeverTakesIt() {
        val settings = AppearanceSettings(preferences(), device())
        settings.setMangaAccentOn(true)
        settings.setMangaAccent(Accent.TEAL)
        settings.setRandomAccent(AccentRandom.LAUNCH, today = 100) { 0 }
        repeat(40) { roll ->
            settings.refreshRandomAccent(today = 100, newLaunch = true) { roll % it }
            assertNotEquals(Accent.TEAL, settings.accent.value)
            assertEquals(Accent.TEAL, settings.mangaAccent.value)
        }
    }

    @Test
    fun defaultsToPurple() {
        assertEquals(Accent.PURPLE, AppearanceSettings(preferences(), device()).accent.value)
    }

    @Test
    fun keepsTheChosenAccent() {
        AppearanceSettings(preferences(), device()).setAccent(Accent.TEAL)

        assertEquals(Accent.TEAL, AppearanceSettings(preferences(), device()).accent.value)
    }

    @Test
    fun unknownStoredAccentFallsBackToDefault() {
        preferences().edit { putString("accent", "MAGENTA") }

        assertEquals(Accent.DEFAULT, AppearanceSettings(preferences(), device()).accent.value)
    }

    @Test
    fun keepsTheCustomHue() {
        AppearanceSettings(preferences(), device()).setCustomHue(42f)

        assertEquals(42f, AppearanceSettings(preferences(), device()).customHue.value, 0f)
    }

    @Test
    fun theWordsListShowsFrequencyUnlessSwitchedOff() {
        assertEquals(true, AppearanceSettings(preferences(), device()).showWordFrequency.value)

        AppearanceSettings(preferences(), device()).setShowWordFrequency(false)

        assertEquals(false, AppearanceSettings(preferences(), device()).showWordFrequency.value)
    }

    @Test
    fun exampleSentencesAreOffUntilSwitchedOn() {
        assertEquals(false, AppearanceSettings(preferences(), device()).showExamples.value)

        AppearanceSettings(preferences(), device()).setShowExamples(true)

        assertEquals(true, AppearanceSettings(preferences(), device()).showExamples.value)
    }

    @Test
    fun theLookupPanelHidesThePreviousSentenceUntilSwitchedOn() {
        assertEquals(false, AppearanceSettings(preferences(), device()).showPreviousSentence.value)

        AppearanceSettings(preferences(), device()).setShowPreviousSentence(true)

        assertEquals(true, AppearanceSettings(preferences(), device()).showPreviousSentence.value)
    }

    @Test
    fun pitchAccentIsShownUntilSwitchedOff_andReloadReadsARestoredValue() {
        val settings = AppearanceSettings(preferences(), device())
        assertEquals(true, settings.showPitch.value)

        settings.setShowPitch(false)

        assertEquals(false, AppearanceSettings(preferences(), device()).showPitch.value)
        preferences().edit { putBoolean(AppearanceSettings.KEY_SHOW_PITCH, true) }
        settings.reload()
        assertEquals(true, settings.showPitch.value)
    }

    @Test
    fun bookCountIsShownUntilSwitchedOff_andReloadReadsARestoredValue() {
        val settings = AppearanceSettings(preferences(), device())
        assertEquals(true, settings.showBookCount.value)

        settings.setShowBookCount(false)

        assertEquals(false, AppearanceSettings(preferences(), device()).showBookCount.value)
        preferences().edit { putBoolean(AppearanceSettings.KEY_SHOW_BOOK_COUNT, true) }
        settings.reload()
        assertEquals(true, settings.showBookCount.value)
    }

    @Test
    fun theLookupTextIsTheUsualSizeByDefault_andAChoiceIsRemembered() {
        val settings = AppearanceSettings(preferences(), device())
        assertEquals(100, settings.lookupTextPercent.value)

        settings.setLookupTextPercent(130)

        assertEquals(130, AppearanceSettings(preferences(), device()).lookupTextPercent.value)
        preferences().edit { putInt(AppearanceSettings.KEY_LOOKUP_TEXT_PERCENT, 90) }
        settings.reload()
        assertEquals(90, settings.lookupTextPercent.value)
    }

    @Test
    fun theLookupTextSizeSnapsToStepsWithinTheRange_andABadStoredValueIsFixed() {
        assertEquals(85, AppearanceSettings.snapLookupTextPercent(10))
        assertEquals(150, AppearanceSettings.snapLookupTextPercent(400))
        assertEquals(105, AppearanceSettings.snapLookupTextPercent(104))
        assertEquals(100, AppearanceSettings.snapLookupTextPercent(102))
        preferences().edit { putInt(AppearanceSettings.KEY_LOOKUP_TEXT_PERCENT, 999) }
        assertEquals(150, AppearanceSettings(preferences(), device()).lookupTextPercent.value)
    }

    @Test
    fun animationsAreOnByDefault_andSwitchOffIsRemembered() {
        assertEquals(true, AppearanceSettings(preferences(), device()).animations.value)

        AppearanceSettings(preferences(), device()).setAnimations(false)

        assertEquals(false, AppearanceSettings(preferences(), device()).animations.value)
    }

    @Test
    fun lookupAnimationIsOnByDefault_andReloadReadsARestoredValue() {
        val settings = AppearanceSettings(preferences(), device())
        assertEquals(true, settings.lookupAnimation.value)

        settings.setLookupAnimation(false)

        assertEquals(false, AppearanceSettings(preferences(), device()).lookupAnimation.value)
        preferences().edit { putBoolean(AppearanceSettings.KEY_LOOKUP_ANIMATION, true) }
        settings.reload()
        assertEquals(true, settings.lookupAnimation.value)
    }

    @Test
    fun soundsAreOffByDefault_andSwitchOnIsRemembered() {
        assertEquals(false, AppearanceSettings(preferences(), device()).sounds.value)

        AppearanceSettings(preferences(), device()).setSounds(true)

        assertEquals(true, AppearanceSettings(preferences(), device()).sounds.value)
    }

    @Test
    fun aDamagedHueFallsBackToTheDefault() {
        preferences().edit { putFloat(AppearanceSettings.KEY_CUSTOM_HUE, Float.NaN) }
        assertEquals(AppearanceSettings.DEFAULT_CUSTOM_HUE, AppearanceSettings(preferences(), device()).customHue.value)
        preferences().edit { putFloat(AppearanceSettings.KEY_CUSTOM_HUE, 9000f) }
        assertEquals(AppearanceSettings.DEFAULT_CUSTOM_HUE, AppearanceSettings(preferences(), device()).customHue.value)
    }
}
