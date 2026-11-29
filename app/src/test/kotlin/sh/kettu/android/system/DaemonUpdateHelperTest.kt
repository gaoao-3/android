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
}
