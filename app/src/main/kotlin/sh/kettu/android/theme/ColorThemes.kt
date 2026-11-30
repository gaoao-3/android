/*
 * Color theme palettes ported from KettuAI/themes (MIT License):
 * - Paper (Kettu, MIT)
 * - Catppuccin (Copyright 2021 Catppuccin, MIT)
 * - Gruvbox (Pavel Pertsev / morhetz, MIT)
 * - Nord (Copyright 2016-present Sven Greb / Arctic Ice Studio, MIT)
 * - Rosé Pine (Copyright 2023 Rosé Pine, MIT)
 * - Solarized (Copyright 2011 Ethan Schoonover, MIT)
 * - Tokyo Night (Copyright 2018-present Enkia, MIT)
 */

package sh.kettu.android.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import sh.kettu.android.app.KettuStrings

/**
 * User-selectable color palette theme for Kettu Android:
 * - [Dynamic]: Android 12+ Material You wallpaper & Android 14+ contrast-aware tonal palette
 *   (`dynamicLightColorScheme` / `dynamicDarkColorScheme` with full M3 `surfaceContainer*` roles).
 * - Built-in [Default] plus 7 official paired light/dark themes ported from `KettuAI/themes`.
 */
enum class KettuColorTheme(
    val key: String,
    val displayNameEn: String,
    val displayNameZh: String,
) {
    Dynamic("dynamic", "Dynamic color", "动态取色"),
    Default("default", "Default", "默认"),
    Paper("paper", "Paper", "素纸"),
    Catppuccin("catppuccin", "Catppuccin", "Catppuccin"),
    Gruvbox("gruvbox", "Gruvbox", "Gruvbox"),
    Nord("nord", "Nord", "Nord"),
    RosePine("rose-pine", "Rosé Pine", "Rosé Pine"),
    Solarized("solarized", "Solarized", "Solarized"),
    TokyoNight("tokyo-night", "Tokyo Night", "Tokyo Night");

    /** Localized display name for the current UI language. */
    fun localizedName(isZh: Boolean = KettuStrings.isChinese()): String =
        if (isZh) displayNameZh else displayNameEn

    /** True when the current device API level supports this theme natively. */
    fun isSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        this != Dynamic || sdkInt >= Build.VERSION_CODES.S

    /**
     * Resolves the static [KettuColors] semantic palette for the requested polarity.
     * For [Dynamic], call [resolveColors] or [rememberResolvedColors] with an Android [Context]
     * so live wallpaper and system contrast tokens are sampled; this fallback returns [Default].
     */
    fun colors(isDark: Boolean): KettuColors = when (this) {
        Dynamic, Default -> if (isDark) DarkKettuColors else LightKettuColors
        Paper -> if (isDark) PaperDarkColors else PaperLightColors
        Catppuccin -> if (isDark) CatppuccinDarkColors else CatppuccinLightColors
        Gruvbox -> if (isDark) GruvboxDarkColors else GruvboxLightColors
        Nord -> if (isDark) NordDarkColors else NordLightColors
        RosePine -> if (isDark) RosePineDarkColors else RosePineLightColors
        Solarized -> if (isDark) SolarizedDarkColors else SolarizedLightColors
        TokyoNight -> if (isDark) TokyoNightDarkColors else TokyoNightLightColors
    }

    /**
     * Resolves the Material 3 [ColorScheme] for this theme.
     * For [Dynamic] on Android 12+, reads the system's live wallpaper and (on Android 14+)
     * contrast-aware tonal palette via Material 3's `dynamicLightColorScheme` / `dynamicDarkColorScheme`.
     */
    fun resolveMaterialScheme(context: Context, isDark: Boolean): ColorScheme =
        if (this == Dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            toMaterialScheme(isDark)
        }

    /** Builds a full Material 3 [ColorScheme] (including tonal surface containers) from a static theme. */
    fun toMaterialScheme(isDark: Boolean): ColorScheme {
        val c = colors(isDark)
        return if (isDark) {
            darkColorScheme(
                primary = c.control,
                onPrimary = c.onFill,
                primaryContainer = c.primaryBg,
                onPrimaryContainer = c.primaryInk,
                secondary = c.fox,
                onSecondary = c.onFill,
                secondaryContainer = c.selected,
                onSecondaryContainer = c.ink,
                tertiary = c.merged,
                onTertiary = c.onFill,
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
                onError = c.onFill,
                errorContainer = c.dangerTint,
                onErrorContainer = c.danger,
            )
        } else {
            lightColorScheme(
                primary = c.control,
                onPrimary = c.onFill,
                primaryContainer = c.primaryBg,
                onPrimaryContainer = c.primaryInk,
                secondary = c.fox,
                onSecondary = c.onFill,
                secondaryContainer = c.selected,
                onSecondaryContainer = c.ink,
                tertiary = c.merged,
                onTertiary = c.onFill,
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
                onError = c.onFill,
                errorContainer = c.dangerTint,
                onErrorContainer = c.danger,
            )
        }
    }

    /** Resolves the active [KettuColors] using [context] for live Material You dynamic palettes. */
    fun resolveColors(context: Context, isDark: Boolean): KettuColors =
        if (this == Dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            fromMaterialColorScheme(
                scheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
                isDark = isDark,
            )
        } else {
            colors(isDark)
        }

    /**
     * Composable helper that tracks [LocalConfiguration] so wallpaper or system contrast changes
     * recompose live without restarting the activity.
     */
    @Composable
    fun rememberResolvedColors(isDark: Boolean): KettuColors {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        return remember(this, isDark, configuration) {
            resolveColors(context = context, isDark = isDark)
        }
    }

    companion object {
        /** The 8 curated fixed palettes displayed in the 2x4 grid below the Material You banner. */
        val staticThemes: List<KettuColorTheme> = entries.filter { it != Dynamic }

        fun fromKey(key: String?): KettuColorTheme =
            entries.firstOrNull { it.key == key } ?: Default
    }
}

/**
 * Projects a Material 3 [ColorScheme] (including M3 Expressive tonal surface containers
 * `surfaceContainerLowest`..`surfaceContainerHighest` and Android 14+ contrast-aware roles)
 * into Kettu's full semantic [KettuColors] palette.
 *
 * Surface hierarchy:
 * - Light: `desk = surfaceContainerLow`, `app = surface`, `card = surfaceContainerLowest`,
 *   `subtle = surfaceContainer`, `raised = surfaceContainerLowest`.
 * - Dark: `desk = surfaceContainerLowest`, `app = surface`, `card = surfaceContainer`,
 *   `subtle = surfaceContainerHigh`, `raised = surfaceContainerHighest`.
 *
 * Semantic status hues (fox orange, success green, warning amber) are lightly harmonized with
 * the wallpaper's primary/tertiary accents so they remain unmistakably legible without clashing.
 */
fun fromMaterialColorScheme(
    scheme: ColorScheme,
    isDark: Boolean,
): KettuColors {
    val base = if (isDark) DarkKettuColors else LightKettuColors

    val desk = if (isDark) scheme.surfaceContainerLowest else scheme.surfaceContainerLow
    val app = scheme.surface
    val card = if (isDark) scheme.surfaceContainer else scheme.surfaceContainerLowest
    val subtle = if (isDark) scheme.surfaceContainerHigh else scheme.surfaceContainer
    val raised = if (isDark) scheme.surfaceContainerHighest else scheme.surfaceContainerLowest
    val codeBlock = if (isDark) scheme.surfaceContainerLow else scheme.surfaceContainer
    val codeInlineBg = if (isDark) scheme.surfaceContainerHigh else scheme.surfaceContainerHigh
    val planPaper = scheme.surfaceContainerLow

    // Lightly harmonize fixed status accents toward the wallpaper primary for visual cohesion
    // while keeping green/amber/orange unmistakably readable.
    val foxDot = lerp(base.attDot, scheme.tertiary, 0.14f)
    val foxInk = lerp(base.att, scheme.tertiary, 0.14f)
    val successInk = lerp(base.success, scheme.primary, 0.10f)
    val okGreen = lerp(base.ok, scheme.primary, 0.10f)
    val warningInk = lerp(base.warning, scheme.tertiary, 0.12f)

    val ink = scheme.onSurface
    val ink2 = scheme.onSurfaceVariant
    val ink3 = lerp(scheme.onSurfaceVariant, scheme.outline, 0.35f)
    val faint = scheme.outline
    val disabled = scheme.onSurface.copy(alpha = 0.38f)

    val line = scheme.outlineVariant
    val lineSubtle = scheme.outlineVariant.copy(alpha = 0.62f)
    val lineStrong = scheme.outline.copy(alpha = if (isDark) 0.48f else 0.42f)

    val dangerInk = scheme.error
    val dangerStrong = scheme.error
    val dangerTint = scheme.errorContainer.copy(alpha = if (isDark) 0.48f else 0.52f)
    val dangerBorder = scheme.error.copy(alpha = if (isDark) 0.40f else 0.30f)

    val successTint = lerp(app, successInk, if (isDark) 0.16f else 0.10f)
    val warningTint = lerp(app, warningInk, if (isDark) 0.16f else 0.11f)
    val attTint = lerp(app, foxDot, if (isDark) 0.15f else 0.10f)
    val mergedTint = scheme.tertiaryContainer.copy(alpha = if (isDark) 0.50f else 0.55f)
    val infoTint = scheme.secondaryContainer.copy(alpha = if (isDark) 0.55f else 0.65f)
    val track = lerp(card, ink, if (isDark) 0.24f else 0.18f)

    val context1 = scheme.primary
    val context2 = scheme.tertiary
    val context3 = scheme.secondary
    val context4 = warningInk
    val context5 = okGreen
    val context6 = foxDot
    val context7 = scheme.outline

    return KettuColors(
        isDark = isDark,
        app = app,
        desk = desk,
        card = card,
        subtle = subtle,
        raised = raised,
        hover = ink.copy(alpha = if (isDark) 0.06f else 0.04f),
        selected = scheme.secondaryContainer.copy(alpha = if (isDark) 0.65f else 0.72f),
        codeBlock = codeBlock,
        codeBlockRing = if (isDark) lineSubtle else Color.Transparent,
        svgPaper = if (isDark) lerp(ink, Color.White, 0.55f) else Color.Transparent,
        svgPaperMuted = if (isDark) lerp(app, ink, 0.35f) else ink.copy(alpha = 0.52f),
        planPaper = planPaper,
        tray = if (isDark) scheme.surfaceContainerLow else scheme.surfaceContainer,
        composerCard = card,
        scrim = scheme.scrim.copy(alpha = if (isDark) 0.54f else 0.32f),
        ink = ink,
        ink2 = ink2,
        ink3 = ink3,
        faint = faint,
        disabled = disabled,
        iconInk = ink2,
        prose = ink.copy(alpha = if (isDark) 0.90f else 0.88f),
        threadInk = ink,
        threadText = ink2,
        threadMuted = ink3,
        threadFaint = faint,
        threadRail = lerp(app, scheme.primary, if (isDark) 0.48f else 0.42f),
        line = line,
        lineSubtle = lineSubtle,
        lineStrong = lineStrong,
        folder = scheme.primary,
        selection = scheme.primary.copy(alpha = if (isDark) 0.30f else 0.20f),
        searchMark = warningInk.copy(alpha = if (isDark) 0.32f else 0.28f),
        inkFill = scheme.primary,
        onFill = scheme.onPrimary,
        toast = scheme.inverseSurface,
        toastInk = scheme.inverseOnSurface,
        control = scheme.primary,
        controlTint = scheme.primary.copy(alpha = if (isDark) 0.16f else 0.10f),
        primaryBg = scheme.primaryContainer,
        primaryInk = scheme.onPrimaryContainer,
        switchOn = scheme.primary,
        track = track,
        fox = foxDot,
        att = foxInk,
        attDot = foxDot,
        attTint = attTint,
        attRing = foxDot.copy(alpha = if (isDark) 0.34f else 0.28f),
        success = successInk,
        ok = okGreen,
        successTint = successTint,
        successEdge = successInk.copy(alpha = if (isDark) 0.26f else 0.22f),
        online = okGreen,
        warning = warningInk,
        warningTint = warningTint,
        danger = dangerInk,
        dangerStrong = dangerStrong,
        dangerTint = dangerTint,
        dangerBorder = dangerBorder,
        violet = scheme.tertiary,
        violetTint = mergedTint,
        merged = scheme.tertiary,
        mergedTint = mergedTint,
        info = scheme.secondary,
        infoTint = infoTint,
        ultra = scheme.tertiary,
        codeInlineBg = codeInlineBg,
        codeInline = scheme.primary,
        added = successInk,
        removed = dangerStrong,
        diffAdd = successInk.copy(alpha = if (isDark) 0.15f else 0.10f),
        diffDel = dangerStrong.copy(alpha = if (isDark) 0.14f else 0.09f),
        diffAddWord = successInk.copy(alpha = if (isDark) 0.30f else 0.22f),
        diffDelWord = dangerStrong.copy(alpha = if (isDark) 0.28f else 0.20f),
        ghOpen = successInk,
        ghMerged = scheme.tertiary,
        ghClosed = dangerStrong,
        ghDraft = ink3,
        paneAgent = foxDot,
        paneAgentInk = foxInk,
        paneAsks = scheme.tertiary,
        paneAsksInk = scheme.tertiary,
        paneYou = scheme.primary,
        paneYouInk = scheme.primary,
        limitOk = scheme.primary,
        limitWarn = warningInk,
        limitBad = dangerStrong,
        ringTrack = line,
        chart = scheme.primary,
        todBar = lerp(card, foxDot, if (isDark) 0.48f else 0.45f),
        todPeak = foxDot,
        activity = listOf(
            ink.copy(alpha = if (isDark) 0.08f else 0.06f),
            lerp(app, scheme.primary, 0.28f),
            lerp(app, scheme.primary, 0.52f),
            lerp(app, scheme.primary, 0.76f),
            scheme.primary,
        ),
        chartSeries = listOf(context1, context6, context2, context4, context3, context7),
        series = listOf(context1, context2, context5, context4, context3, context7),
        share = listOf(
            foxInk,
            foxDot,
            lerp(foxDot, app, 0.32f),
            lerp(foxDot, app, 0.54f),
            lerp(foxDot, app, 0.72f),
        ),
        rest = disabled,
        tokenParts = listOf(
            lerp(subtle, ink, 0.26f),
            lerp(subtle, ink, 0.14f),
            lerp(subtle, ink, 0.76f),
            lerp(subtle, ink, 0.56f),
            lerp(subtle, ink, 0.40f),
        ),
        contextSources = listOf(context1, context2, context3, context4, context5, context6, context7),
        usageGreen = successInk,
        usageBlue = scheme.primary,
        usageOrange = foxDot,
        usageRed = dangerStrong,
        projectIconRed = dangerStrong,
        projectIconOrange = foxDot,
        projectIconYellow = warningInk,
        projectIconGreen = okGreen,
        projectIconBlue = scheme.primary,
        projectIconPurple = scheme.tertiary,
        projectIconPink = lerp(base.projectIconPink, scheme.tertiary, 0.18f),
        projectIconSlate = scheme.secondary,
    )
}

private fun hex(rgb: Long, alpha: Float = 1f): Color = Color(rgb or 0xFF000000L).copy(alpha = alpha)

/**
 * Maps a `KettuAI/themes` token set into a complete Android [KettuColors] semantic palette while
 * preserving readable elevation layers, control states, diffs, and usage chart series.
 */
private fun buildThemedColors(
    isDark: Boolean,
    app: Color,
    desk: Color,
    card: Color,
    subtle: Color,
    raised: Color,
    hover: Color,
    selected: Color,
    codeBlock: Color,
    codeInlineBg: Color,
    planPaper: Color,
    scrimRgb: Color,
    ink: Color,
    ink2: Color,
    ink3: Color,
    faint: Color,
    disabled: Color,
    iconInk: Color,
    line: Color,
    lineSubtle: Color,
    lineStrong: Color,
    selection: Color,
    searchMark: Color,
    inkFill: Color,
    onFill: Color,
    control: Color,
    switchOn: Color,
    attention: Color,
    attentionDot: Color,
    success: Color,
    ok: Color,
    successTint: Color,
    warning: Color,
    warningTint: Color,
    danger: Color,
    dangerStrong: Color,
    dangerTint: Color,
    dangerBorder: Color,
    merged: Color,
    info: Color,
    infoTint: Color,
    heatHue: Color,
    heat0: Color,
    context1: Color,
    context2: Color,
    context3: Color,
    context4: Color,
    context5: Color,
    context6: Color,
    context7: Color,
): KettuColors {
    val attTint = lerp(app, attentionDot, if (isDark) 0.14f else 0.10f)
    val violetTint = lerp(app, merged, if (isDark) 0.15f else 0.10f)
    val track = lerp(card, ink, if (isDark) 0.22f else 0.18f)
    val primaryInk = if (isDark) lerp(control, ink, 0.30f) else control
    val svgPaper = if (isDark) lerp(ink, Color.White, 0.55f) else Color.Transparent
    val svgPaperMuted = if (isDark) lerp(app, ink, 0.35f) else ink.copy(alpha = 0.52f)

    return KettuColors(
        isDark = isDark,
        app = app,
        desk = desk,
        card = card,
        subtle = subtle,
        raised = raised,
        hover = hover,
        selected = selected,
        codeBlock = codeBlock,
        codeBlockRing = if (isDark) lineSubtle else Color.Transparent,
        svgPaper = svgPaper,
        svgPaperMuted = svgPaperMuted,
        planPaper = planPaper,
        tray = if (isDark) lerp(app, card, 0.45f) else subtle,
        composerCard = card,
        scrim = scrimRgb.copy(alpha = if (isDark) 0.54f else 0.32f),
        ink = ink,
        ink2 = ink2,
        ink3 = ink3,
        faint = faint,
        disabled = disabled,
        iconInk = iconInk,
        prose = ink.copy(alpha = if (isDark) 0.90f else 0.88f),
        threadInk = ink,
        threadText = ink2,
        threadMuted = ink3,
        threadFaint = faint,
        threadRail = lerp(app, control, if (isDark) 0.46f else 0.40f),
        line = line,
        lineSubtle = lineSubtle,
        lineStrong = lineStrong,
        folder = info,
        selection = selection,
        searchMark = searchMark,
        inkFill = inkFill,
        onFill = onFill,
        toast = if (isDark) raised else ink,
        toastInk = if (isDark) ink else app,
        control = control,
        controlTint = control.copy(alpha = if (isDark) 0.14f else 0.09f),
        primaryBg = control.copy(alpha = if (isDark) 0.18f else 0.11f),
        primaryInk = primaryInk,
        switchOn = switchOn,
        track = track,
        fox = attentionDot,
        att = attention,
        attDot = attentionDot,
        attTint = attTint,
        attRing = attentionDot.copy(alpha = if (isDark) 0.34f else 0.28f),
        success = success,
        ok = ok,
        successTint = successTint,
        successEdge = success.copy(alpha = if (isDark) 0.26f else 0.22f),
        online = ok,
        warning = warning,
        warningTint = warningTint,
        danger = danger,
        dangerStrong = dangerStrong,
        dangerTint = dangerTint,
        dangerBorder = dangerBorder,
        violet = merged,
        violetTint = violetTint,
        merged = merged,
        mergedTint = violetTint,
        info = info,
        infoTint = infoTint,
        ultra = context3,
        codeInlineBg = codeInlineBg,
        codeInline = attention,
        added = success,
        removed = dangerStrong,
        diffAdd = success.copy(alpha = if (isDark) 0.15f else 0.10f),
        diffDel = dangerStrong.copy(alpha = if (isDark) 0.13f else 0.08f),
        diffAddWord = success.copy(alpha = if (isDark) 0.30f else 0.22f),
        diffDelWord = dangerStrong.copy(alpha = if (isDark) 0.28f else 0.20f),
        ghOpen = success,
        ghMerged = merged,
        ghClosed = dangerStrong,
        ghDraft = ink3,
        paneAgent = attentionDot,
        paneAgentInk = attention,
        paneAsks = merged,
        paneAsksInk = merged,
        paneYou = info,
        paneYouInk = control,
        limitOk = context1,
        limitWarn = context4,
        limitBad = dangerStrong,
        ringTrack = line,
        chart = heatHue,
        todBar = lerp(card, attentionDot, if (isDark) 0.48f else 0.45f),
        todPeak = attentionDot,
        activity = listOf(
            heat0,
            lerp(app, heatHue, 0.28f),
            lerp(app, heatHue, 0.52f),
            lerp(app, heatHue, 0.76f),
            heatHue,
        ),
        chartSeries = listOf(context1, attentionDot, context2, context4, context3, context7),
        series = listOf(context1, context3, context2, context4, context6, context7),
        share = listOf(
            attention,
            attentionDot,
            lerp(attentionDot, app, 0.32f),
            lerp(attentionDot, app, 0.54f),
            lerp(attentionDot, app, 0.72f),
        ),
        rest = disabled,
        tokenParts = listOf(
            lerp(subtle, ink, 0.26f),
            lerp(subtle, ink, 0.14f),
            lerp(subtle, ink, 0.76f),
            lerp(subtle, ink, 0.56f),
            lerp(subtle, ink, 0.40f),
        ),
        contextSources = listOf(context1, context2, context3, context4, context5, context6, context7),
        usageGreen = success,
        usageBlue = info,
        usageOrange = attentionDot,
        usageRed = dangerStrong,
        projectIconRed = dangerStrong,
        projectIconOrange = attentionDot,
        projectIconYellow = context4,
        projectIconGreen = ok,
        projectIconBlue = context1,
        projectIconPurple = context3,
        projectIconPink = context6,
        projectIconSlate = context7,
    )
}

// ============================================================================
// 1. Paper (KettuAI/themes/themes/paper.json)
// ============================================================================

val PaperLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xFDFCF9),
    desk = hex(0xEFEDE6),
    card = hex(0xFFFFFF),
    subtle = hex(0xF2F0E9),
    raised = hex(0xFFFFFF),
    hover = hex(0x1C1B18, 0.05f),
    selected = hex(0x1C1B18, 0.075f),
    codeBlock = hex(0xF7F5EF),
    codeInlineBg = hex(0x1C1B18, 0.065f),
    planPaper = hex(0xF2F0EA),
    scrimRgb = hex(0x1C1B18),
    ink = hex(0x1C1B18),
    ink2 = hex(0x55534C),
    ink3 = hex(0x68655D),
    faint = hex(0x6E6B63),
    disabled = hex(0xA9A69D),
    iconInk = hex(0x68655D),
    line = hex(0x1C1B18, 0.12f),
    lineSubtle = hex(0x1C1B18, 0.075f),
    lineStrong = hex(0x1C1B18, 0.20f),
    selection = hex(0x2D5E91, 0.18f),
    searchMark = hex(0xF9D460, 0.55f),
    inkFill = hex(0x1C1B18),
    onFill = hex(0xFFFFFF),
    control = hex(0x2D5E91),
    switchOn = hex(0x2A79D7),
    attention = hex(0xA3441C),
    attentionDot = hex(0xD2622F),
    success = hex(0x2E7550),
    ok = hex(0x3C8A5E),
    successTint = hex(0xF2F7F5),
    warning = hex(0x8A6212),
    warningTint = hex(0xF8F6F1),
    danger = hex(0xAC3B2D),
    dangerStrong = hex(0xC24E3B),
    dangerTint = hex(0xFBF6F6),
    dangerBorder = hex(0xEED8D5),
    merged = hex(0x6F4C8E),
    info = hex(0x2D5E91),
    infoTint = hex(0xF2F5F8),
    heatHue = hex(0x55534C),
    heat0 = hex(0x1C1B18, 0.055f),
    context1 = hex(0x3E6C9B),
    context2 = hex(0x3D827D),
    context3 = hex(0x795A90),
    context4 = hex(0xC08E43),
    context5 = hex(0x45845D),
    context6 = hex(0xA75C56),
    context7 = hex(0x868073),
)

val PaperDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x1C1B18),
    desk = hex(0x121110),
    card = hex(0x262521),
    subtle = hex(0x2A2925),
    raised = hex(0x35342F),
    hover = hex(0xF4F3EE, 0.055f),
    selected = hex(0xF4F3EE, 0.09f),
    codeBlock = hex(0x181715),
    codeInlineBg = hex(0xF4F3EE, 0.085f),
    planPaper = hex(0x201F1C),
    scrimRgb = hex(0x000000),
    ink = hex(0xECEAE3),
    ink2 = hex(0xBAB7AD),
    ink3 = hex(0x9A978F),
    faint = hex(0x95928A),
    disabled = hex(0x5E5C56),
    iconInk = hex(0x9A978F),
    line = hex(0xF4F3EE, 0.10f),
    lineSubtle = hex(0xF4F3EE, 0.065f),
    lineStrong = hex(0xF4F3EE, 0.18f),
    selection = hex(0x80AADA, 0.28f),
    searchMark = hex(0xE1B850, 0.32f),
    inkFill = hex(0xECEAE3),
    onFill = hex(0x262521),
    control = hex(0x80AADA),
    switchOn = hex(0x3A8EE6),
    attention = hex(0xE8916A),
    attentionDot = hex(0xE8916A),
    success = hex(0x7DC196),
    ok = hex(0x97D3AC),
    successTint = hex(0x2F352D),
    warning = hex(0xD9B463),
    warningTint = hex(0x383328),
    danger = hex(0xEA8A7D),
    dangerStrong = hex(0xF2A497),
    dangerTint = hex(0x3A2F2A),
    dangerBorder = hex(0x593F39),
    merged = hex(0xB798D4),
    info = hex(0x80AADA),
    infoTint = hex(0x2F3234),
    heatHue = hex(0xBAB7AD),
    heat0 = hex(0xF4F3EE, 0.065f),
    context1 = hex(0x7EA9D5),
    context2 = hex(0x7EB7B3),
    context3 = hex(0xB497CB),
    context4 = hex(0xDDAE6C),
    context5 = hex(0x82BA95),
    context6 = hex(0xDE958E),
    context7 = hex(0xA49E91),
)

// ============================================================================
// 2. Catppuccin — Latte & Mocha (KettuAI/themes/themes/catppuccin.json)
// ============================================================================

val CatppuccinLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xEFF1F5),
    desk = hex(0xE6E9EF),
    card = hex(0xF6F7FA),
    subtle = hex(0xDCE0E8),
    raised = hex(0xFFFFFF),
    hover = hex(0xDCE0E8, 0.72f),
    selected = hex(0xCCD0DA),
    codeBlock = hex(0xE6E9EF),
    codeInlineBg = hex(0xDCE0E8),
    planPaper = hex(0xE6E9EF),
    scrimRgb = hex(0x11111B),
    ink = hex(0x4C4F69),
    ink2 = hex(0x55576F),
    ink3 = hex(0x5E6177),
    faint = hex(0x64677D),
    disabled = hex(0x8C8FA1),
    iconInk = hex(0x5E6177),
    line = hex(0x4C4F69, 0.14f),
    lineSubtle = hex(0x4C4F69, 0.085f),
    lineStrong = hex(0x4C4F69, 0.24f),
    selection = hex(0x7C7F93, 0.25f),
    searchMark = hex(0xDF8E1D, 0.26f),
    inkFill = hex(0x4C4F69),
    onFill = hex(0xEFF1F5),
    control = hex(0x1E66F5),
    switchOn = hex(0x1E66F5),
    attention = hex(0xB44401),
    attentionDot = hex(0xFE640B),
    success = hex(0x1E7800),
    ok = hex(0x40A02B),
    successTint = hex(0xE5ECE9),
    warning = hex(0x955B01),
    warningTint = hex(0xEEEBE8),
    danger = hex(0xC60033),
    dangerStrong = hex(0xD20F39),
    dangerTint = hex(0xEEE6EC),
    dangerBorder = hex(0xE9C4CF),
    merged = hex(0x771DDA),
    info = hex(0x0C56E4),
    infoTint = hex(0xE2E9F5),
    heatHue = hex(0x1E66F5),
    heat0 = hex(0x4C4F69, 0.085f),
    context1 = hex(0x1E66F5),
    context2 = hex(0x179299),
    context3 = hex(0x8839EF),
    context4 = hex(0xDF8E1D),
    context5 = hex(0x40A02B),
    context6 = hex(0xEA76CB),
    context7 = hex(0x8C8FA1),
)

val CatppuccinDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x1E1E2E),
    desk = hex(0x181825),
    card = hex(0x282839),
    subtle = hex(0x313244),
    raised = hex(0x45475A),
    hover = hex(0x313244, 0.78f),
    selected = hex(0x45475A),
    codeBlock = hex(0x181825),
    codeInlineBg = hex(0x313244),
    planPaper = hex(0x1E1E2E),
    scrimRgb = hex(0x11111B),
    ink = hex(0xCDD6F4),
    ink2 = hex(0xBAC2DE),
    ink3 = hex(0xA6ADC8),
    faint = hex(0x9399B2),
    disabled = hex(0x6C7086),
    iconInk = hex(0xA6ADC8),
    line = hex(0xCDD6F4, 0.11f),
    lineSubtle = hex(0xCDD6F4, 0.075f),
    lineStrong = hex(0xCDD6F4, 0.18f),
    selection = hex(0x9399B2, 0.30f),
    searchMark = hex(0xF9E2AF, 0.26f),
    inkFill = hex(0xBAC2DE),
    onFill = hex(0x1E1E2E),
    control = hex(0x89B4FA),
    switchOn = hex(0x89B4FA),
    attention = hex(0xFAB387),
    attentionDot = hex(0xFAB387),
    success = hex(0xA6E3A1),
    ok = hex(0x89D88B),
    successTint = hex(0x30333F),
    warning = hex(0xF9E2AF),
    warningTint = hex(0x353340),
    danger = hex(0xF38BA8),
    dangerStrong = hex(0xF37799),
    dangerTint = hex(0x322D3F),
    dangerBorder = hex(0x594054),
    merged = hex(0xCDA8F9),
    info = hex(0x89B4FA),
    infoTint = hex(0x2E3045),
    heatHue = hex(0x89B4FA),
    heat0 = hex(0xCDD6F4, 0.08f),
    context1 = hex(0x89B4FA),
    context2 = hex(0x94E2D5),
    context3 = hex(0xCBA6F7),
    context4 = hex(0xF9E2AF),
    context5 = hex(0xA6E3A1),
    context6 = hex(0xF5C2E7),
    context7 = hex(0x9399B2),
)

// ============================================================================
// 3. Gruvbox (KettuAI/themes/themes/gruvbox.json)
// ============================================================================

val GruvboxLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xFBF1C7),
    desk = hex(0xF2E5BC),
    card = hex(0xFDF6D8),
    subtle = hex(0xEBDBB2),
    raised = hex(0xFFFBE6),
    hover = hex(0xEBDBB2, 0.72f),
    selected = hex(0xD5C4A1),
    codeBlock = hex(0xF2E5BC),
    codeInlineBg = hex(0xEBDBB2),
    planPaper = hex(0xF2E5BC),
    scrimRgb = hex(0x1D2021),
    ink = hex(0x3C3836),
    ink2 = hex(0x504945),
    ink3 = hex(0x665C54),
    faint = hex(0x706459),
    disabled = hex(0xA89984),
    iconInk = hex(0x665C54),
    line = hex(0x3C3836, 0.12f),
    lineSubtle = hex(0x3C3836, 0.075f),
    lineStrong = hex(0x3C3836, 0.21f),
    selection = hex(0x7C6F64, 0.30f),
    searchMark = hex(0xD79921, 0.28f),
    inkFill = hex(0x403C3A),
    onFill = hex(0xFBF1C7),
    control = hex(0x076678),
    switchOn = hex(0x076678),
    attention = hex(0xAF3A03),
    attentionDot = hex(0xD65D0E),
    success = hex(0x6D6801),
    ok = hex(0x79740E),
    successTint = hex(0xF3EABC),
    warning = hex(0x8F5A00),
    warningTint = hex(0xF7EABC),
    danger = hex(0x9D0006),
    dangerStrong = hex(0xCC241D),
    dangerTint = hex(0xF6E5BD),
    dangerBorder = hex(0xE8C1A0),
    merged = hex(0x833466),
    info = hex(0x076678),
    infoTint = hex(0xECE9C2),
    heatHue = hex(0x458588),
    heat0 = hex(0x3C3836, 0.075f),
    context1 = hex(0x458588),
    context2 = hex(0x689D6A),
    context3 = hex(0xB16286),
    context4 = hex(0xD79921),
    context5 = hex(0x98971A),
    context6 = hex(0xD65D0E),
    context7 = hex(0x928374),
)

val GruvboxDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x282828),
    desk = hex(0x1D2021),
    card = hex(0x32302F),
    subtle = hex(0x3C3836),
    raised = hex(0x46413E),
    hover = hex(0x3C3836, 0.80f),
    selected = hex(0x46413E),
    codeBlock = hex(0x2D2C2C),
    codeInlineBg = hex(0x3C3836),
    planPaper = hex(0x282828),
    scrimRgb = hex(0x1D2021),
    ink = hex(0xEBDBB2),
    ink2 = hex(0xD5C4A1),
    ink3 = hex(0xBDAE93),
    faint = hex(0xA89984),
    disabled = hex(0x7C6F64),
    iconInk = hex(0xBDAE93),
    line = hex(0xEBDBB2, 0.105f),
    lineSubtle = hex(0xEBDBB2, 0.065f),
    lineStrong = hex(0xEBDBB2, 0.17f),
    selection = hex(0xA89984, 0.35f),
    searchMark = hex(0xFABD2F, 0.31f),
    inkFill = hex(0xDBCBA2),
    onFill = hex(0x32302F),
    control = hex(0x83A598),
    switchOn = hex(0x83A598),
    attention = hex(0xFE8019),
    attentionDot = hex(0xFE8019),
    success = hex(0xB8BB26),
    ok = hex(0xB8BB26),
    successTint = hex(0x3A382E),
    warning = hex(0xFABD2F),
    warningTint = hex(0x3E382F),
    danger = hex(0xFF7B67),
    dangerStrong = hex(0xFB4934),
    dangerTint = hex(0x3C312F),
    dangerBorder = hex(0x623630),
    merged = hex(0xE899AE),
    info = hex(0x8FB2A4),
    infoTint = hex(0x373735),
    heatHue = hex(0x83A598),
    heat0 = hex(0xEBDBB2, 0.07f),
    context1 = hex(0x83A598),
    context2 = hex(0x8EC07C),
    context3 = hex(0xD3869B),
    context4 = hex(0xFABD2F),
    context5 = hex(0xB8BB26),
    context6 = hex(0xFE8019),
    context7 = hex(0x928374),
)

// ============================================================================
// 4. Nord (KettuAI/themes/themes/nord.json)
// ============================================================================

val NordLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xECEFF4),
    desk = hex(0xE5E9F0),
    card = hex(0xF5F7FA),
    subtle = hex(0xD8DEE9),
    raised = hex(0xFFFFFF),
    hover = hex(0xD8DEE9, 0.72f),
    selected = hex(0xC9CFDA),
    codeBlock = hex(0xE5E9F0),
    codeInlineBg = hex(0xD8DEE9),
    planPaper = hex(0xE5E9F0),
    scrimRgb = hex(0x2E3440),
    ink = hex(0x2E3440),
    ink2 = hex(0x3B4252),
    ink3 = hex(0x4C566A),
    faint = hex(0x5B6882),
    disabled = hex(0x8D99AF),
    iconInk = hex(0x4C566A),
    line = hex(0x2E3440, 0.115f),
    lineSubtle = hex(0x2E3440, 0.07f),
    lineStrong = hex(0x2E3440, 0.205f),
    selection = hex(0x5E81AC, 0.235f),
    searchMark = hex(0xEBCB8B, 0.68f),
    inkFill = hex(0x2E3440),
    onFill = hex(0xECEFF4),
    control = hex(0x42638C),
    switchOn = hex(0x5E81AC),
    attention = hex(0x9A5641),
    attentionDot = hex(0xD08770),
    success = hex(0x576F41),
    ok = hex(0x6D8C54),
    successTint = hex(0xE8ECEE),
    warning = hex(0x816424),
    warningTint = hex(0xECEDEE),
    danger = hex(0x9E444E),
    dangerStrong = hex(0xBF616A),
    dangerTint = hex(0xEAE8ED),
    dangerBorder = hex(0xE3D3D8),
    merged = hex(0x6F4D69),
    info = hex(0x42638C),
    infoTint = hex(0xE3E8F0),
    heatHue = hex(0x5E81AC),
    heat0 = hex(0x2E3440, 0.07f),
    context1 = hex(0x5E81AC),
    context2 = hex(0x64908F),
    context3 = hex(0xB48EAD),
    context4 = hex(0xD08770),
    context5 = hex(0x7C9666),
    context6 = hex(0xBF616A),
    context7 = hex(0x7B869C),
)

val NordDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x2E3440),
    desk = hex(0x292E3A),
    card = hex(0x353B49),
    subtle = hex(0x3B4252),
    raised = hex(0x434C5E),
    hover = hex(0x3B4252, 0.80f),
    selected = hex(0x434C5E),
    codeBlock = hex(0x323845),
    codeInlineBg = hex(0x3B4252),
    planPaper = hex(0x2E3440),
    scrimRgb = hex(0x1E222B),
    ink = hex(0xECEFF4),
    ink2 = hex(0xD8DEE9),
    ink3 = hex(0xAAAFBA),
    faint = hex(0xA1A6B0),
    disabled = hex(0x616E88),
    iconInk = hex(0xAAAFBA),
    line = hex(0xECEFF4, 0.095f),
    lineSubtle = hex(0xECEFF4, 0.06f),
    lineStrong = hex(0xECEFF4, 0.16f),
    selection = hex(0x88C0D0, 0.255f),
    searchMark = hex(0xEBCB8B, 0.31f),
    inkFill = hex(0xD8DEE9),
    onFill = hex(0x2E3440),
    control = hex(0x88C0D0),
    switchOn = hex(0x88C0D0),
    attention = hex(0xDE947C),
    attentionDot = hex(0xD08770),
    success = hex(0xA3BE8C),
    ok = hex(0xA3BE8C),
    successTint = hex(0x3C434D),
    warning = hex(0xEBCB8B),
    warningTint = hex(0x40444D),
    danger = hex(0xF6939A),
    dangerStrong = hex(0xBF616A),
    dangerTint = hex(0x3C3D4B),
    dangerBorder = hex(0x564451),
    merged = hex(0xD8B1D1),
    info = hex(0x88C0D0),
    infoTint = hex(0x3A4351),
    heatHue = hex(0x88C0D0),
    heat0 = hex(0xECEFF4, 0.065f),
    context1 = hex(0x81A1C1),
    context2 = hex(0x8FBCBB),
    context3 = hex(0xB48EAD),
    context4 = hex(0xEBCB8B),
    context5 = hex(0xA3BE8C),
    context6 = hex(0xBF616A),
    context7 = hex(0x8D929D),
)

// ============================================================================
// 5. Rosé Pine — Dawn & Main (KettuAI/themes/themes/rose-pine.json)
// ============================================================================

val RosePineLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xFAF4ED),
    desk = hex(0xF2E9E1),
    card = hex(0xFFFAF3),
    subtle = hex(0xEFE5DC),
    raised = hex(0xFFFFFF),
    hover = hex(0xF2E9E1, 0.80f),
    selected = hex(0xDFDAD9),
    codeBlock = hex(0xF5EEE6),
    codeInlineBg = hex(0xF2E9E1),
    planPaper = hex(0xFAF4ED),
    scrimRgb = hex(0x191724),
    ink = hex(0x464261),
    ink2 = hex(0x605C79),
    ink3 = hex(0x6A6683),
    faint = hex(0x706C8A),
    disabled = hex(0x9893A5),
    iconInk = hex(0x6A6683),
    line = hex(0x464261, 0.125f),
    lineSubtle = hex(0x464261, 0.075f),
    lineStrong = hex(0x464261, 0.22f),
    selection = hex(0x6E6A86, 0.20f),
    searchMark = hex(0xEA9D34, 0.295f),
    inkFill = hex(0x464261),
    onFill = hex(0xFAF4ED),
    control = hex(0x6C5683),
    switchOn = hex(0x907AA9),
    attention = hex(0xA85855),
    attentionDot = hex(0xD7827E),
    success = hex(0x286983),
    ok = hex(0x286983),
    successTint = hex(0xF2F1EC),
    warning = hex(0x9D6200),
    warningTint = hex(0xFEF4E8),
    danger = hex(0x9F5067),
    dangerStrong = hex(0xB4637A),
    dangerTint = hex(0xFBF2ED),
    dangerBorder = hex(0xF0DCDB),
    merged = hex(0x6C5683),
    info = hex(0x377580),
    infoTint = hex(0xF5F4EE),
    heatHue = hex(0x56949F),
    heat0 = hex(0x464261, 0.075f),
    context1 = hex(0x56949F),
    context2 = hex(0x286983),
    context3 = hex(0x907AA9),
    context4 = hex(0xEA9D34),
    context5 = hex(0xD7827E),
    context6 = hex(0xB4637A),
    context7 = hex(0x9893A5),
)

val RosePineDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x191724),
    desk = hex(0x14121E),
    card = hex(0x1F1D2E),
    subtle = hex(0x26233A),
    raised = hex(0x2E2B41),
    hover = hex(0x26233A, 0.80f),
    selected = hex(0x2E2B41),
    codeBlock = hex(0x1F1D2E),
    codeInlineBg = hex(0x26233A),
    planPaper = hex(0x191724),
    scrimRgb = hex(0x110F1A),
    ink = hex(0xE0DEF4),
    ink2 = hex(0x9692B0),
    ink3 = hex(0x908CAA),
    faint = hex(0x908CAA),
    disabled = hex(0x6E6A86),
    iconInk = hex(0x908CAA),
    line = hex(0xE0DEF4, 0.11f),
    lineSubtle = hex(0xE0DEF4, 0.075f),
    lineStrong = hex(0xE0DEF4, 0.175f),
    selection = hex(0x6E6A86, 0.45f),
    searchMark = hex(0xF6C177, 0.295f),
    inkFill = hex(0xD0CEE3),
    onFill = hex(0x191724),
    control = hex(0xC4A7E7),
    switchOn = hex(0xC4A7E7),
    attention = hex(0xEBBCBA),
    attentionDot = hex(0xEBBCBA),
    success = hex(0x4394B5),
    ok = hex(0x9CCFD8),
    successTint = hex(0x202234),
    warning = hex(0xF6C177),
    warningTint = hex(0x2C2732),
    danger = hex(0xEB6F92),
    dangerStrong = hex(0xEB6F92),
    dangerTint = hex(0x292133),
    dangerBorder = hex(0x503146),
    merged = hex(0xC4A7E7),
    info = hex(0x9CCFD8),
    infoTint = hex(0x272838),
    heatHue = hex(0x9CCFD8),
    heat0 = hex(0xE0DEF4, 0.08f),
    context1 = hex(0x9CCFD8),
    context2 = hex(0x31748F),
    context3 = hex(0xC4A7E7),
    context4 = hex(0xF6C177),
    context5 = hex(0xEBBCBA),
    context6 = hex(0xEB6F92),
    context7 = hex(0x908CAA),
)

// ============================================================================
// 6. Solarized (KettuAI/themes/themes/solarized.json)
// ============================================================================

val SolarizedLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xFDF6E3),
    desk = hex(0xEEE8D5),
    card = hex(0xFFFDF5),
    subtle = hex(0xE6E0CD),
    raised = hex(0xFFFFFF),
    hover = hex(0xE6E0CD, 0.72f),
    selected = hex(0xDED8C5),
    codeBlock = hex(0xEEE8D5),
    codeInlineBg = hex(0xE6E0CD),
    planPaper = hex(0xEEE8D5),
    scrimRgb = hex(0x002B36),
    ink = hex(0x4C6168),
    ink2 = hex(0x586E75),
    ink3 = hex(0x657B83),
    faint = hex(0x748990),
    disabled = hex(0x93A1A1),
    iconInk = hex(0x657B83),
    line = hex(0x586E75, 0.16f),
    lineSubtle = hex(0x586E75, 0.10f),
    lineStrong = hex(0x586E75, 0.275f),
    selection = hex(0x268BD2, 0.22f),
    searchMark = hex(0xB58900, 0.215f),
    inkFill = hex(0x44595F),
    onFill = hex(0xFDF6E3),
    control = hex(0x0167A4),
    switchOn = hex(0x268BD2),
    attention = hex(0xBA3D00),
    attentionDot = hex(0xCB4B16),
    success = hex(0x606E00),
    ok = hex(0x859900),
    successTint = hex(0xF6F0D5),
    warning = hex(0x836300),
    warningTint = hex(0xF9EFD5),
    danger = hex(0xC51119),
    dangerStrong = hex(0xDC322F),
    dangerTint = hex(0xFBECDA),
    dangerBorder = hex(0xF6CFBF),
    merged = hex(0x5355A6),
    info = hex(0x0167A4),
    infoTint = hex(0xF0F0E2),
    heatHue = hex(0x268BD2),
    heat0 = hex(0x586E75, 0.10f),
    context1 = hex(0x268BD2),
    context2 = hex(0x2AA198),
    context3 = hex(0x6C71C4),
    context4 = hex(0xB58900),
    context5 = hex(0x859900),
    context6 = hex(0xD33682),
    context7 = hex(0x657B83),
)

val SolarizedDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x002B36),
    desk = hex(0x00252F),
    card = hex(0x04313C),
    subtle = hex(0x073642),
    raised = hex(0x113E4A),
    hover = hex(0x073642, 0.80f),
    selected = hex(0x113E4A),
    codeBlock = hex(0x022E3A),
    codeInlineBg = hex(0x073642),
    planPaper = hex(0x002B36),
    scrimRgb = hex(0x001B22),
    ink = hex(0x98A6A6),
    ink2 = hex(0x839496),
    ink3 = hex(0x768B8E),
    faint = hex(0x6D8285),
    disabled = hex(0x586E75),
    iconInk = hex(0x839496),
    line = hex(0x93A1A1, 0.165f),
    lineSubtle = hex(0x93A1A1, 0.105f),
    lineStrong = hex(0x93A1A1, 0.265f),
    selection = hex(0x268BD2, 0.20f),
    searchMark = hex(0xB58900, 0.22f),
    inkFill = hex(0x93A1A1),
    onFill = hex(0x04313C),
    control = hex(0x49A9F2),
    switchOn = hex(0x268BD2),
    attention = hex(0xF06D3E),
    attentionDot = hex(0xCB4B16),
    success = hex(0x8EA31A),
    ok = hex(0x859900),
    successTint = hex(0x0C3738),
    warning = hex(0xBF921A),
    warningTint = hex(0x0F3638),
    danger = hex(0xFF685D),
    dangerStrong = hex(0xDC322F),
    dangerTint = hex(0x0F313B),
    dangerBorder = hex(0x383139),
    merged = hex(0x949CF3),
    info = hex(0x49A9F2),
    infoTint = hex(0x063645),
    heatHue = hex(0x268BD2),
    heat0 = hex(0x93A1A1, 0.115f),
    context1 = hex(0x268BD2),
    context2 = hex(0x2AA198),
    context3 = hex(0x6C71C4),
    context4 = hex(0xB58900),
    context5 = hex(0x859900),
    context6 = hex(0xD33682),
    context7 = hex(0x839496),
)

// ============================================================================
// 7. Tokyo Night — Day & Night (KettuAI/themes/themes/tokyo-night.json)
// ============================================================================

val TokyoNightLightColors: KettuColors = buildThemedColors(
    isDark = false,
    app = hex(0xE6E7ED),
    desk = hex(0xD6D8DF),
    card = hex(0xF0F1F5),
    subtle = hex(0xDCDEE3),
    raised = hex(0xF7F8FB),
    hover = hex(0xCDCED1, 0.72f),
    selected = hex(0xC1C2C7),
    codeBlock = hex(0xE1E2E8),
    codeInlineBg = hex(0xDCDEE3),
    planPaper = hex(0xDCDEE3),
    scrimRgb = hex(0x101014),
    ink = hex(0x343B58),
    ink2 = hex(0x474E6E),
    ink3 = hex(0x505673),
    faint = hex(0x5C5D6B),
    disabled = hex(0x9DA0AB),
    iconInk = hex(0x707280),
    line = hex(0x343B58, 0.125f),
    lineSubtle = hex(0x343B58, 0.075f),
    lineStrong = hex(0x343B58, 0.215f),
    selection = hex(0x2959AA, 0.18f),
    searchMark = hex(0xE0AF68, 0.44f),
    inkFill = hex(0x383F5C),
    onFill = hex(0xE6E7ED),
    control = hex(0x2959AA),
    switchOn = hex(0x2959AA),
    attention = hex(0x914B22),
    attentionDot = hex(0x965027),
    success = hex(0x385F0D),
    ok = hex(0x33635C),
    successTint = hex(0xDCDFE0),
    warning = hex(0x845301),
    warningTint = hex(0xE1DFE0),
    danger = hex(0x89404F),
    dangerStrong = hex(0x8C4351),
    dangerTint = hex(0xE2DFE5),
    dangerBorder = hex(0xD4C6CE),
    merged = hex(0x5A3E8E),
    info = hex(0x2959AA),
    infoTint = hex(0xDBDEE9),
    heatHue = hex(0x2959AA),
    heat0 = hex(0x343B58, 0.075f),
    context1 = hex(0x2959AA),
    context2 = hex(0x006C86),
    context3 = hex(0x5A3E8E),
    context4 = hex(0x8F5E15),
    context5 = hex(0x385F0D),
    context6 = hex(0x8C4351),
    context7 = hex(0x707280),
)

val TokyoNightDarkColors: KettuColors = buildThemedColors(
    isDark = true,
    app = hex(0x1A1B26),
    desk = hex(0x16161E),
    card = hex(0x202330),
    subtle = hex(0x292E42),
    raised = hex(0x363B54),
    hover = hex(0x292E42, 0.80f),
    selected = hex(0x363B54),
    codeBlock = hex(0x16161E),
    codeInlineBg = hex(0x292E42),
    planPaper = hex(0x1A1B26),
    scrimRgb = hex(0x101014),
    ink = hex(0xC0CAF5),
    ink2 = hex(0xA9B1D6),
    ink3 = hex(0x9AA5CE),
    faint = hex(0x8589A7),
    disabled = hex(0x545C7E),
    iconInk = hex(0x787C99),
    line = hex(0xC0CAF5, 0.115f),
    lineSubtle = hex(0xC0CAF5, 0.075f),
    lineStrong = hex(0xC0CAF5, 0.19f),
    selection = hex(0x7AA2F7, 0.28f),
    searchMark = hex(0xE0AF68, 0.335f),
    inkFill = hex(0xB0BAE4),
    onFill = hex(0x202330),
    control = hex(0x7AA2F7),
    switchOn = hex(0x7AA2F7),
    attention = hex(0xFF9E64),
    attentionDot = hex(0xFF9E64),
    success = hex(0x9ECE6A),
    ok = hex(0x73DACA),
    successTint = hex(0x282D33),
    warning = hex(0xE0AF68),
    warningTint = hex(0x2C2B33),
    danger = hex(0xF7768E),
    dangerStrong = hex(0xF7768E),
    dangerTint = hex(0x2B2735),
    dangerBorder = hex(0x543747),
    merged = hex(0xBB9AF7),
    info = hex(0x7AA2F7),
    infoTint = hex(0x252B3C),
    heatHue = hex(0x7AA2F7),
    heat0 = hex(0xC0CAF5, 0.085f),
    context1 = hex(0x7AA2F7),
    context2 = hex(0x7DCFFF),
    context3 = hex(0xBB9AF7),
    context4 = hex(0xE0AF68),
    context5 = hex(0x9ECE6A),
    context6 = hex(0xF7768E),
    context7 = hex(0x787C99),
)
