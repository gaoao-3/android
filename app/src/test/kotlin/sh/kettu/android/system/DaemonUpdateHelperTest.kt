package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DaemonUpdateHelperTest {

    @Test
    fun extractsSemverFromRedirectLocation() {
        assertEquals(
            "0.1.37",
            DaemonUpdateHelper.extractReleaseVersionFromLocation("https://github.com/KettuAI/Kettu/releases/tag/v0.1.37"),
        )
        assertEquals(
            "0.2.0-beta.1",
            DaemonUpdateHelper.extractReleaseVersionFromLocation("https://download.kettu.sh/releases/tag/v0.2.0-beta.1/"),
        )
        assertNull(DaemonUpdateHelper.extractReleaseVersionFromLocation("https://kettu.sh/"))
    }

    @Test
    fun parsesForkLatestJsonPayload() {
        val payload = """
            {
              "version": "0.1.42-fluid1",
              "tag": "v0.1.42-fluid1",
              "releaseUrl": "https://github.com/gaoao-3/Kettu/releases/tag/v0.1.42-fluid1",
              "notes": "- Full headless daemon bundle\n- Android E2EE FCM push"
            }
        """.trimIndent()
        val parsed = DaemonUpdateHelper.parseLatestJson(payload, nowMs = 5678L)
        assertNotNull(parsed)
        assertEquals("0.1.42-fluid1", parsed!!.latestVersion)
        assertEquals("https://github.com/gaoao-3/Kettu/releases/tag/v0.1.42-fluid1", parsed.releaseUrl)
        assertTrue(parsed.releaseNotes!!.contains("Full headless daemon bundle"))
        assertEquals(5678L, parsed.checkedAtMs)
    }

    @Test
    fun parsesGitHubReleaseJsonPayload() {
        val payload = """
            {
              "tag_name": "v0.1.42-fluid1",
              "html_url": "https://github.com/gaoao-3/Kettu/releases/tag/v0.1.42-fluid1",
              "body": "### What's Changed\n- Fix web boot order"
            }
        """.trimIndent()
        val parsed = DaemonUpdateHelper.parseGitHubReleaseJson(payload, nowMs = 1234L)
        assertNotNull(parsed)
        assertEquals("0.1.42-fluid1", parsed!!.latestVersion)
        assertEquals("https://github.com/gaoao-3/Kettu/releases/tag/v0.1.42-fluid1", parsed.releaseUrl)
        assertTrue(parsed.releaseNotes!!.contains("Fix web boot order"))
    }

    @Test
    fun buildsForkInstallShellCommandWithMarkerAndTempFile() {
        val cmd = DaemonUpdateHelper.buildUpdateShellCommand()
        assertTrue(cmd.contains(DaemonUpdateHelper.OUTPUT_START_MARKER))
        assertTrue(cmd.contains(DaemonUpdateHelper.FORK_INSTALL_SCRIPT_URL))
        assertTrue(cmd.contains("mktemp"))
        assertTrue(cmd.contains("kettu update"))
    }

    @Test
    fun stripsAnsiEscapeSequencesAndCapsLogLines() {
        val raw = "\u001B[32mUpdating Kettu daemon\u001B[0m\r\n\u001B]0;title\u0007Verified checksums\nDone!"
        val lines = DaemonUpdateHelper.appendTerminalLog(emptyList(), raw, maxLines = 2)
        assertEquals(listOf("Verified checksums", "Done!"), lines)
    }

    @Test
    fun detectsAvailableUpdateOnlyWhenLatestIsNewer() {
        val state = DaemonUpdateState(
            latest = DaemonReleaseCheck(
                latestVersion = "0.1.42-fluid2",
                releaseUrl = "https://github.com/gaoao-3/Kettu/releases/tag/v0.1.42-fluid2",
            ),
        )
        assertTrue(state.hasUpdateFor("0.1.40"))
        assertTrue(state.hasUpdateFor("0.1.42-fluid1"))
        assertFalse(state.hasUpdateFor("0.1.42-fluid2"))
        assertFalse(state.hasUpdateFor("0.1.42-fluid10"))
        assertFalse(state.hasUpdateFor("0.1.43"))
    }

    @Test
    fun filtersLoginBannerFastfetchAndEchoedCommandBeforeStartMarker() {
        val raw = buildString {
            append("Icons: Yaru [GTK2/3/4]\r\n")
            append("CPU: AMD Ryzen 7 5800H\r\n")
            append("hina ~/数据盘 00:03 > printf '%s\\n' '__KETTU_UPDATE_BEGIN__'; kettu update\r\n")
            append("__KETTU_UPDATE_BEGIN__\r\n")
            append("\u001B[32mDownloading Kettu 0.1.38...\u001B[0m\r\n")
            append("Restarting kettu service...\r\n")
        }
        val (seen, lines) = DaemonUpdateHelper.extractCleanUpdateLines(raw)
        assertTrue(seen)
        assertEquals(
            listOf("Downloading Kettu 0.1.38...", "Restarting kettu service..."),
            lines,
        )
    }

    @Test
    fun returnsMarkerNotSeenBeforeCommandExecutes() {
        val raw = "CPU: AMD Ryzen 7 5800H\r\nhina > printf '%s\\n' '__KETTU_UPDATE_BEGIN__'; kettu update"
        val (seen, lines) = DaemonUpdateHelper.extractCleanUpdateLines(raw)
        assertFalse(seen)
        assertEquals(2, lines.size)
    }
}
