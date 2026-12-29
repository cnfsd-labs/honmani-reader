package app.honmani.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.platform.HonmaniContainer

/**
 * [HonmaniTheme] as Settings → Appearance says. With an own colour for manga, that one shows while manga is read
 * and, at home (Words, Progress and Settings too), while the library's manga side is the one last open.
 */
@Composable
fun HonmaniAppTheme(container: HonmaniContainer, content: @Composable () -> Unit) {
    val appearance = container.appearanceSettings
    val accent by appearance.accent.collectAsStateWithLifecycle()
    val customHue by appearance.customHue.collectAsStateWithLifecycle()
    val mangaAccentOn by appearance.mangaAccentOn.collectAsStateWithLifecycle()
    val mangaAccent by appearance.mangaAccent.collectAsStateWithLifecycle()
    val mangaCustomHue by appearance.mangaCustomHue.collectAsStateWithLifecycle()
    val shelf by container.mangaShelfSettings.open.collectAsStateWithLifecycle()
    val tinted by container.mangaShelfSettings.tinted.collectAsStateWithLifecycle()
    val reading by container.mangaShelfSettings.reading.collectAsStateWithLifecycle()
    val eInk by appearance.eInk.collectAsStateWithLifecycle()
    val animations by appearance.animations.collectAsStateWithLifecycle()
    HonmaniTheme(
        accent = accent,
        customHue = customHue,
        mangaAccent = if (mangaAccentOn) mangaAccent to mangaCustomHue else null,
        manga = reading ?: tinted,
        // Not while the library slides: a still picture of the old page would lie over the moving one.
        fadeAccent = reading == null && tinted == shelf,
        // Large black areas flash and leave shadows on E-ink: light, also on a phone in dark mode.
        darkTheme = isSystemInDarkTheme() && !eInk,
        eInk = eInk,
        animations = animations,
        content = content,
    )
}

/** Tells [HonmaniAppTheme] what is on screen: [manga] (true), a book (false) or neither (null). */
@Composable
fun ReadingEffect(container: HonmaniContainer, manga: Boolean?) {
    LaunchedEffect(manga) { container.mangaShelfSettings.setReading(manga) }
    DisposableEffect(Unit) { onDispose { container.mangaShelfSettings.setReading(null) } }
}
