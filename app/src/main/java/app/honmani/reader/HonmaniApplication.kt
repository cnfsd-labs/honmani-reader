package app.honmani.reader

import android.app.Application
import androidx.work.Configuration
import app.honmani.reader.diagnostics.CrashLog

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
    }
}
