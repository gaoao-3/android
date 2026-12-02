package sh.kettu.android.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sh.kettu.android.app.KettuStrings
import java.io.File
import java.util.Locale

/**
 * User-selectable global typography preset for Kettu Android.
 * - [System]: Android system default typeface.
 * - [Sans]: Clean geometric sans-serif (`FontFamily.SansSerif`).
 * - [Serif]: Bundled `Source Serif 4` editorial typeface.
 * - [Mono]: Bundled `JetBrains Mono` monospace typeface.
 * - [Custom]: User-imported `.ttf` or `.otf` font file stored inside internal app storage.
 */
enum class KettuFontPreset(
    val key: String,
    val displayNameEn: String,
    val displayNameZh: String,
    val subtitleEn: String,
    val subtitleZh: String,
) {
    System("system", "System default", "跟随系统", "Matches device font", "与系统字体保持一致"),
    Sans("sans", "Clean Sans", "现代无衬线", "Crisp geometric sans", "清晰利落的无衬线体"),
    Serif("serif", "Source Serif", "优雅衬线", "Editorial reading serif", "适合长文阅读的衬线体"),
    Mono("mono", "JetBrains Mono", "等宽代码", "Developer monospace", "全局等宽代码风格"),
    Custom("custom", "Custom font", "自定义字体", "Imported .ttf / .otf", "已导入本地字体文件");

    fun localizedName(isZh: Boolean = KettuStrings.isChinese()): String =
        if (isZh) displayNameZh else displayNameEn

    fun localizedSubtitle(isZh: Boolean = KettuStrings.isChinese()): String =
        if (isZh) subtitleZh else subtitleEn

    companion object {
        val builtInPresets: List<KettuFontPreset> = listOf(System, Sans, Serif, Mono)

        fun fromKey(key: String?): KettuFontPreset =
            entries.firstOrNull { it.key == key } ?: System
    }
}

/** Persisted font preference configuration. */
@Immutable
data class KettuFontConfig(
    val preset: KettuFontPreset = KettuFontPreset.System,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val applyToCode: Boolean = false,
) {
    val hasCustomFont: Boolean
        get() = !customFontPath.isNullOrBlank()

    fun displayLabel(isZh: Boolean = KettuStrings.isChinese()): String =
        if (preset == KettuFontPreset.Custom && !customFontName.isNullOrBlank()) {
            customFontName.substringBeforeLast('.')
        } else {
            preset.localizedName(isZh)
        }

    companion object {
        val Default = KettuFontConfig()
    }
}

/**
 * Resolved immutable typography token table derived from the active UI & code [FontFamily].
 * Provided via [LocalKettuTypography] so switching fonts updates the entire app immediately.
 */
@Immutable
data class KettuTypography(
    val uiFontFamily: FontFamily,
    val codeFontFamily: FontFamily,
    val hello: TextStyle,
    val pageTitle: TextStyle,
    val navTitle: TextStyle,
    val rowTitle: TextStyle,
    val body: TextStyle,
    val facts: TextStyle,
    val section: TextStyle,
    val buttonSmall: TextStyle,
    val button: TextStyle,
    val buttonLarge: TextStyle,
    val pill: TextStyle,
    val tag: TextStyle,
    val proseGreeting: TextStyle,
    val code: TextStyle,
    val mono: TextStyle,
) {
    companion object {
        fun build(
            uiFontFamily: FontFamily = FontFamily.Default,
            codeFontFamily: FontFamily = KettuMonoFont,
            overrideGreetingSerif: Boolean = false,
        ): KettuTypography {
            val ff = uiFontFamily.takeUnless { it == FontFamily.Default }
            return KettuTypography(
                uiFontFamily = uiFontFamily,
                codeFontFamily = codeFontFamily,
                hello = TextStyle(fontFamily = ff, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
                pageTitle = TextStyle(fontFamily = ff, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
                navTitle = TextStyle(fontFamily = ff, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
                rowTitle = TextStyle(fontFamily = ff, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
                body = TextStyle(fontFamily = ff, fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 23.sp),
                facts = TextStyle(fontFamily = ff, fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
                section = TextStyle(fontFamily = ff, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
                buttonSmall = TextStyle(fontFamily = ff, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
                button = TextStyle(fontFamily = ff, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
                buttonLarge = TextStyle(fontFamily = ff, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
                pill = TextStyle(fontFamily = ff, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
                tag = TextStyle(fontFamily = ff, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
                proseGreeting = TextStyle(
                    fontFamily = if (overrideGreetingSerif && ff != null) ff else KettuSerifFont,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 30.sp,
                ),
                code = TextStyle(fontFamily = codeFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
                mono = TextStyle(fontFamily = codeFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
            )
        }

        val Default: KettuTypography = build()
    }
}

val LocalKettuTypography = staticCompositionLocalOf { KettuTypography.Default }
val LocalKettuFontConfig = staticCompositionLocalOf { KettuFontConfig.Default }
val LocalKettuCodeFontFamily = staticCompositionLocalOf<FontFamily> { KettuMonoFont }

/** Builds a Material 3 [Typography] applying [fontFamily] to all M3 text roles. */
fun buildMaterialTypography(fontFamily: FontFamily): Typography {
    if (fontFamily == FontFamily.Default) return Typography()
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily),
    )
}

/**
 * Validates and manages user-imported TrueType (`.ttf`) / OpenType (`.otf`) custom font files
 * inside internal app storage (`filesDir/custom_fonts/`).
 */
object CustomFontStorage {
    private const val DIR_NAME = "custom_fonts"
    private const val MAX_FONT_BYTES = 25L * 1024L * 1024L

    @Volatile
    private var cachedPath: String? = null

    @Volatile
    private var cachedFamily: FontFamily? = null

    /**
     * Checks whether the leading 4 bytes match a TrueType (`00 01 00 00` / `true`),
     * OpenType CFF (`OTTO`), or TrueType Collection (`ttcf`) font header.
     */
    fun isValidFontHeader(header: ByteArray): Boolean {
        if (header.size < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        val isTtf = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
        val tag = String(byteArrayOf(header[0], header[1], header[2], header[3]), Charsets.US_ASCII)
        return isTtf || tag == "OTTO" || tag == "true" || tag == "ttcf"
    }

    /** Resolves the active UI [FontFamily] for [config], falling back safely to system default. */
    fun resolveUiFontFamily(config: KettuFontConfig): FontFamily = when (config.preset) {
        KettuFontPreset.System -> FontFamily.Default
        KettuFontPreset.Sans -> FontFamily.SansSerif
        KettuFontPreset.Serif -> KettuSerifFont
        KettuFontPreset.Mono -> KettuMonoFont
        KettuFontPreset.Custom -> loadCustomFontFamily(config.customFontPath) ?: FontFamily.Default
    }

    /** Resolves the active code [FontFamily] (keeps JetBrains Mono unless `applyToCode` is on). */
    fun resolveCodeFontFamily(config: KettuFontConfig, uiFamily: FontFamily): FontFamily =
        if (config.applyToCode && config.preset != KettuFontPreset.System) uiFamily else KettuMonoFont

    /** Loads and caches a [FontFamily] from an internal custom font file path. */
    fun loadCustomFontFamily(path: String?): FontFamily? {
        if (path.isNullOrBlank()) return null
        if (cachedPath == path && cachedFamily != null) return cachedFamily
        val file = File(path)
        if (!file.isFile || !file.canRead()) return null
        return runCatching {
            val typeface = Typeface.createFromFile(file)
            FontFamily(typeface).also {
                cachedPath = path
                cachedFamily = it
            }
        }.getOrNull()
    }

    /**
     * Copies and validates a `.ttf` / `.otf` / `.ttc` font selected via Android's document picker.
     * Returns `(internalFilePath, displayFileName)` on success.
     */
    suspend fun importFromUri(
        context: Context,
        uri: Uri,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(context, uri)
                ?.takeIf { it.isNotBlank() }
                ?: "CustomFont.ttf"
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                .takeIf { it in setOf("ttf", "otf", "ttc") } ?: "ttf"

            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val tempFile = File(dir, "import_${System.currentTimeMillis()}.$ext")
            try {
                var totalBytes = 0L
                val head = ByteArray(4)
                var headFilled = 0
                resolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            if (headFilled < 4) {
                                val take = minOf(4 - headFilled, read)
                                System.arraycopy(buf, 0, head, headFilled, take)
                                headFilled += take
                            }
                            totalBytes += read
                            if (totalBytes > MAX_FONT_BYTES) {
                                throw IllegalArgumentException(
                                    if (KettuStrings.isChinese()) "字体文件不能超过 25 MB" else "Font file must be under 25 MB",
                                )
                            }
                            out.write(buf, 0, read)
                        }
                    }
                } ?: throw IllegalStateException(
                    if (KettuStrings.isChinese()) "无法读取所选字体文件" else "Could not open selected font file",
                )

                if (headFilled < 4 || !isValidFontHeader(head)) {
                    throw IllegalArgumentException(
                        if (KettuStrings.isChinese()) "请选择有效的 .ttf 或 .otf 字体文件" else "Please choose a valid .ttf or .otf font file",
                    )
                }

                // Verify Android's font engine can actually parse this file before committing.
                val loadedTypeface = runCatching { Typeface.createFromFile(tempFile) }.getOrNull()
                    ?: throw IllegalArgumentException(
                        if (KettuStrings.isChinese()) "系统无法解析该字体文件" else "Android could not load this font file",
                    )

                // Clean up previous imported fonts so storage stays tidy.
                dir.listFiles()?.forEach { old ->
                    if (old.absolutePath != tempFile.absolutePath) {
                        old.delete()
                    }
                }
                cachedPath = tempFile.absolutePath
                cachedFamily = FontFamily(loadedTypeface)
                tempFile.absolutePath to displayName
            } catch (t: Throwable) {
                tempFile.delete()
                throw t
            }
        }
    }

    /** Deletes any previously imported custom font files and clears the cache. */
    fun clearCustomFont(context: Context) {
        cachedPath = null
        cachedFamily = null
        runCatching {
            File(context.filesDir, DIR_NAME).listFiles()?.forEach { it.delete() }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
