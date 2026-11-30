package sh.kettu.android.theme

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ColorThemesTest {

    @Test
    fun parsesAllThemeKeysAndFallsBackToDefault() {
        val expectedKeys = listOf(
            "default",
            "paper",
            "catppuccin",
            "gruvbox",
            "nord",
            "rose-pine",
            "solarized",
            "tokyo-night",
        )
        assertEquals(expectedKeys, KettuColorTheme.entries.map { it.key })
        assertEquals(expectedKeys.size, KettuColorTheme.entries.map { it.key }.distinct().size)

        KettuColorTheme.entries.forEach { theme ->
            assertEquals(theme, KettuColorTheme.fromKey(theme.key))
        }
        assertEquals(KettuColorTheme.Default, KettuColorTheme.fromKey(null))
        assertEquals(KettuColorTheme.Default, KettuColorTheme.fromKey("non-existent"))
    }

    @Test
    fun defaultThemeMatchesBuiltInLightAndDarkPalettes() {
        assertEquals(LightKettuColors, KettuColorTheme.Default.colors(isDark = false))
        assertEquals(DarkKettuColors, KettuColorTheme.Default.colors(isDark = true))
    }

    @Test
    fun everyThemeProvidesValidPairedLightAndDarkPalettes() {
        KettuColorTheme.entries.forEach { theme ->
            val light = theme.colors(isDark = false)
            val dark = theme.colors(isDark = true)

            assertFalse(light.isDark, "${theme.key} light palette must have isDark = false")
            assertTrue(dark.isDark, "${theme.key} dark palette must have isDark = true")
            assertNotEquals(light.app, dark.app, "${theme.key} light and dark app backgrounds must differ")
            assertNotEquals(light.app, light.ink, "${theme.key} light ink must contrast with app bg")
            assertNotEquals(dark.app, dark.ink, "${theme.key} dark ink must contrast with app bg")
            assertNotEquals(light.desk, light.card, "${theme.key} light desk and card should be visually distinct")
            assertNotEquals(dark.desk, dark.card, "${theme.key} dark desk and card should be visually distinct")

            listOf(light, dark).forEach { palette ->
                assertEquals(5, palette.activity.size, "${theme.key} activity heatmap needs 5 levels")
                assertEquals(6, palette.chartSeries.size, "${theme.key} chartSeries needs 6 colors")
                assertEquals(6, palette.series.size, "${theme.key} series needs 6 colors")
                assertEquals(5, palette.share.size, "${theme.key} share ramp needs 5 colors")
                assertEquals(5, palette.tokenParts.size, "${theme.key} tokenParts needs 5 colors")
                assertEquals(7, palette.contextSources.size, "${theme.key} contextSources needs 7 colors")
            }

            assertTrue(theme.localizedName(isZh = true).isNotBlank())
            assertTrue(theme.localizedName(isZh = false).isNotBlank())
        }
    }
}
