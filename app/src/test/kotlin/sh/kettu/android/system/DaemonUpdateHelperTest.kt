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
    fun parsesGitHubReleaseJsonPayload() {
        val payload = """
            {
              "tag_name": "v0.1.37",
              "html_url": "https://github.com/KettuAI/Kettu/releases/tag/v0.1.37",
              "body": "### What's Changed\n- Fix web boot order"
            }
        """.trimIndent()
        val parsed = DaemonUpdateHelper.parseGitHubReleaseJson(payload, nowMs = 1234L)
        assertNotNull(parsed)
        assertEquals("0.1.37", parsed!!.latestVersion)
        assertEquals("https://github.com/KettuAI/Kettu/releases/tag/v0.1.37", parsed.releaseUrl)
        assertTrue(parsed.releaseNotes!!.contains("Fix web boot order"))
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
                latestVersion = "0.1.37",
                releaseUrl = "https://github.com/KettuAI/Kettu/releases/tag/v0.1.37",
            ),
        )
        assertTrue(state.hasUpdateFor("0.1.36"))
        assertFalse(state.hasUpdateFor("0.1.37"))
        assertFalse(state.hasUpdateFor("0.1.38"))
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
