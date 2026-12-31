package app.honmani.reader

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.honmani.reader.data.manga.MangaTracking
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.ui.HonmaniApp
import app.honmani.reader.ui.anki.AnkiProblemDialog
import app.honmani.reader.ui.anki.RecordingsOffer
import app.honmani.reader.ui.reader.LocalExampleSentences
import app.honmani.reader.ui.search.SearchRequests
import app.honmani.reader.ui.theme.AppBarIcons
import app.honmani.reader.ui.theme.HonmaniAppTheme
import app.honmani.reader.widget.HonmaniWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class HonmaniActivity : ComponentActivity() {
    /**
     * Turns a page (true: the next) when a volume button is pressed; set while a book is open
     * and the reader wants it, so the buttons change the volume everywhere else.
     */
    var volumePageTurn: ((next: Boolean) -> Unit)? = null

    private var lastNightMode = Configuration.UI_MODE_NIGHT_UNDEFINED
    private lateinit var platformActions: AndroidPlatformActions
    private var firstStartPending = true

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        lastNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        super.onCreate(savedInstanceState)
        val container = (application as HonmaniApplication).container
        platformActions = AndroidPlatformActions(this)
        val appearance = container.appearanceSettings
        // A new start of the app (not a rotation) may pick a new random accent, before the first frame.
        if (savedInstanceState == null) appearance.refreshRandomAccent(container.dayClock.today().toEpochDay(), newLaunch = true)
        // Warm the decoupled manga store and restored-positions file off the main thread in
        // parallel with Compose setup so frame 1 and book opening never block on disk I/O.
        container.applicationScope.launch(Dispatchers.IO) {
            container.mangaLibraryStore
            container.restoredBooks.preload()
        }
        // Once per process (not on rotation, but also after Android killed the app in the background
        // and recreates it with saved state): new books from catalogues with automatic import,
        // new versions of installed dictionaries (offered in Dictionaries, not installed), and
        // grading books that have no difficulty yet. Started after the first frame draws and off
        // the main thread so startup background work does not contend with frame 1 on SQLite or CPU.
        runAfterFirstDraw(window.decorView) {
            // Claimed only now: an activity gone before its first frame leaves the work to the next one.
            if (container.claimStartWork()) {
                container.applicationScope.launch {
                    container.opdsAutoImport.start()
                    container.mangaServers.check()
                    container.mangaTracking.start()
                    container.dictionaryUpdateChecker.start()
                    container.startGrading()
                    container.startGlossIndex()
                    container.checkAutoBackupOffer()
                    container.sweepLeftovers()
                }
            }
        }
        // The launch intent and shortcuts only on a new start: a recreated activity got its intent already.
        if (savedInstanceState == null) {
            if (!backFromAniList(intent)) container.openedBooks.receive(intent)
            container.searchRequests.receive(intent)
            // Calls into the system's shortcut service: after the first frame draws and off the main thread.
            val app = applicationContext
            runAfterFirstDraw(window.decorView) {
                container.applicationScope.launch {
                    addSearchShortcut(app)
                    addReviewShortcut(app)
                }
            }
        }
        setContent {
            HonmaniAppTheme(container) {
                CompositionLocalProvider(
                    LocalExampleSentences provides container.exampleSentences,
                    LocalHonmaniContainer provides container,
                    LocalPlatformActions provides platformActions,
                ) {
                    AppBarIcons()
                    HonmaniApp()
                    RecordingsOffer()
                    AnkiProblemDialog(onOpenCardSettings = { container.searchRequests.receive(Intent(SearchRequests.ACTION_ANKI_SETTINGS)) })
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // A day that changed while the app was in the background gives "every day" a new colour.
        val container = (application as HonmaniApplication).container
        container.appearanceSettings.refreshRandomAccent(container.dayClock.today().toEpochDay(), newLaunch = false)
        // Whatever the reader's other phones wrote into the sync folder (if turned on) comes in,
        // and any audiobook job Android held back resumes. On the activity's first start, defer
        // past frame 1 so WorkManager init and folder sync never contend with the first draw.
        val startBackgroundWork = {
            container.syncWithFolder()
            container.fetchAnkiAnswers()
            container.resumeAudiobooks()
        }
        if (firstStartPending) {
            firstStartPending = false
            runAfterFirstDraw(window.decorView, startBackgroundWork)
        } else {
            startBackgroundWork()
        }
    }

    override fun onStop() {
        super.onStop()
        // Whatever screen was open, the automatic backup (if anything changed) and the sync file
        // (if the reader turned it on) are brought up to date.
        val container = (application as HonmaniApplication).container
        if (!isChangingConfigurations) container.saveAutoBackup()
        if (!isChangingConfigurations) {
            val app = applicationContext
            container.applicationScope.launch(Dispatchers.IO) {
                try {
                    if (AppIcon.show(app, container.appearanceSettings.iconAccent(AppIcon.systemAccent(app)))) {
                        // They hang on the entry that was just switched off.
                        addSearchShortcut(app)
                        addReviewShortcut(app)
                    }
                } catch (e: RuntimeException) {
                    android.util.Log.w("Honmani", "Changing the app icon failed", e)
                }
            }
        }
        // The home-screen widget (if placed) shows what was read, reviewed or set in this visit.
        if (!isChangingConfigurations) HonmaniWidget.refresh(this)
    }

    /**
     * Dark mode, font size and language switch (by hand or at sunset) without recreating the
     * activity: that would drop the open book and its lookup panel. Compose follows the system theme by itself; the system
     * bars' icon colours are chosen when edge-to-edge is set up, so set it up again.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nightMode = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMode != lastNightMode) {
            lastNightMode = nightMode
            enableEdgeToEdge()
        }
    }

    // Volume keys reach the activity: neither the WebView nor Compose uses them.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val next = volumeDirection(keyCode) ?: return super.onKeyDown(keyCode, event)
        val turn = volumePageTurn ?: return super.onKeyDown(keyCode, event)
        // One page per press: holding the button doesn't race through the book.
        if (event.repeatCount == 0) turn(next)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (volumeDirection(keyCode) != null && volumePageTurn != null) true else super.onKeyUp(keyCode, event)

    private fun volumeDirection(keyCode: Int): Boolean? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_DOWN -> true
        KeyEvent.KEYCODE_VOLUME_UP -> false
        else -> null
    }

    /** The browser, after the reader allowed Honmani on AniList; true if it was that. */
    private fun backFromAniList(intent: Intent?): Boolean {
        val address = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return false
        if (!address.startsWith(MangaTracking.RETURN_ADDRESS)) return false
        (application as HonmaniApplication).container.mangaTracking.returned(address)
        return true
    }

    /** Another app opened or shared a book while Honmani was running (one task: `singleTask`). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val container = (application as HonmaniApplication).container
        if (!backFromAniList(intent)) container.openedBooks.receive(intent)
        container.searchRequests.receive(intent)
    }
}

/** Runs [action] on the main looper strictly after [view] completes its first draw pass. */
private fun runAfterFirstDraw(view: View, action: () -> Unit) {
    val listener = object : ViewTreeObserver.OnDrawListener {
        private var fired = false

        override fun onDraw() {
            if (fired) return
            fired = true
            view.post {
                if (view.viewTreeObserver.isAlive) {
                    view.viewTreeObserver.removeOnDrawListener(this)
                }
                action()
            }
        }
    }
    view.viewTreeObserver.addOnDrawListener(listener)
}

/** "Search" in the launcher's menu of the app icon: Words with the search field focused. */
private fun addSearchShortcut(context: Context) {
    val shortcut = ShortcutInfoCompat.Builder(context, "search")
        .setShortLabel(context.getString(R.string.shortcut_search))
        .setLongLabel(context.getString(R.string.shortcut_search_long))
        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_search))
        .setIntent(Intent(context, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_SEARCH))
        .build()
    try {
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    } catch (e: RuntimeException) {
        // A launcher's rate limit or a missing shortcut service: the app works without it.
        android.util.Log.w("Honmani", "Adding the search shortcut failed", e)
    }
}

/** "Review" in the launcher's menu of the app icon: the review screen. */
private fun addReviewShortcut(context: Context) {
    val shortcut = ShortcutInfoCompat.Builder(context, "review")
        .setShortLabel(context.getString(R.string.shortcut_review))
        .setLongLabel(context.getString(R.string.shortcut_review_long))
        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_review))
        .setIntent(Intent(context, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_REVIEW))
        .build()
    try {
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    } catch (e: RuntimeException) {
        android.util.Log.w("Honmani", "Adding the review shortcut failed", e)
    }
}
