package sh.kettu.android.system

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import java.util.Locale

/**
 * Bridges Kettu's in-app language preference ("system" | "en" | "zh-CN") with Android 13+ (API 33+)
 * system Per-App Language (`LocaleManager` + `android:localeConfig`).
 */
object AppLocaleBridge {

    const val SYSTEM = "system"
    const val ENGLISH = "en"
    const val CHINESE_SIMPLIFIED = "zh-CN"

    /** Normalizes any BCP-47 tag or legacy code into one of Kettu's supported locale keys. */
    fun normalizeLocaleCode(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals(SYSTEM, ignoreCase = true)) return SYSTEM
        val lower = trimmed.lowercase()
        return when {
            lower == "zh" || lower.startsWith("zh-") || lower.startsWith("zh_") -> CHINESE_SIMPLIFIED
            lower == "en" || lower.startsWith("en-") || lower.startsWith("en_") -> ENGLISH
            else -> SYSTEM
        }
    }

    /**
     * Reads Android 13+'s per-app locale setting for this package.
     * Returns `null` on Android 12 and below where system per-app language is unavailable.
     */
    fun readSystemAppLocale(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching {
            val manager = context.getSystemService(LocaleManager::class.java) ?: return null
            val locales = manager.applicationLocales
            if (locales.isEmpty) {
                SYSTEM
            } else {
                normalizeLocaleCode(locales.get(0)?.toLanguageTag())
            }
        }.getOrNull()
    }

    /** Applies the chosen Kettu locale code to Android 13+'s system Per-App Language store. */
    fun applySystemAppLocale(context: Context, localeCode: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val normalized = normalizeLocaleCode(localeCode)
        runCatching {
            val manager = context.getSystemService(LocaleManager::class.java) ?: return
            val target = if (normalized == SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(normalized)
            }
            if (manager.applicationLocales != target) {
                manager.applicationLocales = target
            }
        }
    }

    /** Returns the device's true system locale even when Kettu has an explicit per-app override. */
    fun readDeviceSystemLocale(context: Context): Locale {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sysLocale = runCatching {
                val manager = context.getSystemService(LocaleManager::class.java)
                val list = manager?.systemLocales
                if (list != null && !list.isEmpty) list.get(0) else null
            }.getOrNull()
            if (sysLocale != null) return sysLocale
        }
        return Locale.getDefault()
    }

    /**
     * Opens Android 13+'s per-app language settings screen for Kettu, falling back to the package's
     * App Details screen on custom ROMs that hide `ACTION_APP_LOCALE_SETTINGS`.
     */
    fun openSystemAppLocaleSettings(context: Context): Boolean {
        val pkgUri = Uri.fromParts("package", context.packageName, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeIntent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                data = pkgUri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(localeIntent) }.isSuccess) {
                return true
            }
        }
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = pkgUri
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(detailsIntent) }.isSuccess
    }
}
