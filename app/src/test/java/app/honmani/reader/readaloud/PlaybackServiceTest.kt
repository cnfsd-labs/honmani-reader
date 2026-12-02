package app.honmani.reader.readaloud

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.HonmaniApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaybackServiceTest {
    private val app = ApplicationProvider.getApplicationContext<HonmaniApplication>()
    private val hub = app.container.playback

    @After
    fun tearDown() {
        hub.controls = null
        hub.publish(null)
    }

    @Test
    fun warmRestartAfterFinishReactivatesMediaSessionAndUpdatesShownState() {
        hub.controls = object : PlaybackHub.Controls {
            override fun play() = Unit
            override fun pause() = Unit
            override fun stop() = Unit
        }
        val first = NowPlaying("最初の本", playing = true)
        hub.publish(first)

        val controller = Robolectric.buildService(PlaybackService::class.java).create().startCommand(0, 0)
        val service = controller.get()
        assertTrue(service.session.isActive)
        assertEquals(first, service.shown)

        // Stopping calls finish(), which marks the service stopping and deactivates the session.
        hub.publish(null)
        assertFalse(service.session.isActive)
        assertNull(service.shown)

        // Starting playback again before Android destroys the service publishes while stopping == true;
        // onStartCommand must catch up the MediaSession instead of leaving it inactive.
        val next = NowPlaying("次の本", playing = true)
        hub.publish(next)
        assertFalse(service.session.isActive)
        service.onStartCommand(Intent(app, PlaybackService::class.java), 0, 1)

        assertTrue(service.session.isActive)
        assertEquals(next, service.shown)

        controller.destroy()
    }
}
