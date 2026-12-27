package app.honmani.reader.ui.theme

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.ui.reader.findActivity

/** Whether the status and navigation bar icons are dark over the app's own screens: in light mode, and always in E-ink mode. */
fun darkBarIcons(uiMode: Int, eInk: Boolean): Boolean =
    eInk || uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES

/** Keeps the bar icons readable when E-ink mode makes the app light on a phone in dark mode. */
@Composable
fun AppBarIcons() {
    val eInk by LocalHonmaniContainer.current.appearanceSettings.eInk.collectAsStateWithLifecycle()
    val uiMode = LocalConfiguration.current.uiMode
    val view = LocalView.current
    LaunchedEffect(view, eInk, uiMode) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = darkBarIcons(uiMode, eInk)
        controller.isAppearanceLightNavigationBars = darkBarIcons(uiMode, eInk)
    }
}
