package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.honmani.reader.ui.anki.AnkiProblemNotice
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** A text outside a composable. Read from the app's own resources at once, as `stringResource` does. */
fun textOf(text: StringResource, vararg args: Any): String = runBlocking { getString(text, *args) }

fun pluralOf(text: PluralStringResource, quantity: Int, vararg args: Any): String = runBlocking { getPluralString(text, quantity, *args) }

/**
 * Tells the reader something: a short message over whatever is on screen, or a dialog for a problem
 * with their own Anki note type. Without [actions] (no window to show it in) that is a message too.
 */
class Messages(private val container: HonmaniContainer, private val actions: PlatformActions? = null) {
    fun show(text: String) = container.showMessage(text)

    /** False if there is no window for the dialog. */
    fun problem(notice: AnkiProblemNotice): Boolean {
        actions?.ankiProblem?.value = notice
        return actions != null
    }
}

@Composable
fun rememberMessages(): Messages {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    return remember(container, actions) { Messages(container, actions) }
}
