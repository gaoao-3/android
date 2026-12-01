package sh.kettu.kit.update

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppUpdateTest {
    @Test
    fun `semver comparison handles multi-digit versions and prereleases`() {
        assertTrue(AppUpdateHelper.isNewer("0.0.3", "0.0.2"))
        assertTrue(AppUpdateHelper.isNewer("0.0.10", "0.0.2"))
        assertTrue(AppUpdateHelper.isNewer("0.1.0", "0.0.99"))
        assertTrue(AppUpdateHelper.isNewer("v1.0.0", "0.9.9"))
        assertFalse(AppUpdateHelper.isNewer("0.0.2", "0.0.2"))
        assertFalse(AppUpdateHelper.isNewer("0.0.1", "0.0.2"))
        assertTrue(AppUpdateHelper.isNewer("0.0.3", "0.0.3-beta.1"))
        assertFalse(AppUpdateHelper.isNewer("0.0.3-beta.1", "0.0.3"))
        assertTrue(AppUpdateHelper.isNewer("0.0.16-fluid2", "0.0.16-fluid1"))
        assertTrue(AppUpdateHelper.isNewer("0.0.16-fluid10", "0.0.16-fluid2"))
        assertFalse(AppUpdateHelper.isNewer("0.0.16-fluid2", "0.0.16-fluid10"))
        assertTrue(AppUpdateHelper.isNewer("0.0.16-fluid1", "0.0.15-fluid20"))
        assertFalse(AppUpdateHelper.isNewer("not-a-version", "0.0.2"))
    }

    @Test
    fun `trusted download url allows fork releases and rejects unrelated github repos`() {
        assertTrue(
            AppUpdateHelper.isTrustedDownloadUrl(
                "https://github.com/gaoao-3/android/releases/download/v0.0.16-fluid2/Kettu-0.0.16-fluid2-release.apk",
            ),
        )
        assertTrue(
            AppUpdateHelper.isTrustedDownloadUrl(
                "https://github.com/gaoao-3/android/releases/latest/download/Kettu.apk",
            ),
        )
        assertTrue(
            AppUpdateHelper.isTrustedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-2e65be/12345/apk",
            ),
        )
        assertTrue(
            AppUpdateHelper.isTrustedDownloadUrl(
                "https://release-assets.githubusercontent.com/github-production-release-asset/12345/apk",
            ),
        )
        assertFalse(
            AppUpdateHelper.isTrustedDownloadUrl(
                "https://github.com/someone-else/android/releases/download/v1.0.0/Kettu.apk",
            ),
        )
    }

    @Test
    fun `parseLatestJson validates trusted host and sha256`() {
        val validSha = "a".repeat(64)
        val json = """
            {
              "version": "0.0.3",
              "tag": "v0.0.3",
              "publishedAt": 1795620000000,
              "url": "https://download.kettu.sh/android/download/v0.0.3/Kettu.apk",
              "size": 15518548,
              "sha256": "$validSha",
              "notes": "## English\n- **In-app updates**: Check and install.\n\n## 简体中文\n- **在线更新**：自动检查并安装。"
            }
        """.trimIndent()
        val parsed = AppUpdateHelper.parseLatestJson(json)
        assertNotNull(parsed)
        assertEquals("0.0.3", parsed!!.version)
        assertEquals("v0.0.3", parsed.tag)
        assertEquals(15518548L, parsed.sizeBytes)
        assertEquals(validSha, parsed.sha256)
        assertEquals(listOf("In-app updates: Check and install."), parsed.localizedHighlights(chinese = false))
        assertEquals(listOf("在线更新：自动检查并安装。"), parsed.localizedHighlights(chinese = true))

        // 非官方域名必须拒绝
        val untrusted = json.replace("download.kettu.sh", "evil.example")
        assertNull(AppUpdateHelper.parseLatestJson(untrusted))

        // HTTP 明文下载必须拒绝
        val insecure = json.replace("https://", "http://")
        assertNull(AppUpdateHelper.parseLatestJson(insecure))

        // 非法 SHA-256 必须拒绝
        val badSha = json.replace(validSha, "short")
        assertNull(AppUpdateHelper.parseLatestJson(badSha))
    }

    @Test
    fun `sha256 verification and updater user agent`() {
        val actual = AppUpdateHelper.sha256Hex("hello kettu".toByteArray())
        assertTrue(AppUpdateHelper.verifySha256(actual, actual.uppercase()))
        assertFalse(AppUpdateHelper.verifySha256(actual, "0".repeat(64)))
        assertFalse(AppUpdateHelper.verifySha256(actual, null))

        assertEquals(
            "Kettu/0.0.3 (android; arm64_v8a)",
            AppUpdateHelper.buildUserAgent("v0.0.3", "arm64-v8a"),
        )
    }
}
