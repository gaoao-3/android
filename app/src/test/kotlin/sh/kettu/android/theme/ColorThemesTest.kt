package sh.kettu.android.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ColorThemesTest {

    @Test
    fun parsesAllThemeKeysAndFallsBackToDefault() {
        val expectedKeys = listOf(
            "dynamic",
            "custom",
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
        assertEquals(8, KettuColorTheme.staticThemes.size)
        assertFalse(KettuColorTheme.Dynamic in KettuColorTheme.staticThemes)
        assertFalse(KettuColorTheme.Custom in KettuColorTheme.staticThemes)

        KettuColorTheme.entries.forEach { theme ->
            assertEquals(theme, KettuColorTheme.fromKey(theme.key))
        }
        assertEquals(KettuColorTheme.Default, KettuColorTheme.fromKey(null))
        assertEquals(KettuColorTheme.Default, KettuColorTheme.fromKey("non-existent"))
    }

    @Test
    fun reportsDynamicColorSupportByApiLevel() {
        assertTrue(KettuColorTheme.Dynamic.isSupported(sdkInt = 31))
        assertTrue(KettuColorTheme.Dynamic.isSupported(sdkInt = 36))
        assertFalse(KettuColorTheme.Dynamic.isSupported(sdkInt = 30))
        assertTrue(KettuColorTheme.Default.isSupported(sdkInt = 26))
        assertTrue(KettuColorTheme.Catppuccin.isSupported(sdkInt = 26))
    }

    @Test
    fun projectsMaterial3DynamicTonalHierarchyIntoKettuColors() {
        val lightScheme = lightColorScheme(
            primary = Color(0xFF345CA8),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD9E2FF),
            onPrimaryContainer = Color(0xFF001945),
            secondary = Color(0xFF575E71),
            secondaryContainer = Color(0xFFDBE2F9),
            tertiary = Color(0xFF725572),
            tertiaryContainer = Color(0xFFFCD7FB),
            surface = Color(0xFFFAF8FF),
            onSurface = Color(0xFF1A1B20),
            onSurfaceVariant = Color(0xFF44464F),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF4F3FA),
            surfaceContainer = Color(0xFFEEEDF4),
            surfaceContainerHigh = Color(0xFFE8E7EF),
            surfaceContainerHighest = Color(0xFFE2E2E9),
            outline = Color(0xFF757780),
            outlineVariant = Color(0xFFC5C6D0),
            inverseSurface = Color(0xFF2F3036),
            inverseOnSurface = Color(0xFFF1F0F7),
            error = Color(0xFFBA1A1A),
            errorContainer = Color(0xFFFFDAD6),
        )
        val darkScheme = darkColorScheme(
            primary = Color(0xFFB0C6FF),
            onPrimary = Color(0xFF002D6F),
            primaryContainer = Color(0xFF15448F),
            onPrimaryContainer = Color(0xFFD9E2FF),
            secondary = Color(0xFFBFC6DC),
            secondaryContainer = Color(0xFF404659),
            tertiary = Color(0xFFDFBBDE),
            tertiaryContainer = Color(0xFF593D5A),
            surface = Color(0xFF121318),
            onSurface = Color(0xFFE2E2E9),
            onSurfaceVariant = Color(0xFFC5C6D0),
            surfaceContainerLowest = Color(0xFF0D0E13),
            surfaceContainerLow = Color(0xFF1A1B20),
            surfaceContainer = Color(0xFF1E1F25),
            surfaceContainerHigh = Color(0xFF282A2F),
            surfaceContainerHighest = Color(0xFF33353A),
            outline = Color(0xFF8F9099),
            outlineVariant = Color(0xFF44464F),
            inverseSurface = Color(0xFFE2E2E9),
            inverseOnSurface = Color(0xFF2F3036),
            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A),
        )

        val light = fromMaterialColorScheme(lightScheme, isDark = false)
        val dark = fromMaterialColorScheme(darkScheme, isDark = true)

        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertEquals(lightScheme.surfaceContainerLow, light.desk)
        assertEquals(lightScheme.surfaceContainerLowest, light.card)
        assertEquals(lightScheme.primary, light.control)
        assertEquals(lightScheme.primaryContainer, light.primaryBg)
        assertEquals(lightScheme.onPrimaryContainer, light.primaryInk)
        assertEquals(lightScheme.inverseSurface, light.toast)

        assertEquals(darkScheme.surfaceContainerLowest, dark.desk)
        assertEquals(darkScheme.surfaceContainer, dark.card)
        assertEquals(darkScheme.surfaceContainerHigh, dark.subtle)
        assertEquals(darkScheme.surfaceContainerHighest, dark.raised)
        assertEquals(darkScheme.primary, dark.control)
        assertEquals(darkScheme.tertiary, dark.merged)
        assertEquals(darkScheme.error, dark.danger)

        listOf(light, dark).forEach { palette ->
            assertEquals(5, palette.activity.size)
            assertEquals(6, palette.chartSeries.size)
            assertEquals(6, palette.series.size)
            assertEquals(5, palette.share.size)
            assertEquals(5, palette.tokenParts.size)
            assertEquals(7, palette.contextSources.size)
        }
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

    @Test
    fun parsesAndFormatsHexAndRoundTripsHsvColors() {
        assertEquals(0xFF0060E2L, parseHexColor("#0060E2"))
        assertEquals(0xFF0060E2L, parseHexColor("0060e2"))
        assertEquals(0xFFFFAA33L, parseHexColor("#FA3"))
        assertEquals(null, parseHexColor("#12345"))
        assertEquals(null, parseHexColor("ZZZZZZ"))
        assertEquals("#0060E2", formatHexColor(0xFF0060E2L))

        val original = Color(0xFFE11D48)
        val hsv = colorToHsv(original)
        val roundTripped = hsvToColor(hsv[0], hsv[1], hsv[2])
        assertEquals(colorToArgbLong(original), colorToArgbLong(roundTripped))
    }

    @Test
    fun buildsAccessibleCustomPaletteAndAppliesAdvancedThemeOptions() {
        val options = KettuThemeOptions(
            customAccentArgb = 0xFFE11D48L,
            surfaceTintStrength = 0.65f,
            contrastBoost = 0.90f,
            oledPureBlack = true,
        )
        val light = KettuColorTheme.Custom.colors(isDark = false, options = options)
        val dark = KettuColorTheme.Custom.colors(isDark = true, options = options)

        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertEquals(Color.Black, dark.app)
        assertEquals(Color.Black, dark.desk)
        assertNotEquals(Color.Black, light.app)
        assertTrue(contrastRatio(light.app, light.ink) >= 7.0f)
        assertTrue(contrastRatio(dark.app, dark.ink) >= 7.0f)

        val baseLight = KettuColorTheme.Default.colors(isDark = false)
        val overridden = KettuColorTheme.Default.colors(
            isDark = false,
            options = KettuThemeOptions(accentOverrideArgb = 0xFF16A34AL),
        )
        assertNotEquals(baseLight.control, overridden.control)
        assertNotEquals(baseLight.codeInline, overridden.codeInline)
    }

    @Test
    fun validatesFontPresetsAndFontFileHeaders() {
        KettuFontPreset.entries.forEach { preset ->
            assertEquals(preset, KettuFontPreset.fromKey(preset.key))
            assertTrue(preset.localizedName(isZh = true).isNotBlank())
            assertTrue(preset.localizedName(isZh = false).isNotBlank())
        }
        assertEquals(KettuFontPreset.System, KettuFontPreset.fromKey("unknown"))

        assertTrue(CustomFontStorage.isValidFontHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
        assertTrue(CustomFontStorage.isValidFontHeader("OTTO".toByteArray()))
        assertTrue(CustomFontStorage.isValidFontHeader("true".toByteArray()))
        assertTrue(CustomFontStorage.isValidFontHeader("ttcf".toByteArray()))
        assertFalse(CustomFontStorage.isValidFontHeader(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))) // PNG
        assertFalse(CustomFontStorage.isValidFontHeader(byteArrayOf(0x00, 0x01)))
    }
}
