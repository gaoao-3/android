package sh.kettu.android.ui.glass

import android.os.Build
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * User-selectable surface material style for floating Kettu chrome (dock, pills, popovers, toasts).
 *
 * Mirrors the three translucent tiers (Liquid Glass, Backdrop Blur, Translucent) plus Classic Solid,
 * with automatic graceful degradation on older Android versions and Battery Saver mode.
 */
enum class SurfaceMaterial(val key: String) {
    /** Android 13+ (API 33+) AGSL lens refraction + chromatic dispersion + blur + specular rim. */
    LiquidGlass("liquid_glass"),

    /** Android 12+ (API 31+) native RenderEffect Gaussian backdrop blur without lens distortion. */
    BackdropBlur("backdrop_blur"),

    /** Lightweight frosted translucent surface with specular rim (works on all Android 8+ devices). */
    Translucent("translucent"),

    /** Original opaque card surface with zero backdrop layer recording overhead. */
    Solid("solid");

    /**
     * Resolves the effective rendering tier for the current device API level and Battery Saver state.
     *
     * When [respectPowerSave] is true and [isPowerSaveMode] is active, GPU-heavy offscreen backdrop
     * passes ([LiquidGlass] / [BackdropBlur]) automatically step down to [Translucent].
     */
    fun effectiveFor(
        sdkInt: Int = Build.VERSION.SDK_INT,
        isPowerSaveMode: Boolean = false,
        respectPowerSave: Boolean = true,
    ): SurfaceMaterial {
        if (respectPowerSave && isPowerSaveMode) {
            return when (this) {
                LiquidGlass, BackdropBlur -> Translucent
                Translucent -> Translucent
                Solid -> Solid
            }
        }
        return when (this) {
            LiquidGlass -> when {
                sdkInt >= Build.VERSION_CODES.TIRAMISU -> LiquidGlass
                sdkInt >= Build.VERSION_CODES.S -> BackdropBlur
                else -> Translucent
            }
            BackdropBlur -> when {
                sdkInt >= Build.VERSION_CODES.S -> BackdropBlur
                else -> Translucent
            }
            Translucent -> Translucent
            Solid -> Solid
        }
    }

    /** True if the device's Android API level natively supports this material without stepping down. */
    fun isNativelySupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = when (this) {
        LiquidGlass -> sdkInt >= Build.VERSION_CODES.TIRAMISU
        BackdropBlur -> sdkInt >= Build.VERSION_CODES.S
        Translucent, Solid -> true
    }

    /** True when this effective material requires capturing an offscreen backdrop layer. */
    val requiresBackdropCapture: Boolean
        get() = this == LiquidGlass || this == BackdropBlur

    companion object {
        fun fromKey(key: String?): SurfaceMaterial =
            entries.firstOrNull { it.key == key } ?: defaultFor(Build.VERSION.SDK_INT)

        fun defaultFor(sdkInt: Int = Build.VERSION.SDK_INT): SurfaceMaterial = when {
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> LiquidGlass
            sdkInt >= Build.VERSION_CODES.S -> BackdropBlur
            else -> Translucent
        }
    }
}

/** User-chosen surface material preference (before API / Battery Saver degradation). */
val LocalSurfaceMaterial = staticCompositionLocalOf { SurfaceMaterial.defaultFor() }

/** Effective surface material after applying Android API level & Battery Saver fallbacks. */
val LocalEffectiveSurfaceMaterial = staticCompositionLocalOf { SurfaceMaterial.defaultFor() }

/**
 * Height of the floating [PhoneUnifiedTopBar] overlaid above full-bleed primary tabs in glass modes.
 * Primary tab screens add this to their top scroll inset (or blurred header offset) so content
 * starts cleanly below the floating pills and scrolls smoothly underneath them.
 */
val LocalMainTopBarHeight = compositionLocalOf { 0.dp }
