package sh.kettu.android.ui.composer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.theme.KettuIcon
import sh.kettu.kit.model.ConfigOption

/**
 * Unit tests for permission mode labels, compact composer pill copy, icons, full-access detection,
 * and pending switch labels across Google Antigravity (`agy`) and other harnesses.
 */
class PermissionModePresentationTest {

    @Test
    fun `localizes Antigravity and Claude permission modes cleanly in Chinese and English`() {
        val defaultChoice = ConfigOption.Choice("default", "Default")
        val acceptEditsChoice = ConfigOption.Choice("accept-edits", "Accept edits")
        val autoChoice = ConfigOption.Choice("auto", "Auto")
        val planChoice = ConfigOption.Choice("plan", "Plan")
        val fullAccessChoice = ConfigOption.Choice("dangerously-skip-permissions", "Full access")

        assertEquals("编辑前询问", localizedPermissionModeLabel(defaultChoice, isZh = true))
        assertEquals("自动接受编辑", localizedPermissionModeLabel(acceptEditsChoice, isZh = true))
        assertEquals("自动模式", localizedPermissionModeLabel(autoChoice, isZh = true))
        assertEquals("规划模式", localizedPermissionModeLabel(planChoice, isZh = true))
        assertEquals("完全访问", localizedPermissionModeLabel(fullAccessChoice, isZh = true))

        assertEquals("Auto", localizedPermissionModeLabel(autoChoice, isZh = false))
        assertEquals("Full access", localizedPermissionModeLabel(fullAccessChoice, isZh = false))
    }

    @Test
    fun `formats compact composer pill labels for native agy auto and other modes`() {
        val prev = KettuStrings.currentLocale
        try {
            KettuStrings.currentLocale = "zh-CN"
            assertEquals("自动", compactModeLabel("auto", "Auto"))
            assertEquals("接受编辑", compactModeLabel("accept-edits", "Accept edits"))
            assertEquals("完全访问", compactModeLabel("dangerously-skip-permissions", "Full access"))
            assertEquals("计划", compactModeLabel("plan", "Plan"))
            assertEquals("提问", compactModeLabel("default", "Default"))

            KettuStrings.currentLocale = "en"
            assertEquals("Auto", compactModeLabel("auto", "Auto"))
            assertEquals("Auto-edit", compactModeLabel("accept-edits", "Accept edits"))
            assertEquals("Bypass", compactModeLabel("dangerously-skip-permissions", "Full access"))
            assertEquals("Plan", compactModeLabel("plan", "Plan"))
            assertEquals("Ask", compactModeLabel("default", "Default"))
        } finally {
            KettuStrings.currentLocale = prev
        }
    }

    @Test
    fun `assigns distinct icons and full-access classification for agy modes`() {
        assertFalse(isFullAccessMode("auto", "Auto"))
        assertFalse(isFullAccessMode("accept-edits", "Accept edits"))
        assertTrue(isFullAccessMode("dangerously-skip-permissions", "Full access"))

        assertEquals(KettuIcon.Shield, permissionModeIcon("default", "Ask before edits"))
        assertEquals(KettuIcon.Edit, permissionModeIcon("accept-edits", "Accept edits"))
        assertEquals(KettuIcon.ShieldCheck, permissionModeIcon("auto", "Auto"))
        assertEquals(KettuIcon.Eye, permissionModeIcon("plan", "Plan"))
        assertEquals(KettuIcon.Alert, permissionModeIcon("dangerously-skip-permissions", "Full access"))
    }

    @Test
    fun `formats pending mode switch wait labels in English and Chinese`() {
        assertEquals("切换中…", formatPendingModeWait("restarting", isZh = true))
        assertEquals("本轮结束后生效", formatPendingModeWait("turn", isZh = true))
        assertEquals("后台命令结束后生效", formatPendingModeWait("background", isZh = true))

        assertEquals("Switching…", formatPendingModeWait("restarting", isZh = false))
        assertEquals("After turn", formatPendingModeWait("turn", isZh = false))
        assertEquals("After commands", formatPendingModeWait("background", isZh = false))
    }
}
