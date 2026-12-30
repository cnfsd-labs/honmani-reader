package app.honmani.reader.ui.lookup

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.core.content.IntentCompat
import app.honmani.reader.AndroidPlatformActions
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.HonmaniActivity
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.ui.anki.AnkiProblemDialog
import app.honmani.reader.ui.anki.RecordingsOffer
import app.honmani.reader.ui.reader.LocalExampleSentences
import app.honmani.reader.ui.search.SearchRequests
import app.honmani.reader.ui.theme.AppBarIcons
import app.honmani.reader.ui.theme.HonmaniAppTheme

/**
 * Looks up words outside a book, over whatever was on screen: text selected in another app
 * ("Honmani" in its selection menu), text shared to Honmani, or a word typed in (from Words).
 * A picture shared to Honmani (a screenshot) shows its text to tap. A text file shared to Honmani
 * is a book: it goes on to the library.
 */
class LookupActivity : ComponentActivity() {
    /** Made once in [onCreate]: it registers for results, which Android allows only there. */
    private lateinit var actions: AndroidPlatformActions

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        actions = AndroidPlatformActions(this)
        show()
    }

    /** Shows what the intent asks for. */
    private fun show() {
        val shared = sharedFile(intent)
        val picture = shared?.takeIf { intent.type.orEmpty().startsWith("image/") }
        if (shared != null && picture == null) {
            forwardBook(shared)
            finish()
            return
        }
        val text = textOf(intent)
        val container = (application as HonmaniApplication).container
        setContent {
            HonmaniAppTheme(container) {
                CompositionLocalProvider(
                    LocalExampleSentences provides container.exampleSentences,
                    LocalHonmaniContainer provides container,
                    LocalPlatformActions provides actions,
                ) {
                    val openDictionaries = {
                        startActivity(Intent(this, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_DICTIONARIES))
                        finish()
                    }
                    AppBarIcons()
                    // Another text or picture starts afresh, see onNewIntent.
                    key(text, picture) {
                        if (picture != null) {
                            PictureLookupScreen(load = { read(picture) }, onDone = ::finish, onOpenDictionaries = openDictionaries)
                        } else {
                            LookupScreen(
                                initialText = text,
                                onDone = ::finish,
                                onOpenDictionaries = openDictionaries,
                                preview = isPreview(intent),
                            )
                        }
                    }
                    RecordingsOffer()
                    AnkiProblemDialog(onOpenCardSettings = {
                        startActivity(Intent(this, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_ANKI_SETTINGS))
                        finish()
                    })
                }
            }
        }
    }

    /** Another text while this window is still there (an app that starts it as a new task): shows that one. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show()
    }

    private fun sharedFile(intent: Intent?): Uri? =
        intent?.takeIf { it.action == Intent.ACTION_SEND }
            ?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) }

    private fun read(picture: Uri): ByteArray? =
        applicationContext.contentResolver.openInputStream(picture)?.use { it.readBytes() }?.let(PhotoRotation::upright)

    /** Hands a shared text file to the library, with this activity's permission to read it. */
    private fun forwardBook(file: Uri) {
        startActivity(
            Intent(this, HonmaniActivity::class.java)
                .setAction(Intent.ACTION_SEND)
                .setType(intent.type ?: "text/plain")
                .putExtra(Intent.EXTRA_STREAM, file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    companion object {
        /**
         * Set (true) when the lookup is a peek at a word from a list, not reading: it records
         * nothing, so the word does not become one the reader is learning. Anki and the star in
         * the panel still act, and save the word, when pressed.
         */
        const val EXTRA_PREVIEW = "app.honmani.reader.PREVIEW"

        fun isPreview(intent: Intent?): Boolean = intent?.getBooleanExtra(EXTRA_PREVIEW, false) == true

        /** The text to look up: selected in another app, shared, or none (type a word). */
        fun textOf(intent: Intent?): String {
            val text = when (intent?.action) {
                Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                else -> null
            }
            return text?.toString()?.trim()?.take(MAX_TEXT).orEmpty()
        }

        /** Like the sentence a tap in a book sends. */
        const val MAX_TEXT = 400
    }
}
