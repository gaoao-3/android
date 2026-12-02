package sh.kettu.android.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Advanced theme customization options applied on top of any [KettuColorTheme] (or driving
 * [KettuColorTheme.Custom] directly).
 *
 * - [customAccentArgb]: primary seed ARGB color picked via the interactive palette (`#RRGGBB`).
 * - [accentOverrideArgb]: optional accent color override applied even on built-in / Dynamic themes.
 * - [surfaceTintArgb]: optional surface wash seed ARGB (null = follow active accent color).
 * - [surfaceTintStrength]: `0f..1f` controls neutral vs tinted background surfaces.
 * - [contrastBoost]: `0f..1f` boosts ink & divider contrast (`0f` Standard, `0.5f` Medium, `1f` High).
 * - [oledPureBlack]: forces true `#000000` OLED black surfaces in dark mode.
 */
@Immutable
data class KettuThemeOptions(
    val customAccentArgb: Long = DEFAULT_CUSTOM_ACCENT_ARGB,
    val accentOverrideArgb: Long? = null,
    val surfaceTintArgb: Long? = null,
    val surfaceTintStrength: Float = DEFAULT_SURFACE_TINT_STRENGTH,
    val contrastBoost: Float = 0f,
    val oledPureBlack: Boolean = false,
) {
    /** True when any advanced override differs from out-of-the-box defaults. */
    val hasAdvancedOverrides: Boolean
        get() = accentOverrideArgb != null ||
            surfaceTintArgb != null ||
            abs(surfaceTintStrength - DEFAULT_SURFACE_TINT_STRENGTH) > 0.01f ||
            contrastBoost > 0.01f ||
            oledPureBlack

    companion object {
        const val DEFAULT_CUSTOM_ACCENT_ARGB: Long = 0xFF0060E2L
        const val DEFAULT_SURFACE_TINT_STRENGTH: Float = 0.16f

        val Default = KettuThemeOptions()
    }
}

/** Curated swatch preset for quick one-tap palette picking. */
@Immutable
data class PaletteSwatch(
    val argb: Long,
    val nameEn: String,
    val nameZh: String,
)

val CuratedPaletteSwatches: List<PaletteSwatch> = listOf(
    PaletteSwatch(0xFF0060E2L, "Azure", "晴空蓝"),
    PaletteSwatch(0xFFF2581BL, "Fox Flame", "狐狸橙"),
    PaletteSwatch(0xFF16A34AL, "Emerald", "翡翠绿"),
    PaletteSwatch(0xFFE11D48L, "Sakura", "樱桃红"),
    PaletteSwatch(0xFF7C3AEDL, "Iris", "鸢尾紫"),
    PaletteSwatch(0xFF0D9488L, "Teal", "青碧"),
    PaletteSwatch(0xFFD97706L, "Amber", "琥珀金"),
    PaletteSwatch(0xFF4F46E5L, "Indigo", "靛蓝"),
    PaletteSwatch(0xFFDC2626L, "Crimson", "绯红"),
    PaletteSwatch(0xFF0284C7L, "Cerulean", "蔚蓝"),
    PaletteSwatch(0xFF4D7C0FL, "Moss", "苔绿"),
    PaletteSwatch(0xFF475569L, "Slate", "岩灰"),
)

val LocalKettuThemeOptions = staticCompositionLocalOf { KettuThemeOptions.Default }

/** Converts a Compose [Color] into HSV `[hue 0..360, sat 0..1, val 0..1]` without Android framework calls. */
fun colorToHsv(color: Color): FloatArray {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC

    val h = when {
        delta <= 1e-5f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }

    val s = if (maxC <= 1e-5f) 0f else (delta / maxC).coerceIn(0f, 1f)
    val v = maxC.coerceIn(0f, 1f)
    return floatArrayOf(h, s, v)
}

/** Converts HSV (`hue 0..360`, `saturation 0..1`, `value 0..1`) into an opaque or alpha [Color]. */
fun hsvToColor(
    hue: Float,
    saturation: Float,
    value: Float,
    alpha: Float = 1f,
): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f),
    )
}

/** Packs an opaque [Color] into a 0xFFRRGGBB [Long]. */
fun colorToArgbLong(color: Color): Long {
    val r = (color.red.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val g = (color.green.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val b = (color.blue.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
}

/** Parses `#RGB`, `#RRGGBB`, or `RRGGBB` into an opaque `0xFFRRGGBB` Long, or null if invalid. */
fun parseHexColor(raw: String): Long? {
    val clean = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    val expanded = when (clean.length) {
        3 -> buildString(6) {
            for (c in clean) {
                append(c)
                append(c)
            }
        }
        6 -> clean
        else -> return null
    }
    val rgb = expanded.toLongOrNull(16) ?: return null
    return 0xFF000000L or (rgb and 0xFFFFFFL)
}

/** Formats an ARGB Long as uppercase `#RRGGBB`. */
fun formatHexColor(argb: Long): String {
    val rgb = argb and 0xFFFFFFL
    return "#%06X".format(rgb)
}

/** WCAG 2.1 relative luminance (`0.0` black .. `1.0` white). */
fun relativeLuminance(color: Color): Float {
    fun linear(channel: Float): Float =
        if (channel <= 0.03928f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * linear(color.red) + 0.7152f * linear(color.green) + 0.0722f * linear(color.blue)
}

/** WCAG 2.1 contrast ratio (`1.0` .. `21.0`). */
fun contrastRatio(a: Color, b: Color): Float {
    val l1 = relativeLuminance(a)
    val l2 = relativeLuminance(b)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** Returns crisp white or deep ink depending on which has higher WCAG contrast over [background]. */
fun bestOnColor(background: Color): Color {
    val whiteContrast = contrastRatio(background, Color.White)
    val darkContrast = contrastRatio(background, Color(0xFF141416))
    return if (whiteContrast >= darkContrast) Color.White else Color(0xFF141416)
}

/**
 * Adapts a user-picked seed color so it remains legible and vibrant on light or dark backgrounds
 * (for example, preventing pale yellow text on white or deep navy icons on dark gray).
 */
internal fun adaptAccentForPolarity(seed: Color, isDark: Boolean): Color {
    val hsv = colorToHsv(seed)
    val hue = hsv[0]
    val sat = hsv[1]
    val value = hsv[2]
    return if (isDark) {
        val adaptedVal = value.coerceIn(0.66f, 0.96f)
        val adaptedSat = if (sat < 0.08f) sat else sat.coerceIn(0.32f, 0.86f)
        hsvToColor(hue, adaptedSat, adaptedVal)
    } else {
        // Yellow/green hues appear much brighter perceptually; pull value slightly deeper for legibility on white.
        val maxVal = if (hue in 42f..165f) 0.68f else 0.80f
        val adaptedVal = value.coerceIn(0.28f, maxVal)
        val adaptedSat = if (sat < 0.08f) sat else sat.coerceIn(0.38f, 0.96f)
        hsvToColor(hue, adaptedSat, adaptedVal)
    }
}

/**
 * Builds a complete light or dark [KettuColors] palette driven by [options.customAccentArgb]
 * (plus optional surface tint, contrast boost, and OLED pure black).
 */
fun buildCustomThemeColors(
    options: KettuThemeOptions,
    isDark: Boolean,
): KettuColors {
    val base = if (isDark) DarkKettuColors else LightKettuColors
    val seed = Color(options.customAccentArgb or 0xFF000000L)
    val accent = adaptAccentForPolarity(seed, isDark)
    val accentHsv = colorToHsv(accent)
    val surfaceSeed = options.surfaceTintArgb?.let { Color(it or 0xFF000000L) } ?: seed
    val surfaceHue = colorToHsv(surfaceSeed)[0]
    val surfaceSat = colorToHsv(surfaceSeed)[1].coerceAtMost(0.45f)
    val tintAmount = options.surfaceTintStrength.coerceIn(0f, 1f)

    // Analogous secondary/tertiary accents shifted cleanly around the color wheel.
    val tertiary = adaptAccentForPolarity(
        hsvToColor((accentHsv[0] + 48f) % 360f, accentHsv[1].coerceIn(0.35f, 0.78f), accentHsv[2]),
        isDark = isDark,
    )
    val secondary = adaptAccentForPolarity(
        hsvToColor((accentHsv[0] + 325f) % 360f, (accentHsv[1] * 0.65f).coerceIn(0.18f, 0.58f), accentHsv[2]),
        isDark = isDark,
    )

    val tintAnchor = if (isDark) {
        hsvToColor(surfaceHue, (surfaceSat * 0.72f).coerceIn(0.08f, 0.36f), 0.19f)
    } else {
        hsvToColor(surfaceHue, (surfaceSat * 0.42f).coerceIn(0.05f, 0.24f), 0.97f)
    }
    val deskAnchor = if (isDark) {
        hsvToColor(surfaceHue, (surfaceSat * 0.75f).coerceIn(0.08f, 0.34f), 0.13f)
    } else {
        hsvToColor(surfaceHue, (surfaceSat * 0.55f).coerceIn(0.06f, 0.28f), 0.93f)
    }

    val app = lerp(base.app, tintAnchor, tintAmount * if (isDark) 0.55f else 0.48f)
    val desk = lerp(base.desk, deskAnchor, tintAmount * if (isDark) 0.65f else 0.75f)
    val card = lerp(base.card, tintAnchor, tintAmount * if (isDark) 0.58f else 0.22f)
    val subtle = lerp(base.subtle, deskAnchor, tintAmount * if (isDark) 0.52f else 0.65f)
    val raised = lerp(base.raised, tintAnchor, tintAmount * if (isDark) 0.48f else 0.18f)
    val codeBlock = lerp(base.codeBlock, deskAnchor, tintAmount * if (isDark) 0.50f else 0.58f)
    val tray = lerp(base.tray, deskAnchor, tintAmount * 0.55f)
    val planPaper = lerp(base.planPaper, tintAnchor, tintAmount * 0.45f)

    val onAccent = bestOnColor(accent)
    val primaryInk = if (isDark) lerp(accent, Color.White, 0.28f) else lerp(accent, Color.Black, 0.12f)
    val codeInline = if (isDark) lerp(accent, Color.White, 0.24f) else lerp(accent, Color.Black, 0.16f)
    val codeInlineBg = accent.copy(alpha = if (isDark) 0.16f else 0.10f)

    val customBase = base.copy(
        app = app,
        desk = desk,
        card = card,
        subtle = subtle,
        raised = raised,
        codeBlock = codeBlock,
        planPaper = planPaper,
        tray = tray,
        composerCard = card,
        selected = accent.copy(alpha = if (isDark) 0.18f else 0.10f),
        threadRail = lerp(app, accent, if (isDark) 0.55f else 0.48f),
        folder = accent,
        selection = accent.copy(alpha = if (isDark) 0.30f else 0.20f),
        control = accent,
        controlTint = accent.copy(alpha = if (isDark) 0.15f else 0.09f),
        primaryBg = accent.copy(alpha = if (isDark) 0.18f else 0.11f),
        primaryInk = primaryInk,
        switchOn = accent,
        onFill = if (isDark) base.onFill else onAccent,
        violet = tertiary,
        violetTint = tertiary.copy(alpha = if (isDark) 0.18f else 0.10f),
        merged = tertiary,
        mergedTint = tertiary.copy(alpha = if (isDark) 0.18f else 0.10f),
        info = secondary,
        infoTint = secondary.copy(alpha = if (isDark) 0.16f else 0.10f),
        ultra = tertiary,
        codeInlineBg = codeInlineBg,
        codeInline = codeInline,
        paneYou = accent,
        paneYouInk = primaryInk,
        paneAsks = tertiary,
        paneAsksInk = if (isDark) lerp(tertiary, Color.White, 0.25f) else tertiary,
        limitOk = accent,
        chart = accent,
        activity = listOf(
            base.ink.copy(alpha = if (isDark) 0.08f else 0.06f),
            lerp(app, accent, 0.28f),
            lerp(app, accent, 0.52f),
            lerp(app, accent, 0.76f),
            accent,
        ),
        chartSeries = listOf(accent, base.fox, base.ok, base.warning, tertiary, base.ink3),
        series = listOf(accent, tertiary, base.ok, base.warning, secondary, base.ink3),
        contextSources = listOf(accent, tertiary, secondary, base.warning, base.ok, base.fox, base.ink3),
        usageBlue = accent,
    )

    return applyAdvancedThemeOptions(
        base = customBase,
        options = options,
        isCustomTheme = true,
    )
}

/**
 * Applies advanced theme tweaks (accent override, surface tint, OLED pure black, contrast boost)
 * onto any resolved [KettuColors] palette.
 */
fun applyAdvancedThemeOptions(
    base: KettuColors,
    options: KettuThemeOptions,
    isCustomTheme: Boolean = false,
): KettuColors {
    var result = base

    // 1. Optional accent color override on non-custom themes.
    val overrideArgb = options.accentOverrideArgb
    if (!isCustomTheme && overrideArgb != null) {
        val accent = adaptAccentForPolarity(Color(overrideArgb or 0xFF000000L), result.isDark)
        val primaryInk = if (result.isDark) lerp(accent, Color.White, 0.26f) else lerp(accent, Color.Black, 0.12f)
        val codeInline = if (result.isDark) lerp(accent, Color.White, 0.22f) else lerp(accent, Color.Black, 0.15f)
        result = result.copy(
            control = accent,
            controlTint = accent.copy(alpha = if (result.isDark) 0.15f else 0.09f),
            primaryBg = accent.copy(alpha = if (result.isDark) 0.18f else 0.11f),
            primaryInk = primaryInk,
            switchOn = accent,
            selection = accent.copy(alpha = if (result.isDark) 0.30f else 0.20f),
            threadRail = lerp(result.app, accent, if (result.isDark) 0.52f else 0.46f),
            folder = accent,
            codeInline = codeInline,
            codeInlineBg = accent.copy(alpha = if (result.isDark) 0.16f else 0.10f),
            paneYou = accent,
            paneYouInk = primaryInk,
            limitOk = accent,
            chart = accent,
            usageBlue = accent,
            activity = listOf(
                result.ink.copy(alpha = if (result.isDark) 0.08f else 0.06f),
                lerp(result.app, accent, 0.28f),
                lerp(result.app, accent, 0.52f),
                lerp(result.app, accent, 0.76f),
                accent,
            ),
        )
    }

    // 2. Surface tint wash when user adjusted surface tint on a non-custom theme.
    if (!isCustomTheme && (options.surfaceTintArgb != null || abs(options.surfaceTintStrength - KettuThemeOptions.DEFAULT_SURFACE_TINT_STRENGTH) > 0.01f)) {
        val tintStrength = options.surfaceTintStrength.coerceIn(0f, 1f)
        val seedColor = options.surfaceTintArgb?.let { Color(it or 0xFF000000L) } ?: result.control
        val hsv = colorToHsv(seedColor)
        val anchor = if (result.isDark) {
            hsvToColor(hsv[0], (hsv[1] * 0.50f).coerceIn(0.06f, 0.30f), 0.18f)
        } else {
            hsvToColor(hsv[0], (hsv[1] * 0.32f).coerceIn(0.04f, 0.22f), 0.96f)
        }
        val delta = (tintStrength - KettuThemeOptions.DEFAULT_SURFACE_TINT_STRENGTH).coerceIn(-0.16f, 0.84f)
        if (delta > 0.01f) {
            val weight = (delta * 0.42f).coerceIn(0f, 0.35f)
            result = result.copy(
                app = lerp(result.app, anchor, weight * 0.75f),
                desk = lerp(result.desk, anchor, weight),
                card = lerp(result.card, anchor, weight * 0.45f),
                subtle = lerp(result.subtle, anchor, weight * 0.85f),
                codeBlock = lerp(result.codeBlock, anchor, weight * 0.75f),
                tray = lerp(result.tray, anchor, weight * 0.80f),
                composerCard = lerp(result.composerCard, anchor, weight * 0.45f),
            )
        } else if (delta < -0.01f) {
            val neutralize = ((-delta) / KettuThemeOptions.DEFAULT_SURFACE_TINT_STRENGTH).coerceIn(0f, 1f) * 0.55f
            val neutral = if (result.isDark) DarkKettuColors else LightKettuColors
            result = result.copy(
                app = lerp(result.app, neutral.app, neutralize),
                desk = lerp(result.desk, neutral.desk, neutralize),
                card = lerp(result.card, neutral.card, neutralize),
                subtle = lerp(result.subtle, neutral.subtle, neutralize),
                codeBlock = lerp(result.codeBlock, neutral.codeBlock, neutralize),
                tray = lerp(result.tray, neutral.tray, neutralize),
                composerCard = lerp(result.composerCard, neutral.composerCard, neutralize),
            )
        }
    }

    // 3. Pure OLED black in dark mode.
    if (result.isDark && options.oledPureBlack) {
        result = result.copy(
            app = Color.Black,
            desk = Color.Black,
            card = Color(0xFF101013),
            subtle = Color(0xFF19191E),
            raised = Color(0xFF232329),
            codeBlock = Color(0xFF0D0D11),
            codeBlockRing = Color.White.copy(alpha = 0.11f),
            planPaper = Color(0xFF0C0C0F),
            tray = Color(0xFF0D0D10),
            composerCard = Color(0xFF0F0F12),
            line = Color.White.copy(alpha = 0.15f),
            lineSubtle = Color.White.copy(alpha = 0.10f),
            lineStrong = Color.White.copy(alpha = 0.24f),
        )
    }

    // 4. Contrast boost for sharper text & divider hierarchy.
    val boost = options.contrastBoost.coerceIn(0f, 1f)
    if (boost > 0.01f) {
        val targetInk = if (result.isDark) Color.White else Color.Black
        result = result.copy(
            ink = lerp(result.ink, targetInk, boost * 0.65f),
            ink2 = lerp(result.ink2, targetInk, boost * 0.42f),
            ink3 = lerp(result.ink3, targetInk, boost * 0.34f),
            prose = lerp(result.prose, targetInk, boost * 0.55f).copy(alpha = (result.prose.alpha + boost * 0.12f).coerceAtMost(1f)),
            threadInk = lerp(result.threadInk, targetInk, boost * 0.60f).copy(alpha = (result.threadInk.alpha + boost * 0.10f).coerceAtMost(1f)),
            threadText = lerp(result.threadText, targetInk, boost * 0.38f),
            line = result.line.copy(alpha = (result.line.alpha + boost * 0.14f).coerceAtMost(0.45f)),
            lineSubtle = result.lineSubtle.copy(alpha = (result.lineSubtle.alpha + boost * 0.10f).coerceAtMost(0.32f)),
            lineStrong = result.lineStrong.copy(alpha = (result.lineStrong.alpha + boost * 0.18f).coerceAtMost(0.62f)),
        )
    }

    return result
}

/** Projects any resolved [KettuColors] into a full Material 3 [ColorScheme]. */
fun kettuColorsToMaterialScheme(c: KettuColors): ColorScheme = if (c.isDark) {
    darkColorScheme(
        primary = c.control,
        onPrimary = bestOnColor(c.control),
        primaryContainer = c.primaryBg,
        onPrimaryContainer = c.primaryInk,
        secondary = c.fox,
        onSecondary = bestOnColor(c.fox),
        secondaryContainer = c.selected,
        onSecondaryContainer = c.ink,
        tertiary = c.merged,
        onTertiary = bestOnColor(c.merged),
        tertiaryContainer = c.mergedTint,
        onTertiaryContainer = c.ink,
        background = c.app,
        onBackground = c.ink,
        surface = c.app,
        onSurface = c.ink,
        surfaceVariant = c.subtle,
        onSurfaceVariant = c.ink2,
        surfaceContainerLowest = c.desk,
        surfaceContainerLow = c.codeBlock,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.subtle,
        surfaceContainerHighest = c.raised,
        outline = c.line,
        outlineVariant = c.lineSubtle,
        inverseSurface = c.toast,
        inverseOnSurface = c.toastInk,
        error = c.dangerStrong,
        onError = bestOnColor(c.dangerStrong),
        errorContainer = c.dangerTint,
        onErrorContainer = c.danger,
    )
} else {
    lightColorScheme(
        primary = c.control,
        onPrimary = bestOnColor(c.control),
        primaryContainer = c.primaryBg,
        onPrimaryContainer = c.primaryInk,
        secondary = c.fox,
        onSecondary = bestOnColor(c.fox),
        secondaryContainer = c.selected,
        onSecondaryContainer = c.ink,
        tertiary = c.merged,
        onTertiary = bestOnColor(c.merged),
        tertiaryContainer = c.mergedTint,
        onTertiaryContainer = c.ink,
        background = c.app,
        onBackground = c.ink,
        surface = c.app,
        onSurface = c.ink,
        surfaceVariant = c.subtle,
        onSurfaceVariant = c.ink2,
        surfaceContainerLowest = c.card,
        surfaceContainerLow = c.desk,
        surfaceContainer = c.subtle,
        surfaceContainerHigh = c.selected,
        surfaceContainerHighest = c.raised,
        outline = c.line,
        outlineVariant = c.lineSubtle,
        inverseSurface = c.toast,
        inverseOnSurface = c.toastInk,
        error = c.dangerStrong,
        onError = bestOnColor(c.dangerStrong),
        errorContainer = c.dangerTint,
        onErrorContainer = c.danger,
    )
}
