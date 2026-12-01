package sh.kettu.android.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.android.theme.AgentMarkArt
import sh.kettu.android.theme.normalizeHarnessMarkId
import sh.kettu.kit.model.LastTurn
import sh.kettu.kit.model.PlanItem
import sh.kettu.kit.model.PlanProgress
import sh.kettu.kit.model.SessionStatus
import sh.kettu.kit.model.SessionSummary

class FluidCloudReducerTest {

    private fun makeSession(
        id: String = "s1",
        agentId: String = "antigravity",
        title: String = "流体云开发",
        status: SessionStatus = SessionStatus.RUNNING,
        permissionCount: Int = 0,
        updatedAt: Double = 2_000.0,
        turnStartedAt: Double? = 1_000.0,
        plan: PlanProgress? = null,
        lastTurn: LastTurn? = null,
    ): HostSessionRef = HostSessionRef(
        hostId = "h1",
        hostName = "hina-SER",
        session = SessionSummary(
            id = id,
            agentId = agentId,
            projectPath = "/work/demo",
            title = title,
            status = status,
            permissionCount = permissionCount,
            updatedAt = updatedAt,
            plan = plan,
            turnStartedAt = turnStartedAt,
            lastTurn = lastTurn,
        ),
    )

    @Test
    fun stripsMarkdownIntoCleanSingleLineSummary() {
        val raw = """
            ### ✅ 已完成改动
            ```kotlin
            val ignored = 42
            ```
            - 接入 **sessions.outline** 与 [sessions.outputs](https://kettu.sh)
            > 支持 `ColorOS 17` 流体云卡片摘要
        """.trimIndent()

        val cleaned = FluidCloudMarkdown.stripMarkdownSummary(raw)
        assertEquals("✅ 已完成改动 接入 sessions.outline 与 sessions.outputs 支持 ColorOS 17 流体云卡片摘要", cleaned)
    }

    @Test
    fun enforcesTurnIsolationForLiveReplyAndShowsFinalSummaryOnDone() {
        val reducer = FluidCloudReducer()
        val key = "h1:s1"

        // Turn 1 finished with an old reply; now Turn 2 starts (turnStartedAt = 2000) with stale digest from turn 1000.
        val staleDigest = mapOf(
            key to FluidSessionDigest(
                latestPrompt = "帮我加上流体云摘要",
                latestReply = "上一轮的旧回复不应泄露",
                lastTurnMs = 12_500L,
                replyUpdatedForTurn = 1_000L,
            ),
        )
        val runningSnap = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.RUNNING, turnStartedAt = 2_000.0)),
            digestsByKey = staleDigest,
            zh = true,
            nowMs = 5_000L,
        )
        assertNotNull(runningSnap)
        assertEquals(FluidCloudReducer.Kind.RUNNING, runningSnap!!.kind)
        assertEquals("帮我加上流体云摘要", runningSnap.userPrompt)
        assertNull(runningSnap.replySummary, "Stale reply from prior turn must not leak during RUNNING")

        // Turn 2 finishes and new reply arrives.
        val doneDigest = mapOf(
            key to FluidSessionDigest(
                latestPrompt = "帮我加上流体云摘要",
                latestReply = "已完整落地提问与回复摘要",
                lastTurnMs = 18_400L,
                replyUpdatedForTurn = 2_000L,
            ),
        )
        val doneSnap = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.READY, turnStartedAt = null)),
            digestsByKey = doneDigest,
            zh = true,
            nowMs = 20_000L,
        )
        assertNotNull(doneSnap)
        assertEquals(FluidCloudReducer.Kind.DONE, doneSnap!!.kind)
        assertEquals("已完整落地提问与回复摘要", doneSnap.replySummary)
        assertEquals(18_400L, doneSnap.lastTurnMs)
        assertTrue(doneSnap.subtitle.startsWith("答: 已完整落地提问与回复摘要"))
    }

    @Test
    fun suppressesCompletedTodosOnSubsequentTurnAfterSingleCelebration() {
        val reducer = FluidCloudReducer()
        val key = "h1:s1"
        val incompletePlan = PlanProgress(
            done = 1,
            total = 2,
            current = PlanProgress.Step(index = 1, text = "编写测试"),
        )
        val completedPlan = PlanProgress(
            done = 2,
            total = 2,
        )
        val completedTodos = listOf(
            PlanItem("实现功能", status = PlanItem.Status.COMPLETED),
            PlanItem("编写测试", status = PlanItem.Status.COMPLETED),
        )

        // 1. Running with incomplete plan -> plan visible.
        val snap1 = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.RUNNING, turnStartedAt = 1_000.0, plan = incompletePlan)),
            zh = true,
            nowMs = 2_000L,
        )
        assertEquals(1, snap1?.progressDone)
        assertEquals(2, snap1?.progressTotal)

        // 2. Finishes with 2/2 -> celebrated once on DONE.
        val snap2 = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.READY, turnStartedAt = null, plan = completedPlan)),
            digestsByKey = mapOf(key to FluidSessionDigest(todoItems = completedTodos)),
            zh = true,
            nowMs = 3_000L,
        )
        assertEquals(FluidCloudReducer.Kind.DONE, snap2?.kind)
        assertEquals(2, snap2?.progressDone)
        assertEquals(2, snap2?.progressTotal)
        assertEquals(2, snap2?.todoItems?.size)

        // 3. Subsequent turn starts while Kettu still retains the old 2/2 plan -> suppressed!
        val snap3 = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.RUNNING, turnStartedAt = 5_000.0, plan = completedPlan)),
            digestsByKey = mapOf(key to FluidSessionDigest(todoItems = completedTodos)),
            zh = true,
            nowMs = 6_000L,
        )
        assertEquals(FluidCloudReducer.Kind.RUNNING, snap3?.kind)
        assertNull(snap3?.progressDone)
        assertNull(snap3?.progressTotal)
        assertTrue(snap3?.todoItems.isNullOrEmpty())
    }

    @Test
    fun resolvesOfficialBundledHarnessMarksForCommonAgentIds() {
        val pairs = listOf(
            "antigravity" to "antigravity",
            "claude" to "claude-code",
            "claude-code~work" to "claude-code",
            "codex" to "codex",
            "gemini-cli" to "gemini",
            "opencode" to "opencode",
            "deepseek-harness" to "deepseek",
            "kimi-code" to "kimi",
            "pi" to "pi",
        )
        for ((input, expectedKey) in pairs) {
            val normalized = normalizeHarnessMarkId(input)
            assertEquals(expectedKey, normalized)
            assertNotNull(AgentMarkArt.of(normalized), "Expected official AgentMarkArt for $input -> $normalized")
        }
    }

    @Test
    fun suppressesActiveAndFinishedIslandWhileViewingSessionInForeground() {
        val reducer = FluidCloudReducer()
        val key = "h1:s1"

        // 1. Running while actively viewed in foreground -> suppressed (no island).
        val suppressedRunning = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.RUNNING, turnStartedAt = 1_000.0)),
            suppressedKeys = setOf(key),
            zh = true,
            nowMs = 2_000L,
        )
        assertNull(suppressedRunning)

        // 2. User switches to background (no longer suppressed) -> RUNNING island appears immediately.
        val bgRunning = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.RUNNING, turnStartedAt = 1_000.0)),
            suppressedKeys = emptySet(),
            zh = true,
            nowMs = 3_000L,
        )
        assertEquals(FluidCloudReducer.Kind.RUNNING, bgRunning?.kind)

        // 3. Finishes while user is in background -> DONE island appears.
        val bgDone = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.READY, turnStartedAt = null)),
            suppressedKeys = emptySet(),
            zh = true,
            nowMs = 4_000L,
        )
        assertEquals(FluidCloudReducer.Kind.DONE, bgDone?.kind)

        // 4. User taps island and opens that session in foreground -> DONE island clears immediately.
        val fgOpened = reducer.reduce(
            allSessions = listOf(makeSession(status = SessionStatus.READY, turnStartedAt = null)),
            suppressedKeys = setOf(key),
            zh = true,
            nowMs = 5_000L,
        )
        assertNull(fgOpened)

        // 5. Next turn runs and finishes while user stays on that session -> DONE does not pop up.
        assertNull(
            reducer.reduce(
                allSessions = listOf(makeSession(status = SessionStatus.RUNNING, turnStartedAt = 6_000.0)),
                suppressedKeys = setOf(key),
                zh = true,
                nowMs = 6_500L,
            ),
        )
        assertNull(
            reducer.reduce(
                allSessions = listOf(makeSession(status = SessionStatus.READY, turnStartedAt = null)),
                suppressedKeys = setOf(key),
                zh = true,
                nowMs = 7_000L,
            ),
        )
    }

    @Test
    fun aggregatesConcurrentHeterogeneousAgentsWithStickyLeadAndMixedChip() {
        val reducer = FluidCloudReducer()

        // 1. Two running sessions: s1 starts first and becomes sticky lead.
        val s1 = makeSession(id = "s1", agentId = "antigravity", title = "整理 Android PR", status = SessionStatus.RUNNING, updatedAt = 2_000.0, turnStartedAt = 1_000.0, plan = PlanProgress(done = 2, total = 4))
        val s2 = makeSession(id = "s2", agentId = "codex", title = "跑全量单测", status = SessionStatus.RUNNING, updatedAt = 2_500.0, turnStartedAt = 900.0)
        val snap1 = reducer.reduce(allSessions = listOf(s1, s2), zh = true, nowMs = 3_000L)
        assertNotNull(snap1)
        assertEquals(FluidCloudReducer.Kind.RUNNING, snap1!!.kind)
        assertEquals("s1", snap1.sessionId)
        assertEquals("2运行中", snap1.shortChip)
        assertTrue(snap1.isMultiSession)
        assertTrue(snap1.isHeterogeneousAgents)
        assertTrue(snap1.openOverviewOnTap)
        assertEquals(2, snap1.concurrentSessions.size)
        assertEquals("2 个任务运行中", snap1.title)

        // 2. Session s2 streams a newer updatedAt -> sticky lead stays s1 without thrashing!
        val s2Newer = makeSession(id = "s2", agentId = "codex", title = "跑全量单测", status = SessionStatus.RUNNING, updatedAt = 9_999.0, turnStartedAt = 900.0)
        val snap2 = reducer.reduce(allSessions = listOf(s1, s2Newer), zh = true, nowMs = 4_000L)
        assertEquals("s1", snap2!!.sessionId)

        // 3. A 3rd Claude session requests permission -> mixed chip "1批·2跑", single waiting session opens directly!
        val s3Wait = makeSession(id = "s3", agentId = "claude-code", title = "修复登录回调", status = SessionStatus.AWAITING_PERMISSION, permissionCount = 1, updatedAt = 10_000.0, turnStartedAt = 3_000.0)
        val snap3 = reducer.reduce(allSessions = listOf(s1, s2Newer, s3Wait), zh = true, nowMs = 5_000L)
        assertNotNull(snap3)
        assertEquals(FluidCloudReducer.Kind.WAITING, snap3!!.kind)
        assertEquals("s3", snap3.sessionId)
        assertEquals("1批·2跑", snap3.shortChip)
        assertTrue(snap3.isMultiSession)
        assertTrue(snap3.isHeterogeneousAgents)
        assertEquals(false, snap3.openOverviewOnTap, "Single unique waiting session should deep-link directly")
        assertEquals(3, snap3.concurrentSessions.size)
        assertEquals("1 项待审批 · 2 个运行中", snap3.title)
        assertTrue(snap3.subtitle.contains("Claude"))
        assertTrue(snap3.subtitle.contains("Antigravity"))
        assertTrue(snap3.subtitle.contains("Codex"))

        // 4. Two homogeneous Claude sessions running -> keeps Claude mark (isHeterogeneousAgents = false).
        val c1 = makeSession(id = "c1", agentId = "claude-code", title = "任务一", status = SessionStatus.RUNNING, turnStartedAt = 1_000.0)
        val c2 = makeSession(id = "c2", agentId = "claude", title = "任务二", status = SessionStatus.RUNNING, turnStartedAt = 900.0)
        val snap4 = FluidCloudReducer().reduce(allSessions = listOf(c1, c2), zh = true, nowMs = 6_000L)
        assertTrue(snap4!!.isMultiSession)
        assertEquals(false, snap4.isHeterogeneousAgents)
    }

    @Test
    fun infersCompactSmartRunningPillAndAttachesWaitingApprovalForSingleSession() {
        assertEquals("测试中", FluidCloudReducer.inferRunningShortChip("运行单元测试", null, zh = true))
        assertEquals("Testing", FluidCloudReducer.inferRunningShortChip("Run vitest suite", null, zh = false))
        assertEquals("跑命令", FluidCloudReducer.inferRunningShortChip("./gradlew assembleRelease", null, zh = true))
        assertEquals("改代码", FluidCloudReducer.inferRunningShortChip("Edit SessionScreen.kt", null, zh = true))
        assertEquals("查代码", FluidCloudReducer.inferRunningShortChip("Search grep usages", null, zh = true))
        assertEquals("思考中", FluidCloudReducer.inferRunningShortChip("Analyze architecture plan", null, zh = true))
        assertEquals("运行中", FluidCloudReducer.inferRunningShortChip(null, null, zh = true))

        val reducer = FluidCloudReducer()
        val waiting = makeSession(
            id = "s-wait",
            status = SessionStatus.AWAITING_PERMISSION,
            permissionCount = 1,
            turnStartedAt = 1_000.0,
        )
        val approval = FluidCloudReducer.PendingApprovalAction(
            allowOnce = sh.kettu.kit.push.HostAttention.AllowOnce(requestId = "req-42", optionId = "allow_once"),
            requireBiometricForAllow = false,
        )
        val snap = reducer.reduce(
            allSessions = listOf(waiting),
            pendingApprovalsByKey = mapOf("h1:s-wait" to approval),
            zh = true,
            nowMs = 2_000L,
        )
        assertNotNull(snap)
        assertEquals(FluidCloudReducer.Kind.WAITING, snap!!.kind)
        assertEquals(approval, snap.pendingApproval)

        // Multi-session WAITING hides inline single-session approval buttons to prevent mis-taps.
        val running = makeSession(id = "s-run", status = SessionStatus.RUNNING, turnStartedAt = 1_500.0)
        val multiSnap = reducer.reduce(
            allSessions = listOf(waiting, running),
            pendingApprovalsByKey = mapOf("h1:s-wait" to approval),
            zh = true,
            nowMs = 3_000L,
        )
        assertNotNull(multiSnap)
        assertEquals(null, multiSnap!!.pendingApproval)
    }
}
