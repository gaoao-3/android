package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppLocaleBridgeTest {

    @Test
    fun `normalizes Chinese, English, and system locale tags consistently`() {
        assertEquals(AppLocaleBridge.SYSTEM, AppLocaleBridge.normalizeLocaleCode(null))
        assertEquals(AppLocaleBridge.SYSTEM, AppLocaleBridge.normalizeLocaleCode(""))
        assertEquals(AppLocaleBridge.SYSTEM, AppLocaleBridge.normalizeLocaleCode("system"))
        assertEquals(AppLocaleBridge.ENGLISH, AppLocaleBridge.normalizeLocaleCode("en"))
        assertEquals(AppLocaleBridge.ENGLISH, AppLocaleBridge.normalizeLocaleCode("en-US"))
        assertEquals(AppLocaleBridge.ENGLISH, AppLocaleBridge.normalizeLocaleCode("EN_gb"))
        assertEquals(AppLocaleBridge.CHINESE_SIMPLIFIED, AppLocaleBridge.normalizeLocaleCode("zh"))
        assertEquals(AppLocaleBridge.CHINESE_SIMPLIFIED, AppLocaleBridge.normalizeLocaleCode("zh-CN"))
        assertEquals(AppLocaleBridge.CHINESE_SIMPLIFIED, AppLocaleBridge.normalizeLocaleCode("zh-Hans-CN"))
        assertEquals(AppLocaleBridge.SYSTEM, AppLocaleBridge.normalizeLocaleCode("fr-FR"))
    }
}
