package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import sh.kettu.android.app.SessionRef

class KettuShortcutsTest {

    @Test
    fun encodesAndParsesSessionShortcutIds() {
        val id = KettuShortcuts.sessionShortcutId(hostId = "mac-studio", sessionId = "sess:123:abc")
        assertEquals("session:mac-studio:sess:123:abc", id)
        assertEquals(
            SessionRef(hostId = "mac-studio", sessionId = "sess:123:abc"),
            KettuShortcuts.parseSessionShortcutId(id),
        )
        assertNull(KettuShortcuts.parseSessionShortcutId(null))
        assertNull(KettuShortcuts.parseSessionShortcutId(""))
        assertNull(KettuShortcuts.parseSessionShortcutId("kettu_new_session"))
        assertNull(KettuShortcuts.parseSessionShortcutId("session:onlyhost"))
        assertNull(KettuShortcuts.parseSessionShortcutId("session::missinghost"))
        assertNull(KettuShortcuts.parseSessionShortcutId("session:host:"))
    }

    @Test
    fun ranksWaitingThenRunningThenMostRecentAndDeduplicates() {
        val candidates = listOf(
            KettuShortcuts.SessionCandidate("h1", "Mac", "s_old_idle", "Old idle", 0, false, 100.0),
            KettuShortcuts.SessionCandidate("h1", "Mac", "s_recent_idle", "Recent idle", 0, false, 500.0),
            KettuShortcuts.SessionCandidate("h1", "Mac", "s_running", "Running task", 0, true, 200.0),
            KettuShortcuts.SessionCandidate("h2", "Linux", "s_waiting", "Needs approval", 2, true, 150.0),
            KettuShortcuts.SessionCandidate("h2", "Linux", "s_waiting", "Duplicate", 1, false, 10.0),
            KettuShortcuts.SessionCandidate("", "Bad", "s_blank", "Blank host", 1, true, 999.0),
        )

        val top3 = KettuShortcuts.selectShortcutSessions(candidates, maxCount = 3)
        assertEquals(listOf("s_waiting", "s_running", "s_recent_idle"), top3.map { it.sessionId })
    }
}
