package sh.kettu.android.ui.session

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.kit.model.PlanEntry
import sh.kettu.kit.model.PlanItem
import sh.kettu.kit.model.PreparedInfo
import sh.kettu.kit.model.SessionAttention
import sh.kettu.kit.model.SessionOrigin
import sh.kettu.kit.model.SessionStatus
import sh.kettu.kit.model.SessionSummary

class SessionTopChromeLayoutTest {

    @Test
    fun `resting top chrome height remains constant across todo drawer expand and collapse frames`() {
        val restingBasePx = 312
        val drawerFramesPx = listOf(0, 28, 96, 184, 260, 320, 240, 140, 44, 0)

        for (drawerPx in drawerFramesPx) {
            val totalChromePx = restingBasePx + drawerPx
            assertEquals(
                restingBasePx,
                computeRestingTopChromeHeightPx(
                    totalChromeHeightPx = totalChromePx,
                    transientOverlayHeightPx = drawerPx,
                ),
            )
        }
    }

    @Test
    fun `resting top chrome height reflects sibling banners while drawer stays expanded`() {
        val baseWithoutStatusPx = 312
        val statusStripPx = 92
        val expandedDrawerPx = 280

        assertEquals(
            baseWithoutStatusPx + statusStripPx,
            computeRestingTopChromeHeightPx(
                totalChromeHeightPx = baseWithoutStatusPx + statusStripPx + expandedDrawerPx,
                transientOverlayHeightPx = expandedDrawerPx,
            ),
        )
    }

    @Test
    fun `resting top chrome height clamps negative or oversize overlay values safely`() {
        assertEquals(312, computeRestingTopChromeHeightPx(312, -16))
        assertEquals(0, computeRestingTopChromeHeightPx(120, 400))
        assertEquals(0, computeRestingTopChromeHeightPx(0, 0))
    }

    @Test
    fun `floating plan capsule returns null when plan is missing or empty`() {
        assertNull(resolveFloatingPlanPresentation(null))
        assertNull(resolveFloatingPlanPresentation(PlanEntry(id = "p0", items = emptyList())))
    }

    @Test
    fun `floating plan capsule prefers in-progress step and extracts first non-blank line`() {
        val plan = PlanEntry(
            id = "p1",
            items = listOf(
                PlanItem(content = "Done step", status = PlanItem.Status.COMPLETED),
                PlanItem(content = "Pending step", status = PlanItem.Status.PENDING),
                PlanItem(content = "\n  Build floating capsule \nDetails on second line", status = PlanItem.Status.IN_PROGRESS),
            ),
        )

        val pres = resolveFloatingPlanPresentation(plan)!!
        assertEquals(1, pres.completed)
        assertEquals(3, pres.total)
        assertEquals("Build floating capsule", pres.activeSummary)
        assertFalse(pres.allCompleted)
    }

    @Test
    fun `floating plan capsule falls back to pending and handles all-completed plans`() {
        val pendingPlan = PlanEntry(
            id = "p2",
            items = listOf(
                PlanItem(content = "Step 1", status = PlanItem.Status.COMPLETED),
                PlanItem(content = "Step 2", status = PlanItem.Status.PENDING),
            ),
        )
        val pendingPres = resolveFloatingPlanPresentation(pendingPlan)!!
        assertEquals(1, pendingPres.completed)
        assertEquals(2, pendingPres.total)
        assertEquals("Step 2", pendingPres.activeSummary)
        assertFalse(pendingPres.allCompleted)

        val donePlan = PlanEntry(
            id = "p3",
            items = listOf(
                PlanItem(content = "Step 1", status = PlanItem.Status.COMPLETED),
                PlanItem(content = "Step 2", status = PlanItem.Status.COMPLETED),
            ),
        )
        val donePres = resolveFloatingPlanPresentation(donePlan)!!
        assertEquals(2, donePres.completed)
        assertEquals(2, donePres.total)
        assertNull(donePres.activeSummary)
        assertTrue(donePres.allCompleted)
    }

    @Test
    fun `floating plan bottom clearance and popover height cap adapt to plan presence and IME`() {
        assertEquals(0, computeFloatingPlanBottomClearanceDp(hasPlan = false))
        assertTrue(computeFloatingPlanBottomClearanceDp(hasPlan = true) > 0)
        assertTrue(
            computeFloatingPlanPopoverMaxHeightDp(imeVisible = true) <
                computeFloatingPlanPopoverMaxHeightDp(imeVisible = false),
        )
    }

    @Test
    fun `floating sub-sessions presentation filters, sorts waiting and running first, and counts badges`() {
        fun sample(
            id: String,
            parentId: String? = "parent-1",
            status: SessionStatus = SessionStatus.READY,
            attention: SessionAttention = SessionAttention.NONE,
            permissionCount: Int = 0,
            origin: SessionOrigin = SessionOrigin.USER,
            updatedAt: Double = 100.0,
            prepared: PreparedInfo? = null,
            title: String? = "Title $id",
        ) = SessionSummary(
            id = id,
            agentId = "claude-code",
            projectPath = "/repo",
            title = title,
            status = status,
            attention = attention,
            permissionCount = permissionCount,
            createdAt = 50.0,
            updatedAt = updatedAt,
            origin = origin,
            parentId = parentId,
            prepared = prepared,
        )

        val sessions = listOf(
            sample(id = "other-parent", parentId = "parent-2"),
            sample(id = "archived", updatedAt = 999.0),
            sample(id = "prepared", prepared = PreparedInfo(openedAt = 10.0)),
            sample(id = "idle-old", updatedAt = 200.0),
            sample(id = "idle-new", updatedAt = 400.0),
            sample(id = "running-sub", status = SessionStatus.RUNNING, origin = SessionOrigin.SUBAGENT, updatedAt = 150.0),
            sample(id = "waiting-sub", status = SessionStatus.AWAITING_PERMISSION, permissionCount = 1, updatedAt = 120.0),
        )

        val pres = resolveFloatingSubSessionsPresentation(
            sessions = sessions,
            parentSessionId = "parent-1",
            isArchived = { it == "archived" },
        )!!

        assertEquals(listOf("waiting-sub", "running-sub", "idle-new", "idle-old"), pres.items.map { it.id })
        assertEquals(4, pres.total)
        assertEquals(1, pres.waitingCount)
        assertEquals(1, pres.runningCount)
        assertEquals(1, pres.subAgentCount)
        assertEquals("Title waiting-sub", pres.leadTitle)

        assertNull(
            resolveFloatingSubSessionsPresentation(
                sessions = listOf(sample(id = "other", parentId = "parent-2")),
                parentSessionId = "parent-1",
            ),
        )
    }

    @Test
    fun `floating popover toggle keeps todo and sub-sessions popovers mutually exclusive`() {
        assertEquals(
            ComposerFloatingPopover.PLAN,
            toggleFloatingPopover(ComposerFloatingPopover.NONE, ComposerFloatingPopover.PLAN),
        )
        assertEquals(
            ComposerFloatingPopover.SUB_SESSIONS,
            toggleFloatingPopover(ComposerFloatingPopover.PLAN, ComposerFloatingPopover.SUB_SESSIONS),
        )
        assertEquals(
            ComposerFloatingPopover.NONE,
            toggleFloatingPopover(ComposerFloatingPopover.SUB_SESSIONS, ComposerFloatingPopover.SUB_SESSIONS),
        )
    }
}
