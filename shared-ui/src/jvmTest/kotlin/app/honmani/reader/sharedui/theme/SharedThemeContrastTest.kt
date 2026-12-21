package app.honmani.reader.sharedui.theme

import androidx.compose.ui.graphics.Color
import app.honmani.reader.data.settings.Accent
import app.honmani.reader.data.settings.customAccentColor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedThemeContrastTest {
    @Test
    fun lightAndDarkAccentSchemesMeetWcagAA() {
        val accents = Accent.entries.mapNotNull { it.color?.let(::Color) } +
            listOf(0f, 45f, 90f, 150f, 210f, 270f, 330f).map { Color(customAccentColor(it)) }

        for (accent in accents) {
            for (dark in listOf(false, true)) {
                val scheme = accentColorScheme(accent, darkTheme = dark)
                val primaryOnBg = contrastRatio(scheme.primary, scheme.background)
                val onPrimary = contrastRatio(scheme.onPrimary, scheme.primary)
                val onSurface = contrastRatio(scheme.onSurface, scheme.surface)
                val onSurfaceVariant = contrastRatio(scheme.onSurfaceVariant, scheme.surface)
                val onContainer = contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer)

                assertTrue("primary/background contrast $primaryOnBg < 4.5 (dark=$dark)", primaryOnBg >= 4.5f)
                assertTrue("onPrimary/primary contrast $onPrimary < 4.5 (dark=$dark)", onPrimary >= 4.5f)
                assertTrue("onSurface/surface contrast $onSurface < 4.5 (dark=$dark)", onSurface >= 4.5f)
                assertTrue("onSurfaceVariant/surface contrast $onSurfaceVariant < 4.5 (dark=$dark)", onSurfaceVariant >= 4.5f)
                assertTrue("onPrimaryContainer/primaryContainer contrast $onContainer < 4.5 (dark=$dark)", onContainer >= 4.5f)
            }
        }
    }

    @Test
    fun eInkSchemesMeetWcagAA() {
        for (dark in listOf(false, true)) {
            val scheme = eInkColorScheme(darkTheme = dark)
            assertTrue(contrastRatio(scheme.primary, scheme.background) >= 4.5f)
            assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSurface, scheme.surface) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 4.5f)
            assertTrue(contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f)
            assertTrue(contrastRatio(scheme.onError, scheme.error) >= 4.5f)
        }
    }

    @Test
    fun motionRespectsEInkAndSystemAnimatorScale() {
        assertTrue(motionEnabled(eInk = false, animatorScale = 1f, setting = true))
        assertFalse(motionEnabled(eInk = true, animatorScale = 1f, setting = true))
        assertFalse(motionEnabled(eInk = false, animatorScale = 0f, setting = true))
        assertFalse(motionEnabled(eInk = false, animatorScale = 1f, setting = false))
    }
}
