package app.honmani.reader.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.collectAsState
import app.honmani.reader.sharedui.platform.HonmaniContainer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.customAccentColor
import app.honmani.reader.sharedui.platform.platformDynamicColorScheme
import app.honmani.reader.sharedui.platform.rememberPlatformAnimatorScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Whether E-ink mode is active: monochrome palette, no gradients, still indicators. */
val LocalEInk = staticCompositionLocalOf { false }

/**
 * The books' colours, also while the app shows manga's own: the book page keeps them, as a book may wait behind
 * the library and its marks would all be redrawn.
 */
val LocalBookColors = staticCompositionLocalOf<ColorScheme> { error("No HonmaniTheme") }

private val JAPANESE_LOCALE = LocaleList("ja-JP")

/** Marks Japanese text so the system picks Japanese kanji forms rather than Simplified Chinese fallbacks. */
fun TextStyle.ja(): TextStyle = copy(localeList = JAPANESE_LOCALE)

private val HonmaniShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HonmaniTheme(
    accent: Accent = Accent.DEFAULT,
    customHue: Float = 0f,
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** Manga's own accent and its custom hue, or null when it shares [accent]. */
    mangaAccent: Pair<Accent, Float>? = null,
    /** Whether manga is on screen: its accent shows, if it has one. */
    manga: Boolean = false,
    /** Whether that change fades; not when a book opens, which must not wait for it. */
    fadeAccent: Boolean = true,
    eInk: Boolean = false,
    animations: Boolean = true,
    content: @Composable () -> Unit,
) {
    val books = colorSchemeOf(accent, customHue, darkTheme, eInk)
    val animationsOn = motionEnabled(eInk, rememberPlatformAnimatorScale(), animations)
    // A picture of the screen in its old colours fades out over the new ones: fading the colours themselves
    // composed the whole screen anew at every step and dropped frames.
    val mangaTarget = manga && mangaAccent != null
    var mangaColors by remember { mutableStateOf(mangaTarget) }
    val fade = remember { ScreenFade() }
    val layer = rememberGraphicsLayer()
    val currentFades by rememberUpdatedState(fadeAccent && animationsOn)
    LaunchedEffect(mangaTarget) {
        if (mangaTarget == mangaColors) return@LaunchedEffect
        try {
            if (currentFades) fade.capture(layer)
            mangaColors = mangaTarget
            fade.fadeOut()
        } finally {
            fade.clear()
        }
    }
    val colorScheme = if (mangaColors && mangaAccent != null) {
        colorSchemeOf(mangaAccent.first, mangaAccent.second, darkTheme, eInk)
    } else {
        books
    }
    CompositionLocalProvider(
        LocalMotionEnabled provides animationsOn,
        LocalEInk provides eInk,
        LocalBookColors provides books,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = HonmaniShapes,
        ) {
            Box(modifier = Modifier.drawWithContent { with(fade) { drawFading(layer) } }, propagateMinConstraints = true) { content() }
        }
    }
}

/** What lies over a page in the page's own light or dark: a dark panel over a white page glares, and the other way round. */
@Composable
fun PageTheme(container: HonmaniContainer, background: Color?, content: @Composable () -> Unit) {
    val here = MaterialTheme.colorScheme
    val dark = background?.let { it.luminance() < 0.5f }
    if (dark == null || LocalEInk.current || dark == here.surface.luminance() < 0.5f) {
        content()
        return
    }
    val accent by container.appearanceSettings.accent.collectAsState()
    val hue by container.appearanceSettings.customHue.collectAsState()
    MaterialTheme(colorScheme = colorSchemeOf(accent, hue, dark, eInk = false), shapes = HonmaniShapes) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
    }
}

@Composable
private fun colorSchemeOf(accent: Accent, customHue: Float, darkTheme: Boolean, eInk: Boolean): ColorScheme {
    val color = if (accent == Accent.CUSTOM) customAccentColor(customHue) else accent.color
    val dynamicScheme = if (!eInk && color == null) platformDynamicColorScheme(darkTheme) else null
    return dynamicScheme ?: remember(color, darkTheme, eInk) {
        if (eInk) eInkColorScheme(darkTheme) else accentColorScheme(Color(color ?: Accent.DEFAULT.color!!), darkTheme)
    }
}

/** The screen as it was, drawn over the new one while it fades out. */
private class ScreenFade {
    private var capturing by mutableStateOf(false)
    private var recorded: CompletableDeferred<Unit>? = null
    private var picture by mutableStateOf<ImageBitmap?>(null)
    private val alpha = Animatable(1f)

    suspend fun capture(layer: GraphicsLayer) {
        val done = CompletableDeferred<Unit>()
        recorded = done
        capturing = true
        picture = try {
            // Nothing is drawn while the app is in the background: then the colours just change.
            withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
                done.await()
                layer.toImageBitmap()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            capturing = false
        }
        alpha.snapTo(1f)
    }

    suspend fun fadeOut() {
        if (picture == null) return
        // The first frame in the new colours takes longest: the fade starts after it.
        withFrameNanos {}
        withFrameNanos {}
        alpha.animateTo(0f, tween(ACCENT_FADE_MS))
    }

    fun clear() {
        picture = null
    }

    fun ContentDrawScope.drawFading(layer: GraphicsLayer) {
        if (capturing && size.minDimension >= 1f) {
            layer.record { this@drawFading.drawContent() }
            drawLayer(layer)
            recorded?.complete(Unit)
        } else {
            drawContent()
        }
        picture?.let { drawImage(it, alpha = alpha.value) }
    }
}

/**
 * A colour scheme around one accent colour: buttons, the selected tab, chips and progress bars use
 * it; the neutral surfaces carry a subtle hint of the accent's hue instead of Material's lilac.
 */
fun accentColorScheme(accent: Color, darkTheme: Boolean): ColorScheme {
    val hue = hueOf(accent)
    return if (darkTheme) {
        // Lighter on dark backgrounds until the accent as text reads at 4.5:1; the label on it is
        // black or white, whichever contrasts more (always at least 4.5:1).
        val accent = lightenForDarkBackground(accent)
        val onAccent = readableOn(accent)
        val container = lerp(accent, Color.Black, 0.55f)
        val onContainer = lerp(accent, Color.White, 0.8f)
        val bg = Color.hsl(hue, 0.12f, 0.075f)
        val inverseBg = Color.hsl(hue, 0.10f, 0.90f)
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = container,
            onPrimaryContainer = onContainer,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = container,
            onSecondaryContainer = onContainer,
            tertiary = accent,
            onTertiary = onAccent,
            background = bg,
            surface = bg,
            surfaceContainerLowest = Color.hsl(hue, 0.12f, 0.055f),
            surfaceContainerLow = Color.hsl(hue, 0.12f, 0.105f),
            surfaceContainer = Color.hsl(hue, 0.12f, 0.125f),
            surfaceContainerHigh = Color.hsl(hue, 0.12f, 0.155f),
            surfaceContainerHighest = Color.hsl(hue, 0.12f, 0.19f),
            surfaceVariant = Color.hsl(hue, 0.12f, 0.25f),
            onSurfaceVariant = Color.hsl(hue, 0.08f, 0.78f),
            outline = Color.hsl(hue, 0.08f, 0.56f),
            outlineVariant = Color.hsl(hue, 0.10f, 0.28f),
            inverseSurface = inverseBg,
            inverseOnSurface = Color.hsl(hue, 0.12f, 0.12f),
            inversePrimary = darkenForWhiteText(accent),
        )
    } else {
        // Darker on light backgrounds until white text on it (and it as text on the page) reads at 4.5:1.
        val primary = darkenForWhiteText(accent)
        val onPrimary = readableOn(primary)
        val container = lerp(accent, Color.White, 0.8f)
        val onContainer = lerp(accent, Color.Black, 0.6f)
        val bg = Color.hsl(hue, 0.14f, 0.985f)
        val inverseBg = Color.hsl(hue, 0.12f, 0.16f)
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = container,
            onPrimaryContainer = onContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = container,
            onSecondaryContainer = onContainer,
            tertiary = primary,
            onTertiary = onPrimary,
            background = bg,
            surface = bg,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color.hsl(hue, 0.14f, 0.965f),
            surfaceContainer = Color.hsl(hue, 0.14f, 0.945f),
            surfaceContainerHigh = Color.hsl(hue, 0.14f, 0.925f),
            surfaceContainerHighest = Color.hsl(hue, 0.14f, 0.90f),
            surfaceVariant = Color.hsl(hue, 0.15f, 0.905f),
            onSurfaceVariant = Color.hsl(hue, 0.08f, 0.30f),
            outline = Color.hsl(hue, 0.08f, 0.46f),
            outlineVariant = Color.hsl(hue, 0.10f, 0.78f),
            inverseSurface = inverseBg,
            inverseOnSurface = Color.hsl(hue, 0.10f, 0.95f),
            inversePrimary = lightenForDarkBackground(accent),
        )
    }
}

/** High-contrast monochrome scheme for E-ink screens: crisp edges, no chromatic tinting. */
fun eInkColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) {
    darkColorScheme(
        primary = Color.White,
        onPrimary = Color.Black,
        primaryContainer = Color(0xFF242424),
        onPrimaryContainer = Color.White,
        secondary = Color.White,
        onSecondary = Color.Black,
        secondaryContainer = Color(0xFF242424),
        onSecondaryContainer = Color.White,
        tertiary = Color.White,
        onTertiary = Color.Black,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
        surfaceVariant = Color(0xFF242424),
        onSurfaceVariant = Color(0xFFD0D0D0),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF101010),
        surfaceContainer = Color(0xFF181818),
        surfaceContainerHigh = Color(0xFF202020),
        surfaceContainerHighest = Color(0xFF2B2B2B),
        outline = Color(0xFFBBBBBB),
        outlineVariant = Color(0xFF666666),
        inverseSurface = Color.White,
        inverseOnSurface = Color.Black,
        inversePrimary = Color.Black,
        error = Color.White,
        onError = Color.Black,
        errorContainer = Color(0xFF2B2B2B),
        onErrorContainer = Color.White,
    )
} else {
    lightColorScheme(
        primary = Color.Black,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE6E6E6),
        onPrimaryContainer = Color.Black,
        secondary = Color.Black,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE6E6E6),
        onSecondaryContainer = Color.Black,
        tertiary = Color.Black,
        onTertiary = Color.White,
        background = Color.White,
        onBackground = Color.Black,
        surface = Color.White,
        onSurface = Color.Black,
        surfaceVariant = Color(0xFFE6E6E6),
        onSurfaceVariant = Color(0xFF333333),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F7F7),
        surfaceContainer = Color(0xFFF0F0F0),
        surfaceContainerHigh = Color(0xFFE8E8E8),
        surfaceContainerHighest = Color(0xFFDDDDDD),
        outline = Color(0xFF444444),
        outlineVariant = Color(0xFF888888),
        inverseSurface = Color.Black,
        inverseOnSurface = Color.White,
        inversePrimary = Color.White,
        error = Color.Black,
        onError = Color.White,
        errorContainer = Color(0xFFE0E0E0),
        onErrorContainer = Color.Black,
    )
}

/** Hue angle of [color] in degrees (0..360), pure Kotlin so JVM unit tests need no Android stub. */
internal fun hueOf(color: Color): Float {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    val delta = max - min
    if (delta < 1e-5f) return 0f
    val raw = when (max) {
        color.red -> ((color.green - color.blue) / delta) % 6f
        color.green -> (color.blue - color.red) / delta + 2f
        else -> (color.red - color.green) / delta + 4f
    }
    return ((raw * 60f) + 360f) % 360f
}

/** WCAG contrast ratio of two opaque colours, 1 to 21. */
fun contrastRatio(a: Color, b: Color): Float {
    val l1 = a.luminance()
    val l2 = b.luminance()
    return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
}

/** Black or white, whichever has the higher contrast against [background]. */
fun readableOn(background: Color): Color =
    if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) Color.White else Color.Black

/** [accent] mixed toward white in 5 % steps until it has a contrast of 4.5:1 against the dark background. */
fun lightenForDarkBackground(accent: Color): Color {
    val background = darkColorScheme().background
    var amount = 0f
    var color = accent
    while (contrastRatio(color, background) < MIN_TEXT_CONTRAST && amount < 1f) {
        amount += 0.05f
        color = lerp(accent, Color.White, amount)
    }
    return color
}

/**
 * [accent] mixed toward black in 5 % steps, starting at 15 %, until it has a contrast of 4.5:1 against white
 * (button labels) and the light background (as text).
 */
fun darkenForWhiteText(accent: Color): Color {
    val background = lightColorScheme().background
    var amount = 0.15f
    var color = lerp(accent, Color.Black, amount)
    while (
        (contrastRatio(Color.White, color) < MIN_TEXT_CONTRAST || contrastRatio(color, background) < MIN_TEXT_CONTRAST) &&
        amount < 1f
    ) {
        amount += 0.05f
        color = lerp(accent, Color.Black, amount)
    }
    return color
}

private const val ACCENT_FADE_MS = 250

private const val CAPTURE_TIMEOUT_MS = 300L

private const val MIN_TEXT_CONTRAST = 4.5f
