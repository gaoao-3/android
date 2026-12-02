package sh.kettu.kit.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.kit.core.KettuJson

/**
 * Unit tests for Antigravity mode option pending state and permission card risk/reason metadata.
 */
class PermissionMetadataTest {

    @Test
    fun `decodes ConfigOption pending switch metadata and native agy auto mode`() {
        val json = """
            {
              "id": "mode",
              "name": "Mode",
              "category": "mode",
              "type": "select",
              "value": "auto",
              "choices": [
                { "value": "default", "name": "Default" },
                { "value": "accept-edits", "name": "Accept edits" },
                { "value": "auto", "name": "Auto", "description": "Approve edits and safe commands; ask before irreversible actions." },
                { "value": "plan", "name": "Plan" },
                { "value": "dangerously-skip-permissions", "name": "Full access" }
              ],
              "pending": {
                "value": "dangerously-skip-permissions",
                "wait": "turn"
              }
            }
        """.trimIndent()

        val option = KettuJson.decodeFromString<ConfigOption>(json)
        assertEquals(PermissionMode.AUTO, option.stringValue)
        assertEquals("Auto", option.valueName)
        assertEquals(
            ConfigOption.PendingConfig(
                value = ConfigValue.Text(PermissionMode.DANGEROUSLY_SKIP_PERMISSIONS),
                wait = "turn",
            ),
            option.pending,
        )
    }

    @Test
    fun `decodes PendingPermission risk level and escalation reason while keeping legacy payloads valid`() {
        val withMeta = KettuJson.decodeFromString<PendingPermission>(
            """
            {
              "requestId": "req-1",
              "options": [
                { "id": "allow", "name": "Allow", "kind": "allow_once" },
                { "id": "deny", "name": "Deny", "kind": "reject_once" }
              ],
              "risky": true,
              "risk": "destructive",
              "reason": "Deletes a core file or directory: package.json"
            }
            """.trimIndent(),
        )
        assertEquals(true, withMeta.risky)
        assertEquals("destructive", withMeta.risk)
        assertEquals("Deletes a core file or directory: package.json", withMeta.reason)

        val legacy = KettuJson.decodeFromString<PendingPermission>(
            """
            {
              "requestId": "req-2",
              "options": [
                { "id": "allow", "name": "Allow", "kind": "allow_once" }
              ]
            }
            """.trimIndent(),
        )
        assertNull(legacy.risky)
        assertNull(legacy.risk)
        assertNull(legacy.reason)
        assertTrue(legacy.options.single().kind.allows)
    }
}
