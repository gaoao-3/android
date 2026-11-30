package sh.kettu.android.ui.glass

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SurfaceMaterialTest {

    @Test
    fun parsesMaterialKeysAndFallsBackToApiDefault() {
        assertEquals(SurfaceMaterial.LiquidGlass, SurfaceMaterial.fromKey("liquid_glass"))
        assertEquals(SurfaceMaterial.BackdropBlur, SurfaceMaterial.fromKey("backdrop_blur"))
        assertEquals(SurfaceMaterial.Translucent, SurfaceMaterial.fromKey("translucent"))
        assertEquals(SurfaceMaterial.Solid, SurfaceMaterial.fromKey("solid"))
        assertEquals(SurfaceMaterial.defaultFor(), SurfaceMaterial.fromKey(null))
        assertEquals(SurfaceMaterial.defaultFor(), SurfaceMaterial.fromKey("unknown_style"))
    }

    @Test
    fun selectsExpectedDefaultByAndroidApiLevel() {
        assertEquals(SurfaceMaterial.LiquidGlass, SurfaceMaterial.defaultFor(36))
        assertEquals(SurfaceMaterial.LiquidGlass, SurfaceMaterial.defaultFor(33))
        assertEquals(SurfaceMaterial.BackdropBlur, SurfaceMaterial.defaultFor(32))
        assertEquals(SurfaceMaterial.BackdropBlur, SurfaceMaterial.defaultFor(31))
        assertEquals(SurfaceMaterial.Translucent, SurfaceMaterial.defaultFor(30))
        assertEquals(SurfaceMaterial.Translucent, SurfaceMaterial.defaultFor(26))
    }

    @Test
    fun degradesGracefullyAcrossAndroidApiLevels() {
        assertEquals(SurfaceMaterial.LiquidGlass, SurfaceMaterial.LiquidGlass.effectiveFor(sdkInt = 33))
        assertEquals(SurfaceMaterial.BackdropBlur, SurfaceMaterial.LiquidGlass.effectiveFor(sdkInt = 32))
        assertEquals(SurfaceMaterial.BackdropBlur, SurfaceMaterial.LiquidGlass.effectiveFor(sdkInt = 31))
        assertEquals(SurfaceMaterial.Translucent, SurfaceMaterial.LiquidGlass.effectiveFor(sdkInt = 30))

        assertEquals(SurfaceMaterial.BackdropBlur, SurfaceMaterial.BackdropBlur.effectiveFor(sdkInt = 31))
        assertEquals(SurfaceMaterial.Translucent, SurfaceMaterial.BackdropBlur.effectiveFor(sdkInt = 30))

        assertEquals(SurfaceMaterial.Translucent, SurfaceMaterial.Translucent.effectiveFor(sdkInt = 26))
        assertEquals(SurfaceMaterial.Solid, SurfaceMaterial.Solid.effectiveFor(sdkInt = 26))
    }

    @Test
    fun batterySaverStepsDownGpuBackdropPassesToTranslucent() {
        assertEquals(
            SurfaceMaterial.Translucent,
            SurfaceMaterial.LiquidGlass.effectiveFor(sdkInt = 36, isPowerSaveMode = true),
        )
        assertEquals(
            SurfaceMaterial.Translucent,
            SurfaceMaterial.BackdropBlur.effectiveFor(sdkInt = 36, isPowerSaveMode = true),
        )
        assertEquals(
            SurfaceMaterial.Translucent,
            SurfaceMaterial.Translucent.effectiveFor(sdkInt = 36, isPowerSaveMode = true),
        )
        assertEquals(
            SurfaceMaterial.Solid,
            SurfaceMaterial.Solid.effectiveFor(sdkInt = 36, isPowerSaveMode = true),
        )
        assertEquals(
            SurfaceMaterial.LiquidGlass,
            SurfaceMaterial.LiquidGlass.effectiveFor(sdkInt = 36, isPowerSaveMode = true, respectPowerSave = false),
        )
    }

    @Test
    fun reportsNativeSupportAndBackdropCaptureRequirements() {
        assertTrue(SurfaceMaterial.LiquidGlass.isNativelySupported(33))
        assertFalse(SurfaceMaterial.LiquidGlass.isNativelySupported(32))
        assertTrue(SurfaceMaterial.BackdropBlur.isNativelySupported(31))
        assertFalse(SurfaceMaterial.BackdropBlur.isNativelySupported(30))
        assertTrue(SurfaceMaterial.Translucent.isNativelySupported(26))
        assertTrue(SurfaceMaterial.Solid.isNativelySupported(26))

        assertTrue(SurfaceMaterial.LiquidGlass.requiresBackdropCapture)
        assertTrue(SurfaceMaterial.BackdropBlur.requiresBackdropCapture)
        assertFalse(SurfaceMaterial.Translucent.requiresBackdropCapture)
        assertFalse(SurfaceMaterial.Solid.requiresBackdropCapture)
    }

    @Test
    fun agslShaderSourcesContainRequiredEntryPointsAndUniforms() {
        val shaders = listOf(
            RoundedRectRefractionShaderString,
            RoundedRectRefractionWithDispersionShaderString,
            DefaultHighlightShaderString,
            AmbientHighlightShaderString,
        )
        shaders.forEach { src ->
            assertTrue(src.contains("half4 main(float2 coord)"), "Missing AGSL entry point")
            assertTrue(src.contains("uniform float2 size;"), "Missing size uniform")
            assertTrue(src.contains("uniform float4 cornerRadii;"), "Missing cornerRadii uniform")
        }
        assertTrue(RoundedRectRefractionWithDispersionShaderString.contains("uniform float chromaticAberration;"))
        assertTrue(InteractiveTouchHighlightShaderString.contains("half4 main(float2 coord)"))
        assertTrue(InteractiveTouchHighlightShaderString.contains("uniform float2 position;"))
    }

    @Test
    fun localizedDescriptionsReflectFallbackAndBatterySaver() {
        val fallbackZh = SurfaceMaterial.LiquidGlass.localizedDescription(
            sdkInt = 31,
            isPowerSaveMode = false,
            isZh = true,
        )
        assertTrue(fallbackZh.contains("Android 13"))
        assertTrue(fallbackZh.contains("背景模糊"))

        val powerSaveEn = SurfaceMaterial.LiquidGlass.localizedDescription(
            sdkInt = 35,
            isPowerSaveMode = true,
            isZh = false,
        )
        assertTrue(powerSaveEn.contains("Battery Saver"))

        val nativeZh = SurfaceMaterial.LiquidGlass.localizedDescription(
            sdkInt = 35,
            isPowerSaveMode = false,
            isZh = true,
        )
        val nativeEn = SurfaceMaterial.LiquidGlass.localizedDescription(
            sdkInt = 35,
            isPowerSaveMode = false,
            isZh = false,
        )
        assertFalse(nativeZh.contains("Kyant0"))
        assertFalse(nativeZh.contains("AndroidLiquidGlass"))
        assertFalse(nativeEn.contains("Kyant0"))
        assertFalse(nativeEn.contains("AndroidLiquidGlass"))
    }
}
