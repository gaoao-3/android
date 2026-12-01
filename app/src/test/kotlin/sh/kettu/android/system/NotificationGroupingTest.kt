package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NotificationGroupingTest {

    @Test
    fun `returns null summary when zero or one notification is active in a group`() {
        assertNull(
            KettuNotificationManager.buildGroupSummaryPlan(
                groupKey = KettuNotificationManager.GROUP_ATTENTION,
                items = emptyList(),
                showDetails = true,
                zh = true,
            ),
        )
        assertNull(
            KettuNotificationManager.buildGroupSummaryPlan(
                groupKey = KettuNotificationManager.GROUP_UPDATES,
                items = listOf(KettuNotificationManager.GroupSummaryItem("Task done", "Reply ready")),
                showDetails = true,
                zh = false,
            ),
        )
    }

    @Test
    fun `builds localized InboxStyle summary for two or more attention items and caps at five lines`() {
        val items = (1..6).map { i ->
            KettuNotificationManager.GroupSummaryItem("Session $i · hina-SER", "Approve cmd $i")
        }
        val zhPlan = KettuNotificationManager.buildGroupSummaryPlan(
            groupKey = KettuNotificationManager.GROUP_ATTENTION,
            items = items,
            showDetails = true,
            zh = true,
        )
        assertNotNull(zhPlan)
        assertEquals("6 项待审批请求", zhPlan!!.title)
        assertEquals("待你处理 · 6 项", zhPlan.summaryText)
        assertEquals(5, zhPlan.inboxLines.size)
        assertEquals("Session 1 · hina-SER · Approve cmd 1", zhPlan.inboxLines.first())

        val enPlan = KettuNotificationManager.buildGroupSummaryPlan(
            groupKey = KettuNotificationManager.GROUP_UPDATES,
            items = items.take(3),
            showDetails = true,
            zh = false,
        )
        assertNotNull(enPlan)
        assertEquals("3 session updates", enPlan!!.title)
        assertEquals("Session updates · 3", enPlan.summaryText)
        assertEquals(3, enPlan.inboxLines.size)
    }

    @Test
    fun `redacts inbox lines when lock screen details are hidden`() {
        val items = listOf(
            KettuNotificationManager.GroupSummaryItem("Secret repo", "rm -rf build"),
            KettuNotificationManager.GroupSummaryItem("Prod deploy", "kubectl apply"),
        )
        val plan = KettuNotificationManager.buildGroupSummaryPlan(
            groupKey = KettuNotificationManager.GROUP_ATTENTION,
            items = items,
            showDetails = false,
            zh = true,
        )
        assertNotNull(plan)
        assertTrue(plan!!.inboxLines.isEmpty())
        assertEquals("有 2 项请求等待你确认", plan.redactedText)
    }
}
