package app.honmani.reader.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.platform.AndroidKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReadAloudSettingsTest {
    private fun preferences() = AndroidKeyValueStore(
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("settings-test", Context.MODE_PRIVATE),
    )

    @Test
    fun halfSpeedIsTheSlowestAndTheSpeedsCycleFromTheFastestBackToIt() {
        assertEquals(0.5f, ReadAloudSettings.RATES.first(), 0f)
        assertTrue(ReadAloudSettings.RATES.contains(1f))
        assertEquals(0.75f, ReadAloudSettings.nextRate(0.5f), 0f)
        assertEquals(0.5f, ReadAloudSettings.nextRate(ReadAloudSettings.RATES.last()), 0f)
    }

    @Test
    fun keepPlayingWithTheScreenOffIsOnByDefault_andRemembered() {
        val settings = ReadAloudSettings(preferences())
        assertTrue(settings.keepPlaying.value)
        settings.setKeepPlaying(false)
        assertFalse(ReadAloudSettings(preferences()).keepPlaying.value)
    }

    @Test
    fun reloadReadsKeepPlayingAgain() {
        val settings = ReadAloudSettings(preferences())
        preferences().edit { putBoolean(ReadAloudSettings.KEY_KEEP_PLAYING, false) }
        settings.reload()
        assertFalse(settings.keepPlaying.value)
    }

    @Test
    fun rateSnapsToFivePercentStepsWithinBoundsAndPersists() {
        val settings = ReadAloudSettings(preferences())
        settings.setRate(1.14f)
        assertEquals(1.15f, settings.rate.value, 0.0001f)
        assertEquals(1.15f, ReadAloudSettings(preferences()).rate.value, 0.0001f)

        settings.setRate(3.0f)
        assertEquals(ReadAloudSettings.MAX_RATE, settings.rate.value, 0.0001f)
        settings.setRate(0.1f)
        assertEquals(ReadAloudSettings.MIN_RATE, settings.rate.value, 0.0001f)
        assertEquals(1f, ReadAloudSettings.parseRate(Float.NaN), 0f)
    }
}
