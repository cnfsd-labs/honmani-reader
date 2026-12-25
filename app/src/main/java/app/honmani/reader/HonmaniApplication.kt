package app.honmani.reader

import android.app.Application
import androidx.work.Configuration
import app.honmani.reader.diagnostics.CrashLog
import app.honmani.reader.ui.reader.DocumentStartScripts

/**
 * WorkManager starts on demand ([Configuration.Provider], its start-up initializer removed in the
 * manifest): set up at app start it cost the phone ~20 ms on the main thread before the first
 * frame; on demand it starts on the background thread that first schedules work
 * ([AppContainer.startGrading]), or when the system runs a job.
 */
class HonmaniApplication : Application(), Configuration.Provider {
    val container: AppContainer by lazy { AppContainer(this) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        CrashLog(this).install()
        // Android reads a preferences file on a thread of its own from the first call: begun here,
        // the reader's settings are in memory by the time the activity's theme needs them,
        // instead of the main thread waiting for the disk then.
        getSharedPreferences(AppContainer.SETTINGS, MODE_PRIVATE)
        getSharedPreferences(AppContainer.DEVICE_SETTINGS, MODE_PRIVATE)
        // Read the injected WebView scripts off the main thread so mounting the WebView after the
        // first frame does not perform 24 synchronous asset reads on the UI thread.
        DocumentStartScripts.preloadAsync(assets)
    }
}
