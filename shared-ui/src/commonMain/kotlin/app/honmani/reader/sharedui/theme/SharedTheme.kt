package app.honmani.reader.sharedui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.customAccentColor
import app.honmani.reader.sharedui.platform.LocalSharedEInk
import app.honmani.reader.sharedui.platform.LocalSharedMotionEnabled
import app.honmani.reader.sharedui.platform.platformDynamicColorScheme
import app.honmani.reader.sharedui.platform.rememberPlatformAnimatorScale

private val JAPANESE_LOCALE = LocaleList("ja-JP")

/** Marks Japanese text so platforms pick Japanese kanji forms rather than Chinese fallbacks. */
fun TextStyle.ja(): TextStyle = copy(localeList = JAPANESE_LOCALE)

private val SharedHonmaniShapes = Shapes(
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
    eInk: Boolean = false,
    animations: Boolean = true,
    content: @Composable () -> Unit,
) {
    val color = if (accent == Accent.CUSTOM) customAccentColor(customHue) else accent.color
    val dynamicScheme = if (!eInk && color == null) platformDynamicColorScheme(darkTheme) else null
    val colorScheme = when {
        eInk -> eInkColorScheme(darkTheme)
        color != null -> accentColorScheme(Color(color), darkTheme)
        dynamicScheme != null -> dynamicScheme
        else -> accentColorScheme(Color(Accent.DEFAULT.color!!), darkTheme)
    }
    val animationsOn = motionEnabled(eInk, rememberPlatformAnimatorScale(), animations)
    CompositionLocalProvider(
        LocalSharedMotionEnabled provides animationsOn,
        LocalSharedEInk provides eInk,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = SharedHonmaniShapes,
            content = content,
        )
    }
}

/**
 * A colour scheme around one accent colour: buttons, the selected tab, chips and progress bars use
 * it; the neutral surfaces carry a subtle hint of the accent's hue.
 */
fun accentColorScheme(accent: Color, darkTheme: Boolean): ColorScheme {
    val hue = hueOf(accent)
    return if (darkTheme) {
        val bg = Color.hsl(hue, 0.12f, 0.075f)
        val primary = lightenForDarkBackground(accent)
        val onPrimary = readableOn(primary)
        val container = lerp(primary, Color.Black, 0.55f)
        val onContainer = lerp(primary, Color.White, 0.85f)
        val inverseBg = Color.hsl(hue, 0.10f, 0.90f)
        darkColorScheme(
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
        val primary = darkenForWhiteText(accent)
        val onPrimary = readableOn(primary)
        val container = lerp(accent, Color.White, 0.82f)
        val onContainer = lerp(accent, Color.Black, 0.72f)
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

/** Hue angle of [color] in degrees (0..360), pure Kotlin so JVM unit tests need no stubs. */
private fun hueOf(color: Color): Float {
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

/** [accent] mixed toward white in 5% steps until it has a contrast of 4.5:1 against the dark background. */
fun lightenForDarkBackground(accent: Color): Color {
    val background = darkColorScheme().background
    var amount = 0f
    var color = accent
    while (contrastRatio(color, background) < MIN_TEXT_CONTRAST && amount < 1f) {
        amount += 0.05f
        color = lerp(accent, Color.White, amount.coerceAtMost(1f))
    }
    return color
}

/**
 * [accent] mixed toward black in 5% steps, starting at 15%, until it has a contrast of 4.5:1 against white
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
        color = lerp(accent, Color.Black, amount.coerceAtMost(1f))
    }
    return color
}

/**
 * Animations are on unless the Appearance switch is off, E-ink mode is on or the system's animator
 * duration scale is 0.
 */
fun motionEnabled(eInk: Boolean, animatorScale: Float, setting: Boolean = true): Boolean =
    setting && !eInk && animatorScale > 0f

/** A calm spring (no overshoot) for values; a jump when animations are off. */
@Composable
fun <T> motionSpring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMediumLow,
): FiniteAnimationSpec<T> =
    if (LocalSharedMotionEnabled.current) spring(dampingRatio, stiffness) else snap()

/** Spatial movement (sheets, panels, slides, size changes): crisp settle with a touch of give. */
@Composable
fun <T> motionSpatial(): FiniteAnimationSpec<T> =
    motionSpring(dampingRatio = 0.9f, stiffness = 700f)

/** Small spatial movement (badges, floating buttons, toggles): quick settle. */
@Composable
fun <T> motionSpatialFast(): FiniteAnimationSpec<T> =
    motionSpring(dampingRatio = 0.9f, stiffness = 1400f)

/** Non-spatial effects (opacity, colour): critically damped and brisk, never overshooting. */
@Composable
fun <T> motionEffects(): FiniteAnimationSpec<T> =
    motionSpring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1600f)

/** A timed animation; a jump when animations are off. */
@Composable
fun <T> motionTween(durationMs: Int, easing: Easing = FastOutSlowInEasing): FiniteAnimationSpec<T> =
    if (LocalSharedMotionEnabled.current) tween(durationMs, easing = easing) else snap()

/**
 * A progress spinner that freezes to a still quarter-arc when [LocalSharedMotionEnabled] is off so E-ink
 * screens and reduced-motion users don't get continuous full-frame repaints.
 */
@Composable
fun MotionSpinner(
    modifier: Modifier = Modifier,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth,
) {
    if (LocalSharedMotionEnabled.current) {
        CircularProgressIndicator(modifier = modifier, strokeWidth = strokeWidth)
    } else {
        val color = MaterialTheme.colorScheme.primary
        val track = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
            modifier = Modifier
                .size(40.dp)
                .then(modifier)
                .progressSemantics(),
        ) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * An indeterminate linear progress bar that freezes to a static bar when [LocalSharedMotionEnabled]
 * is off so E-ink screens and reduced-motion users don't get continuous full-frame repaints.
 */
@Composable
fun MotionLinearProgress(modifier: Modifier = Modifier) {
    if (LocalSharedMotionEnabled.current) {
        LinearProgressIndicator(modifier = modifier)
    } else {
        val color = MaterialTheme.colorScheme.primary
        val track = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
            modifier = modifier
                .height(4.dp)
                .progressSemantics(),
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = track, cornerRadius = radius)
            drawRoundRect(
                color = color,
                size = Size(size.width * 0.35f, size.height),
                cornerRadius = radius,
            )
        }
    }
}

private const val MIN_TEXT_CONTRAST = 4.5f
