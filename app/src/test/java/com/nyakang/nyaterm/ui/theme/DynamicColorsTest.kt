package com.nyakang.nyaterm.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.materialkolor.dynamiccolor.ColorSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicColorsTest {
    @Test
    fun allPersistedPalettesGenerateReadableLightAndDarkSchemes() {
        // Exercises the actual Utilities runtime for every selectable combination;
        // compilation alone did not catch the old Compose adapter's ABI mismatch.
        for (style in PaletteStyle.entries) {
            for (spec in supportedColorSpecs) {
                for (dark in listOf(false, true)) {
                    val colors = nyaTermDynamicColorScheme(0xFF2196F3.toInt(), dark, style, spec)
                    val label = "$style / $spec / dark=$dark"
                    assertTrue(label, contrast(colors.onSurface, colors.surface) >= 4.5f)
                    assertTrue(label, contrast(colors.onPrimary, colors.primary) >= 4.5f)
                    assertNotEquals(label, Color.Unspecified, colors.primaryFixed)
                    assertEquals(label, 1f, colors.surface.alpha, 0f)
                    assertEquals(label, dark, colors.surface.luminance() < 0.5f)
                }
            }
        }
    }

    @Test
    fun seedChangesTheAccent() {
        val blue = nyaTermDynamicColorScheme(
            0xFF2196F3.toInt(), false, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2025,
        )
        val red = nyaTermDynamicColorScheme(
            0xFFFF0000.toInt(), false, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2025,
        )
        assertNotEquals(blue.primary, red.primary)
    }

    @Test
    fun amoledKeepsBlackSurfacesAndWhiteTextWithoutChangingTheAccent() {
        val regular = nyaTermDynamicColorScheme(
            0xFF2196F3.toInt(), true, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2025,
        )
        val amoled = nyaTermDynamicColorScheme(
            0xFF2196F3.toInt(), true, PaletteStyle.TonalSpot, ColorSpec.SpecVersion.SPEC_2025,
            isAmoled = true,
        )
        assertEquals(regular.primary, amoled.primary)
        assertEquals(Color.Black, amoled.background)
        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.Black, amoled.surfaceContainer)
        assertEquals(Color.White, amoled.onSurface)
        assertEquals(Color.White, amoled.onBackground)
    }

    private fun contrast(a: Color, b: Color): Float {
        val lighter = maxOf(a.luminance(), b.luminance())
        val darker = minOf(a.luminance(), b.luminance())
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
