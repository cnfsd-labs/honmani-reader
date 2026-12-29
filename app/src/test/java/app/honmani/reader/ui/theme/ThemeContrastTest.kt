package app.honmani.reader.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.customAccentColor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private val presets = Accent.entries.mapNotNull { accent -> accent.color?.let { accent to Color(it) } }
    private val customHues = (0 until 360 step 5).map { Color(customAccentColor(it.toFloat())) }

    private val cases = presets.map { (accent, color) -> accent.name to color } +
        customHues.mapIndexed { i, color -> "hue ${i * 5}" to color }

    @Test
    fun lightTheme_labelOnPrimary_reaches4point5() {
        for ((name, color) in cases) {
            val scheme = accentColorScheme(color, darkTheme = false)
            val ratio = contrastRatio(scheme.onPrimary, scheme.primary)
            assertTrue("$name: $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun lightTheme_primaryAsTextOnBackground_reaches4point5() {
        for ((name, color) in cases) {
            val scheme = accentColorScheme(color, darkTheme = false)
            val ratio = contrastRatio(scheme.primary, lightColorScheme().background)
            assertTrue("$name: $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun darkTheme_labelOnPrimaryAndPrimaryAsText_reach4point5() {
        for ((name, color) in cases) {
            val scheme = accentColorScheme(color, darkTheme = true)
            val label = contrastRatio(scheme.onPrimary, scheme.primary)
            val text = contrastRatio(scheme.primary, darkColorScheme().background)
            val onSchemeBg = contrastRatio(scheme.primary, scheme.background)
            assertTrue("$name label: $label", label >= 4.5f)
            assertTrue("$name text: $text", text >= 4.5f)
            assertTrue("$name on scheme bg: $onSchemeBg", onSchemeBg >= 4.5f)
        }
    }

    @Test
    fun lightTheme_primaryAsTextOnSchemeBackground_reaches4point5() {
        for ((name, color) in cases) {
            val scheme = accentColorScheme(color, darkTheme = false)
            val ratio = contrastRatio(scheme.primary, scheme.background)
            assertTrue("$name: $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun onlyRedLikeAccentsGiveUpTheirPlaceForGotIt() {
        for (dark in listOf(false, true)) {
            fun wrong(argb: Long) = accentLooksWrong(accentColorScheme(Color(argb), dark))
            assertTrue(wrong(0xFFE53935))
            assertTrue(wrong(0xFFD81B60))
            for (other in listOf(0xFF7C4DFF, 0xFF1E88E5, 0xFF43A047, 0xFF00897B, 0xFFFDD835, 0xFF808080)) assertFalse("$other", wrong(other))
        }
    }

    @Test
    fun eInkSchemes_reach4point5() {
        for (dark in listOf(false, true)) {
            val scheme = eInkColorScheme(dark)
            assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(contrastRatio(scheme.primary, scheme.background) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSurface, scheme.surface) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 4.5f)
        }
    }
}
