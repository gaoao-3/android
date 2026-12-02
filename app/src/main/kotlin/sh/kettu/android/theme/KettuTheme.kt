package sh.kettu.android.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import sh.kettu.android.R
import sh.kettu.android.system.KettuAppIcon
import sh.kettu.android.system.LocalKettuHaptics
import sh.kettu.android.system.rememberKettuHaptics

/** 应用内外观模式（跟随系统、浅色、深色）。 */
enum class AppearanceMode(val key: String) {
    System("system"),
    Light("light"),
    Dark("dark");

    companion object {
        fun fromKey(key: String?): AppearanceMode = entries.firstOrNull { it.key == key } ?: System
    }
}

/** 7 档文字大小，对应 iOS 端外观设置中的七档文字缩放（null 表示跟随系统）。 */
enum class TextSizeStep(val index: Int, val scale: Float, val label: String) {
    XSmall(0, 0.85f, "Extra Small"),
    Small(1, 0.92f, "Small"),
    Medium(2, 0.96f, "Medium"),
    Large(3, 1.00f, "Large"),
    XLarge(4, 1.08f, "Extra Large"),
    XXLarge(5, 1.18f, "XX Large"),
    XXXLarge(6, 1.30f, "XXX Large");

    companion object {
        fun fromIndex(index: Int?): TextSizeStep? = index?.let { i -> entries.firstOrNull { it.index == i } }
    }
}

val KettuMonoFont = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
)

val KettuSerifFont = FontFamily(
    Font(R.font.source_serif_4, FontWeight.Normal),
    Font(R.font.source_serif_4_italic, FontWeight.Normal, FontStyle.Italic),
)

/** 与 iOS Typography.swift 1:1 对应的字号体系，自动跟随用户选择的全局字体。 */
object KettuType {
    val hello: TextStyle @Composable get() = LocalKettuTypography.current.hello
    val pageTitle: TextStyle @Composable get() = LocalKettuTypography.current.pageTitle
    val navTitle: TextStyle @Composable get() = LocalKettuTypography.current.navTitle
    val rowTitle: TextStyle @Composable get() = LocalKettuTypography.current.rowTitle
    val body: TextStyle @Composable get() = LocalKettuTypography.current.body
    val facts: TextStyle @Composable get() = LocalKettuTypography.current.facts
    val section: TextStyle @Composable get() = LocalKettuTypography.current.section
    val buttonSmall: TextStyle @Composable get() = LocalKettuTypography.current.buttonSmall
    val button: TextStyle @Composable get() = LocalKettuTypography.current.button
    val buttonLarge: TextStyle @Composable get() = LocalKettuTypography.current.buttonLarge
    val pill: TextStyle @Composable get() = LocalKettuTypography.current.pill
    val tag: TextStyle @Composable get() = LocalKettuTypography.current.tag
    val proseGreeting: TextStyle @Composable get() = LocalKettuTypography.current.proseGreeting
    val code: TextStyle @Composable get() = LocalKettuTypography.current.code
    val mono: TextStyle @Composable get() = LocalKettuTypography.current.mono
}

/** 触发语言切换重组时的版本号，无需重启 Activity 即可当场刷新所有页面文案。 */
val LocalLanguageVersion = staticCompositionLocalOf { 0 }

/** Active user-selected app icon propagated to brand icon surfaces. */
val LocalKettuAppIcon = staticCompositionLocalOf { KettuAppIcon.Default }

/** Active user-selected color palette theme. */
val LocalKettuColorTheme = staticCompositionLocalOf { KettuColorTheme.Default }

@Composable
fun KettuTheme(
    appearance: AppearanceMode = AppearanceMode.System,
    colorTheme: KettuColorTheme = KettuColorTheme.Default,
    themeOptions: KettuThemeOptions = KettuThemeOptions.Default,
    fontConfig: KettuFontConfig = KettuFontConfig.Default,
    textSizeStep: TextSizeStep? = null,
    languageVersion: Int = 0,
    appIcon: KettuAppIcon = KettuAppIcon.Default,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isDark = when (appearance) {
        AppearanceMode.System -> isSystemInDarkTheme()
        AppearanceMode.Light -> false
        AppearanceMode.Dark -> true
    }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val colors = remember(colorTheme, themeOptions, isDark, configuration) {
        colorTheme.resolveColors(context = context, isDark = isDark, options = themeOptions)
    }
    val m3Scheme = remember(colorTheme, themeOptions, isDark, colors, configuration) {
        if (colorTheme == KettuColorTheme.Dynamic && colorTheme.isSupported() && !themeOptions.hasAdvancedOverrides) {
            colorTheme.resolveMaterialScheme(context = context, isDark = isDark, options = themeOptions)
        } else {
            kettuColorsToMaterialScheme(colors)
        }
    }

    val uiFontFamily = remember(fontConfig.preset, fontConfig.customFontPath) {
        CustomFontStorage.resolveUiFontFamily(fontConfig)
    }
    val codeFontFamily = remember(fontConfig.preset, fontConfig.customFontPath, fontConfig.applyToCode, uiFontFamily) {
        CustomFontStorage.resolveCodeFontFamily(fontConfig, uiFontFamily)
    }
    val kettuTypography = remember(uiFontFamily, codeFontFamily, fontConfig.preset) {
        KettuTypography.build(
            uiFontFamily = uiFontFamily,
            codeFontFamily = codeFontFamily,
            overrideGreetingSerif = fontConfig.preset == KettuFontPreset.Custom || fontConfig.preset == KettuFontPreset.Mono,
        )
    }
    val materialTypography = remember(uiFontFamily) {
        buildMaterialTypography(uiFontFamily)
    }

    val currentDensity = LocalDensity.current
    val effectiveDensity = if (textSizeStep != null) {
        Density(density = currentDensity.density, fontScale = textSizeStep.scale)
    } else {
        currentDensity
    }

    val haptics = rememberKettuHaptics(enabled = hapticsEnabled)
    val platformHapticFeedback = LocalHapticFeedback.current
    val effectiveHapticFeedback = if (hapticsEnabled) platformHapticFeedback else NoOpComposeHapticFeedback

    CompositionLocalProvider(
        LocalKettuColors provides colors,
        LocalKettuColorTheme provides colorTheme,
        LocalKettuThemeOptions provides themeOptions,
        LocalKettuFontConfig provides fontConfig,
        LocalKettuTypography provides kettuTypography,
        LocalKettuCodeFontFamily provides codeFontFamily,
        LocalDensity provides effectiveDensity,
        LocalLanguageVersion provides languageVersion,
        LocalKettuAppIcon provides appIcon,
        LocalKettuHaptics provides haptics,
        LocalHapticFeedback provides effectiveHapticFeedback,
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = materialTypography,
            content = content,
        )
    }
}

private object NoOpComposeHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/**
 * Lays the system bars out for Kettu's own light or dark, which can differ from the phone's, so
 * their icons stay readable over the app.
 */
@Composable
fun SystemBarsFollowTheme(activity: ComponentActivity) {
    val dark = Palette.colors.isDark
    DisposableEffect(activity, dark) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
        )
        onDispose { }
    }
}

// The scrims enableEdgeToEdge puts behind three-button navigation by default.
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
