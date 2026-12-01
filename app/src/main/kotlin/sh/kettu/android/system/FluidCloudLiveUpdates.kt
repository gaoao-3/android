package sh.kettu.android.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import sh.kettu.android.R
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.theme.normalizeHarnessMarkId
import sh.kettu.android.theme.renderAgentMarkBitmap
import sh.kettu.kit.model.LastTurn
import sh.kettu.kit.model.PlanItem
import sh.kettu.kit.model.PlanProgress
import sh.kettu.kit.model.SessionOrigin
import sh.kettu.kit.model.SessionStatus
import sh.kettu.kit.model.SessionSummary
import sh.kettu.kit.push.HostAttention
import sh.kettu.kit.push.NotificationChoices
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class HostSessionRef(
    val hostId: String,
    val hostName: String,
    val session: SessionSummary,
    val choices: NotificationChoices = NotificationChoices(),
)

/**
 * Conversation digest fetched asynchronously via `sessions.outline` & `sessions.outputs`,
 * keeping Fluid Cloud cards rich with the latest user prompt, Markdown-stripped reply summary,
 * turn duration, and detailed Todo items — with strict per-turn isolation.
 */
data class FluidSessionDigest(
    val latestPrompt: String? = null,
    val latestReply: String? = null,
    val lastTurnMs: Long? = null,
    val replyUpdatedForTurn: Long? = null,
    val todoItems: List<PlanItem> = emptyList(),
)

object FluidCloudMarkdown {
    private val FENCE_REGEX = Regex("```[\\s\\S]*?```")
    private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
    private val IMAGE_REGEX = Regex("!\\[([^\\]]*)]\\([^)]*\\)")
    private val LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]*\\)")
    private val HEADING_OR_QUOTE_REGEX = Regex("(?m)^\\s*(#{1,6}\\s+|>+\\s*|[-*+]\\s+|\\d+\\.\\s+)")
    private val EMPHASIS_REGEX = Regex("(\\*\\*|__|~~|\\*|_)")
    private val TABLE_SEP_REGEX = Regex("(?m)^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /** Cleans raw Markdown into a crisp single-paragraph summary suitable for Fluid Cloud & Lock Screen. */
    fun stripMarkdownSummary(raw: String?, maxChars: Int = 220): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace(FENCE_REGEX, " ")
            .replace(TABLE_SEP_REGEX, " ")
            .replace(IMAGE_REGEX, "$1")
            .replace(LINK_REGEX, "$1")
            .replace(INLINE_CODE_REGEX, "$1")
            .replace(HEADING_OR_QUOTE_REGEX, "")
            .replace(EMPHASIS_REGEX, "")
            .replace("|", " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        if (cleaned.isEmpty()) return null
        return if (cleaned.length > maxChars) cleaned.take(maxChars - 1).trimEnd() + "…" else cleaned
    }

    fun cleanPrompt(raw: String?, maxChars: Int = 120): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(WHITESPACE_REGEX, " ").trim()
        if (cleaned.isEmpty()) return null
        return if (cleaned.length > maxChars) cleaned.take(maxChars - 1).trimEnd() + "…" else cleaned
    }

    fun formatDuration(ms: Long): String {
        val secs = ms / 1000.0
        return if (secs >= 60.0) {
            val mins = (secs / 60.0).toInt()
            val remSecs = (secs % 60.0).toInt()
            "${mins}m${remSecs}s"
        } else {
            String.format(Locale.US, "%.1fs", secs)
        }
    }
}

/**
 * Pure state reducer for Fluid Cloud Live Updates (JVM-testable without Android framework).
 */
internal class FluidCloudReducer {

    companion object {
        const val DONE_KEEP_MS = 45_000L
        const val ERROR_KEEP_MS = 120_000L
        const val PUSH_WAITING_KEEP_MS = 300_000L

        /** Infers a compact status-bar pill label from the active step or description when no Todo count exists. */
        internal fun inferRunningShortChip(
            activeStep: String?,
            description: String?,
            zh: Boolean,
        ): String {
            val probe = listOfNotNull(activeStep, description)
                .joinToString(" ")
                .lowercase(Locale.US)
            if (probe.isBlank()) return if (zh) "运行中" else "Running"
            return when {
                probe.containsAny("test", "pytest", "vitest", "junit", "测试", "校验", "验证") ->
                    if (zh) "测试中" else "Testing"
                probe.containsAny("gradlew", "build", "compile", "bash", "shell", "command", "npm ", "pnpm ", "cargo ", "构建", "编译", "命令", "执行") ->
                    if (zh) "跑命令" else "Cmd"
                probe.containsAny("edit", "write", "patch", "refactor", "fix", "implement", "修改", "编辑", "写入", "重构", "修复", "实现") ->
                    if (zh) "改代码" else "Editing"
                probe.containsAny("read", "search", "grep", "inspect", "browse", "fetch", "阅读", "搜索", "查找", "检查", "读取") ->
                    if (zh) "查代码" else "Reading"
                probe.containsAny("think", "plan", "analy", "design", "思考", "分析", "规划", "设计") ->
                    if (zh) "思考中" else "Think"
                else -> if (zh) "运行中" else "Running"
            }.take(7)
        }

        private fun String.containsAny(vararg needles: String): Boolean =
            needles.any { this.contains(it) }
    }

    enum class Kind { IDLE, RUNNING, WAITING, DONE, ERROR }

    data class PendingApprovalAction(
        val allowOnce: HostAttention.AllowOnce,
        val requireBiometricForAllow: Boolean = false,
    )

    data class ConcurrentSessionSlice(
        val hostId: String,
        val sessionId: String,
        val agentId: String?,
        val agentLabel: String,
        val title: String,
        val isWaiting: Boolean,
        val progressDone: Int? = null,
        val progressTotal: Int? = null,
    )

    data class Snapshot(
        val kind: Kind,
        val shortChip: String,
        val title: String,
        val subtitle: String,
        val hostId: String?,
        val hostName: String?,
        val sessionId: String?,
        val agentId: String?,
        val agentLabel: String,
        val startedAtMs: Long?,
        val activeCount: Int = 0,
        val waitingCount: Int = 0,
        val progressDone: Int? = null,
        val progressTotal: Int? = null,
        val currentStepText: String? = null,
        val lastCompletedText: String? = null,
        val todoItems: List<PlanItem> = emptyList(),
        val userPrompt: String? = null,
        val replySummary: String? = null,
        val lastTurnMs: Long? = null,
        val lastReplyEcho: String? = null,
        val limitResetAtMs: Long? = null,
        val concurrentSessions: List<ConcurrentSessionSlice> = emptyList(),
        val isHeterogeneousAgents: Boolean = false,
        val openOverviewOnTap: Boolean = false,
        val pendingApproval: PendingApprovalAction? = null,
    ) {
        val isMultiSession: Boolean get() = concurrentSessions.size > 1
    }

    private data class RecentEvent(
        val ref: HostSessionRef,
        val observedAtMs: Long,
        val isError: Boolean,
        val isLimit: Boolean,
        val showCompletedPlan: Boolean,
    )

    private val previouslyActiveIds = mutableSetOf<String>()
    private val incompletePlanSeenInTurn = mutableSetOf<String>()
    private val completedPlanAlreadyShown = mutableMapOf<String, String>()
    private var stickyLeadKey: String? = null
    private var recentEvent: RecentEvent? = null
    private var dismissedAtMs: Long = 0L

    fun dismissTransient(nowMs: Long = System.currentTimeMillis()) {
        dismissedAtMs = nowMs
        recentEvent = null
    }

    fun pruneToKnownKeys(knownKeys: Set<String>) {
        previouslyActiveIds.retainAll(knownKeys)
        completedPlanAlreadyShown.keys.retainAll(knownKeys)
        incompletePlanSeenInTurn.retainAll(knownKeys)
        if (stickyLeadKey != null && stickyLeadKey !in knownKeys) stickyLeadKey = null
        recentEvent?.let { ev ->
            if ("${ev.ref.hostId}:${ev.ref.session.id}" !in knownKeys) recentEvent = null
        }
    }

    fun removeHost(hostId: String) {
        val prefix = "$hostId:"
        previouslyActiveIds.removeAll { it.startsWith(prefix) }
        completedPlanAlreadyShown.keys.removeAll { it.startsWith(prefix) }
        incompletePlanSeenInTurn.removeAll { it.startsWith(prefix) }
        if (stickyLeadKey?.startsWith(prefix) == true) stickyLeadKey = null
        if (recentEvent?.ref?.hostId == hostId) recentEvent = null
    }

    private fun planSignature(plan: PlanProgress?, todos: List<PlanItem>): String? {
        if (todos.isNotEmpty()) {
            return todos.joinToString("|") { "${it.status.rawValue}:${it.content}" }
        }
        if (plan != null && plan.total > 0) {
            return "${plan.done}/${plan.total}|${plan.current?.text.orEmpty()}"
        }
        return null
    }

    private fun isAllCompleted(plan: PlanProgress?, todos: List<PlanItem>): Boolean {
        if (todos.isNotEmpty()) {
            return todos.all { it.status == PlanItem.Status.COMPLETED }
        }
        if (plan != null && plan.total > 0) {
            return plan.done >= plan.total
        }
        return false
    }

    private fun shouldSuppressPlan(
        sessionKey: String,
        plan: PlanProgress?,
        todos: List<PlanItem>,
        allowJustCompleted: Boolean = false,
    ): Boolean {
        val sig = planSignature(plan, todos) ?: return true
        val allDone = isAllCompleted(plan, todos)
        if (!allDone) return false
        if (allowJustCompleted) return false
        if (completedPlanAlreadyShown[sessionKey] == sig) return true
        return !incompletePlanSeenInTurn.contains(sessionKey)
    }

    fun reduce(
        allSessions: List<HostSessionRef>,
        digestsByKey: Map<String, FluidSessionDigest> = emptyMap(),
        lastRepliesByKey: Map<String, String> = emptyMap(),
        pendingApprovalsByKey: Map<String, PendingApprovalAction> = emptyMap(),
        suppressedKeys: Set<String> = emptySet(),
        zh: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): Snapshot? {
        val eligible = allSessions.filter { ref ->
            val s = ref.session
            s.origin != SessionOrigin.SUBAGENT &&
                !s.missing &&
                s.prepared == null &&
                s.id !in ref.choices.muted
        }
        val currentActive = mutableSetOf<String>()
        for (ref in eligible) {
            val s = ref.session
            val sid = "${ref.hostId}:${s.id}"
            val digest = digestsByKey[sid]
            val plan = s.plan?.takeIf { it.total > 0 }
            val todos = digest?.todoItems.orEmpty()
            val sig = planSignature(plan, todos)
            val allDone = isAllCompleted(plan, todos)
            val isWaiting = s.permissionCount > 0 || s.status == SessionStatus.AWAITING_PERMISSION
            val isRunning = s.status.isRunning || s.turnStartedAt != null

            if (sig == null) {
                incompletePlanSeenInTurn.remove(sid)
                completedPlanAlreadyShown.remove(sid)
            } else if (!allDone) {
                incompletePlanSeenInTurn.add(sid)
                completedPlanAlreadyShown.remove(sid)
            } else if ((isWaiting || isRunning) && !incompletePlanSeenInTurn.contains(sid)) {
                completedPlanAlreadyShown[sid] = sig
            }

            if (isWaiting || isRunning) {
                currentActive.add(sid)
            } else if (previouslyActiveIds.contains(sid)) {
                val hadIncomplete = incompletePlanSeenInTurn.remove(sid)
                if (sig != null && allDone) completedPlanAlreadyShown[sid] = sig
                val reason = s.lastTurn?.reason
                val isLimit = reason == LastTurn.Reason.LIMIT
                val isErr = s.status == SessionStatus.FAILED || reason == LastTurn.Reason.FAILED || isLimit
                val allowed = if (isErr) ref.choices.errors else ref.choices.turnEnded
                if (allowed && sid !in suppressedKeys) {
                    recentEvent = RecentEvent(
                        ref = ref,
                        observedAtMs = nowMs,
                        isError = isErr,
                        isLimit = isLimit,
                        showCompletedPlan = !isErr && hadIncomplete,
                    )
                }
            }
        }
        previouslyActiveIds.clear()
        previouslyActiveIds.addAll(currentActive)

        recentEvent?.let { ev ->
            val evKey = "${ev.ref.hostId}:${ev.ref.session.id}"
            val keepMs = if (ev.isError) ERROR_KEEP_MS else DONE_KEEP_MS
            if (evKey in suppressedKeys || nowMs - ev.observedAtMs > keepMs) {
                recentEvent = null
            }
        }

        val stableOrder = compareByDescending<HostSessionRef> { it.session.turnStartedAt ?: 0.0 }
            .thenBy { "${it.hostId}:${it.session.id}" }

        val waiting = eligible
            .filter {
                "${it.hostId}:${it.session.id}" !in suppressedKeys &&
                    it.choices.permission &&
                    (it.session.permissionCount > 0 || it.session.status == SessionStatus.AWAITING_PERMISSION)
            }
            .sortedWith(stableOrder)
        val running = eligible
            .filter {
                "${it.hostId}:${it.session.id}" !in suppressedKeys &&
                    (it.session.status.isRunning || it.session.turnStartedAt != null) &&
                    it.session.permissionCount <= 0 &&
                    it.session.status != SessionStatus.AWAITING_PERMISSION
            }
            .sortedWith(stableOrder)

        fun pickStickyLead(candidates: List<HostSessionRef>): HostSessionRef {
            val existing = stickyLeadKey?.let { key ->
                candidates.firstOrNull { "${it.hostId}:${it.session.id}" == key }
            }
            val chosen = existing ?: candidates.first()
            stickyLeadKey = "${chosen.hostId}:${chosen.session.id}"
            return chosen
        }

        fun buildConcurrentSlices(
            waitingList: List<HostSessionRef>,
            runningList: List<HostSessionRef>,
            leadKey: String,
        ): List<ConcurrentSessionSlice> {
            val orderedWaiting = waitingList.sortedByDescending { "${it.hostId}:${it.session.id}" == leadKey }
            val orderedRunning = runningList.sortedByDescending { "${it.hostId}:${it.session.id}" == leadKey }
            val combined = (orderedWaiting.map { it to true } + orderedRunning.map { it to false }).take(6)
            return combined.map { (ref, isWait) ->
                val sess = ref.session
                val key = "${ref.hostId}:${sess.id}"
                val dig = digestsByKey[key]
                val rawPlan = sess.plan?.takeIf { it.total > 0 }
                val rawTodos = dig?.todoItems.orEmpty()
                val sup = shouldSuppressPlan(key, rawPlan, rawTodos)
                val p = if (sup) null else rawPlan
                val vt = if (sup) emptyList() else rawTodos
                ConcurrentSessionSlice(
                    hostId = ref.hostId,
                    sessionId = sess.id,
                    agentId = sess.agentId,
                    agentLabel = displayAgent(sess.agentId),
                    title = sess.title?.takeIf { it.isNotBlank() }
                        ?: (if (isWait) (if (zh) "待处理" else "Waiting") else (if (zh) "运行中" else "Running")),
                    isWaiting = isWait,
                    progressDone = p?.done ?: vt.count { it.status == PlanItem.Status.COMPLETED }.takeIf { vt.isNotEmpty() },
                    progressTotal = p?.total ?: vt.size.takeIf { it > 0 },
                )
            }
        }

        fun formatMultiSubtitle(slices: List<ConcurrentSessionSlice>, totalCount: Int): String {
            val head = slices.take(3).joinToString(" · ") { sl ->
                val glyph = if (sl.isWaiting) "⚠" else "▸"
                val prog = if (!sl.isWaiting && sl.progressDone != null && sl.progressTotal != null) {
                    "(${sl.progressDone}/${sl.progressTotal})"
                } else {
                    ""
                }
                "$glyph ${sl.agentLabel} ${sl.title.take(10)}$prog"
            }
            return if (totalCount > 3) "$head +${totalCount - 3}" else head
        }

        val totalActive = waiting.size + running.size

        if (waiting.isNotEmpty()) {
            val lead = pickStickyLead(waiting)
            val s = lead.session
            val sid = "${lead.hostId}:${s.id}"
            val digest = digestsByKey[sid]
            val totalWaiting = waiting.sumOf { maxOf(1, it.session.permissionCount) }
            val rawPlan = s.plan?.takeIf { it.total > 0 }
            val rawTodos = digest?.todoItems.orEmpty()
            val suppress = shouldSuppressPlan(sid, rawPlan, rawTodos)
            val plan = if (suppress) null else rawPlan
            val visibleTodos = if (suppress) emptyList() else rawTodos
            val doneCount = plan?.done ?: visibleTodos.count { it.status == PlanItem.Status.COMPLETED }.takeIf { visibleTodos.isNotEmpty() }
            val totalCount = plan?.total ?: visibleTodos.size.takeIf { it > 0 }
            val agentLabel = displayAgent(s.agentId)
            val title = s.title?.takeIf { it.isNotBlank() } ?: (if (zh) "待处理会话" else "Session")
            val turnStartMs = s.turnStartedAt?.toLong()
            val freshReply = if (
                digest?.latestReply != null &&
                turnStartMs != null &&
                digest.replyUpdatedForTurn == turnStartMs
            ) {
                digest.latestReply
            } else {
                null
            }
            val slices = if (totalActive > 1) buildConcurrentSlices(waiting, running, sid) else emptyList()
            val heterogeneous = slices.map { normalizeHarnessMarkId(it.agentId) }.distinct().size > 1
            val chip = when {
                running.isNotEmpty() -> if (zh) "${totalWaiting}批·${running.size}跑" else "${totalWaiting}w·${running.size}r"
                totalWaiting > 1 -> if (zh) "${totalWaiting}待批" else "$totalWaiting wait"
                else -> if (zh) "待审批" else "Approve"
            }.take(7)
            val userPrompt = digest?.latestPrompt?.takeIf { it.isNotBlank() }
            val finalTitle = when {
                totalActive > 1 && running.isNotEmpty() ->
                    if (zh) "${totalWaiting} 项待审批 · ${running.size} 个运行中"
                    else "$totalWaiting waiting · ${running.size} running"
                totalActive > 1 ->
                    if (zh) "${waiting.size} 个会话待审批"
                    else "${waiting.size} sessions waiting"
                else -> "$agentLabel · $title"
            }
            val sub = if (totalActive > 1) {
                formatMultiSubtitle(slices, totalActive)
            } else {
                buildString {
                    val base = s.description?.takeIf { it.isNotBlank() }
                        ?: (if (zh) "${lead.hostName} · 等待你确认授权" else "${lead.hostName} · Waiting for approval")
                    append(base)
                    if (userPrompt != null && length < 36) {
                        append(if (zh) " · 问「${userPrompt.take(20)}」" else " · \"${userPrompt.take(20)}\"")
                    }
                }
            }
            return Snapshot(
                kind = Kind.WAITING,
                shortChip = chip,
                title = finalTitle,
                subtitle = sub,
                hostId = lead.hostId,
                hostName = lead.hostName,
                sessionId = s.id,
                agentId = s.agentId,
                agentLabel = agentLabel,
                startedAtMs = turnStartMs ?: s.updatedAt.toLong().takeIf { it > 0L },
                activeCount = running.size,
                waitingCount = totalWaiting,
                progressDone = doneCount,
                progressTotal = totalCount,
                currentStepText = plan?.current?.text
                    ?: visibleTodos.firstOrNull { it.status == PlanItem.Status.IN_PROGRESS }?.content,
                lastCompletedText = visibleTodos.lastOrNull { it.status == PlanItem.Status.COMPLETED }?.content,
                todoItems = visibleTodos,
                userPrompt = userPrompt,
                replySummary = freshReply,
                lastTurnMs = digest?.lastTurnMs,
                lastReplyEcho = lastRepliesByKey[sid],
                concurrentSessions = slices,
                isHeterogeneousAgents = heterogeneous,
                openOverviewOnTap = totalActive > 1 && waiting.size != 1,
                pendingApproval = if (totalActive == 1) pendingApprovalsByKey[sid] else null,
            )
        }

        if (running.isNotEmpty()) {
            val lead = pickStickyLead(running)
            val s = lead.session
            val sid = "${lead.hostId}:${s.id}"
            val digest = digestsByKey[sid]
            val rawPlan = s.plan?.takeIf { it.total > 0 }
            val rawTodos = digest?.todoItems.orEmpty()
            val suppress = shouldSuppressPlan(sid, rawPlan, rawTodos)
            val plan = if (suppress) null else rawPlan
            val visibleTodos = if (suppress) emptyList() else rawTodos
            val doneCount = plan?.done ?: visibleTodos.count { it.status == PlanItem.Status.COMPLETED }.takeIf { visibleTodos.isNotEmpty() }
            val totalCount = plan?.total ?: visibleTodos.size.takeIf { it > 0 }
            val activeStep = plan?.current?.text?.takeIf { it.isNotBlank() }
                ?: visibleTodos.firstOrNull { it.status == PlanItem.Status.IN_PROGRESS }?.content?.takeIf { it.isNotBlank() }
            val agentLabel = displayAgent(s.agentId)
            val title = s.title?.takeIf { it.isNotBlank() } ?: (if (zh) "运行中会话" else "Running")
            val userPrompt = digest?.latestPrompt?.takeIf { it.isNotBlank() }
            val turnStartMs = s.turnStartedAt?.toLong()
            // Strict turn isolation: only show reply while RUNNING if it was produced in the current turn.
            val freshLiveReply = if (
                digest?.latestReply != null &&
                turnStartMs != null &&
                digest.replyUpdatedForTurn == turnStartMs
            ) {
                digest.latestReply
            } else {
                null
            }
            val slices = if (running.size > 1) buildConcurrentSlices(emptyList(), running, sid) else emptyList()
            val heterogeneous = slices.map { normalizeHarnessMarkId(it.agentId) }.distinct().size > 1
            val chip = when {
                running.size > 1 -> if (zh) "${running.size}运行中" else "${running.size} live"
                doneCount != null && totalCount != null -> "$doneCount/$totalCount " + (if (zh) "运行" else "run")
                else -> inferRunningShortChip(activeStep, s.description, zh)
            }.take(7)
            val finalTitle = if (running.size > 1) {
                if (zh) "${running.size} 个任务运行中" else "${running.size} tasks running"
            } else {
                "$agentLabel · $title"
            }
            val sub = if (running.size > 1) {
                formatMultiSubtitle(slices, running.size)
            } else {
                buildString {
                    when {
                        freshLiveReply != null -> append(if (zh) "答: ${freshLiveReply.take(56)}" else freshLiveReply.take(56))
                        doneCount != null && totalCount != null -> {
                            append("Todo $doneCount/$totalCount")
                            if (!activeStep.isNullOrBlank()) append(" · ▸ $activeStep")
                        }
                        userPrompt != null -> append(if (zh) "问: ${userPrompt.take(44)}" else "\"${userPrompt.take(44)}\"")
                        else -> {
                            append(lead.hostName)
                            s.branch?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                        }
                    }
                    val promptAlreadyInTitle = userPrompt != null && (
                        title.contains(userPrompt.take(12), ignoreCase = true) ||
                            userPrompt.contains(title.take(12), ignoreCase = true)
                        )
                    if (userPrompt != null && freshLiveReply == null && !promptAlreadyInTitle && !startsWith("问:") && !startsWith("\"")) {
                        append(if (zh) " · 问「${userPrompt.take(20)}」" else " · \"${userPrompt.take(20)}\"")
                    } else if (length < 28 && !contains(lead.hostName)) {
                        append(" · ${lead.hostName}")
                    }
                }
            }
            return Snapshot(
                kind = Kind.RUNNING,
                shortChip = chip,
                title = finalTitle,
                subtitle = sub,
                hostId = lead.hostId,
                hostName = lead.hostName,
                sessionId = s.id,
                agentId = s.agentId,
                agentLabel = agentLabel,
                startedAtMs = turnStartMs ?: s.updatedAt.toLong().takeIf { it > 0L } ?: nowMs,
                activeCount = running.size,
                waitingCount = 0,
                progressDone = doneCount,
                progressTotal = totalCount,
                currentStepText = activeStep,
                lastCompletedText = visibleTodos.lastOrNull { it.status == PlanItem.Status.COMPLETED }?.content,
                todoItems = visibleTodos,
                userPrompt = userPrompt,
                replySummary = freshLiveReply,
                lastTurnMs = digest?.lastTurnMs,
                lastReplyEcho = lastRepliesByKey[sid],
                concurrentSessions = slices,
                isHeterogeneousAgents = heterogeneous,
                openOverviewOnTap = running.size > 1,
            )
        }

        stickyLeadKey = null

        recentEvent?.takeIf { it.observedAtMs > dismissedAtMs }?.let { ev ->
            val s = ev.ref.session
            val sid = "${ev.ref.hostId}:${s.id}"
            val digest = digestsByKey[sid]
            val agentLabel = displayAgent(s.agentId)
            val title = s.title?.takeIf { it.isNotBlank() } ?: ev.ref.hostName
            val rawPlan = s.plan?.takeIf { it.total > 0 }
            val rawTodos = digest?.todoItems.orEmpty()
            val suppress = shouldSuppressPlan(sid, rawPlan, rawTodos, allowJustCompleted = ev.showCompletedPlan)
            val plan = if (suppress) null else rawPlan
            val visibleTodos = if (suppress) emptyList() else rawTodos
            val doneCount = plan?.done ?: visibleTodos.count { it.status == PlanItem.Status.COMPLETED }.takeIf { visibleTodos.isNotEmpty() }
            val totalCount = plan?.total ?: visibleTodos.size.takeIf { it > 0 }
            val userPrompt = digest?.latestPrompt?.takeIf { it.isNotBlank() }
            val replySummary = digest?.latestReply?.takeIf { it.isNotBlank() }

            if (ev.isError) {
                val resetMs = s.lastTurn?.limit?.resetsAt?.toLong()
                val sub = when {
                    ev.isLimit && resetMs != null && resetMs > nowMs -> {
                        val mins = ((resetMs - nowMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                        val lbl = s.lastTurn?.limit?.label?.takeIf { it.isNotBlank() } ?: (if (zh) "套餐" else "Plan")
                        if (zh) "${lbl}额度触顶，约 ${mins} 分钟后恢复" else "$lbl limit reached, resets in ${mins}m"
                    }
                    ev.isLimit -> if (zh) "套餐额度已触顶，点击查看" else "Plan limit reached"
                    !s.lastTurn?.error.isNullOrBlank() -> s.lastTurn!!.error!!.take(72)
                    else -> if (zh) "任务执行异常，点击查看详情" else "Turn failed, tap to inspect"
                }
                return Snapshot(
                    kind = Kind.ERROR,
                    shortChip = if (ev.isLimit) (if (zh) "触顶" else "Limit") else (if (zh) "出错" else "Error"),
                    title = "$agentLabel · $title",
                    subtitle = sub,
                    hostId = ev.ref.hostId,
                    hostName = ev.ref.hostName,
                    sessionId = s.id,
                    agentId = s.agentId,
                    agentLabel = agentLabel,
                    startedAtMs = null,
                    progressDone = doneCount,
                    progressTotal = totalCount,
                    todoItems = visibleTodos,
                    userPrompt = userPrompt,
                    replySummary = replySummary,
                    lastTurnMs = digest?.lastTurnMs,
                    lastReplyEcho = lastRepliesByKey[sid],
                    limitResetAtMs = if (ev.isLimit) resetMs else null,
                )
            } else {
                val sub = when {
                    replySummary != null -> if (zh) "答: ${replySummary.take(72)}" else replySummary.take(72)
                    doneCount != null && totalCount != null && doneCount >= totalCount ->
                        if (zh) "全部 $totalCount 项 Todo 已完成 · 可快捷回复" else "All $totalCount Todo items done"
                    userPrompt != null ->
                        if (zh) "已完成「${userPrompt.take(36)}」" else "Finished \"${userPrompt.take(36)}\""
                    else -> if (zh) "本轮已完成 · 点击打开或快捷回复" else "Turn finished · Tap to open"
                }
                return Snapshot(
                    kind = Kind.DONE,
                    shortChip = if (doneCount != null && totalCount != null) {
                        "$doneCount/$totalCount" + (if (zh) "完" else "✓")
                    } else {
                        if (zh) "已完成" else "Done"
                    },
                    title = "$agentLabel · $title",
                    subtitle = sub,
                    hostId = ev.ref.hostId,
                    hostName = ev.ref.hostName,
                    sessionId = s.id,
                    agentId = s.agentId,
                    agentLabel = agentLabel,
                    startedAtMs = null,
                    progressDone = doneCount,
                    progressTotal = totalCount,
                    lastCompletedText = visibleTodos.lastOrNull { it.status == PlanItem.Status.COMPLETED }?.content,
                    todoItems = visibleTodos,
                    userPrompt = userPrompt,
                    replySummary = replySummary,
                    lastTurnMs = digest?.lastTurnMs,
                    lastReplyEcho = lastRepliesByKey[sid],
                )
            }
        }
        return null
    }

    fun displayAgent(agentId: String): String = when (agentId.lowercase(Locale.US)) {
        "antigravity" -> "Antigravity"
        "claude", "claude-code" -> "Claude"
        "codex" -> "Codex"
        "opencode" -> "OpenCode"
        "pi" -> "Pi"
        "gemini", "gemini-cli" -> "Gemini"
        "deepseek", "deepseek-harness" -> "DeepSeek"
        "kimi", "kimi-code" -> "Kimi"
        else -> agentId.replaceFirstChar { it.uppercase() }
    }
}

/**
 * Native Android 16+ Promoted Ongoing Notification (Live Updates / Fluid Cloud / Now Bar) engine:
 * - Promotes to status bar capsule, expanded live card, and Lock Screen without OEM SDKs
 * - Uses ProgressStyle (colored per-Todo segments or indeterminate progress) for active sessions
 *   and BigTextStyle (prompt + reply digest + checklist) for transient completion/error states
 * - Turn-isolated `sessions.outline` prompt + `sessions.outputs` Markdown-stripped reply summary
 * - Completed-Todo suppression on subsequent turns (celebrates completion once on DONE)
 * - Direct session deep-link + authenticated Quick Reply (`RemoteInput`) + Stop (`sessions.cancel`)
 */
class FluidCloudLiveUpdates(private val context: Context) {

    companion object {
        const val CHANNEL_LIVE_ISLAND = "kettu_live_island_v2"
        const val LIVE_ISLAND_NOTIFICATION_ID = 90011
        const val ACTION_CANCEL_SESSION = "sh.kettu.android.action.CANCEL_SESSION"
        const val ACTION_DISMISS_ISLAND = "sh.kettu.android.action.DISMISS_ISLAND"
        const val ACTION_QUICK_REPLY = "sh.kettu.android.action.FLUID_QUICK_REPLY"
        const val KEY_QUICK_REPLY_TEXT = "key_fluid_quick_reply_text"
        const val EXTRA_IS_RUNNING = "extra_is_running"

        private const val COLOR_RUNNING = 0xFF2563EB.toInt()
        private const val COLOR_COMPLETED = 0xFF10B981.toInt()
        private const val COLOR_PENDING = 0xFFCBD5E1.toInt()
        private const val COLOR_WAITING = 0xFFF59E0B.toInt()
        private const val COLOR_ERROR = 0xFFEF4444.toInt()

        private const val SEMANTIC_NONE = 0
        private const val SEMANTIC_SAFE = 1
        private const val SEMANTIC_INFO = 2
        private const val SEMANTIC_CAUTION = 3
        private const val SEMANTIC_DANGER = 4
    }

    private data class RenderKey(
        val snapshot: FluidCloudReducer.Snapshot,
        val showDetails: Boolean,
        val isDark: Boolean,
    )

    private data class PushOverride(
        val sessionKey: String,
        val snapshot: FluidCloudReducer.Snapshot,
        val showDetails: Boolean,
        val expiresAtMs: Long,
    )

    private val nm: NotificationManager? = context.getSystemService(NotificationManager::class.java)
    private val reducer = FluidCloudReducer()
    private val badgeCache = ConcurrentHashMap<String, Icon>()
    private val smallIconCache = ConcurrentHashMap<String, Icon>()
    private val trackerIconCache = ConcurrentHashMap<String, Icon>()
    private val digestsByKey = ConcurrentHashMap<String, FluidSessionDigest>()
    private val lastRepliesByKey = ConcurrentHashMap<String, String>()
    private val pendingApprovalsByKey = ConcurrentHashMap<String, FluidCloudReducer.PendingApprovalAction>()

    @Volatile
    private var lastPostedNotification: Notification? = null

    private var lastRenderKey: RenderKey? = null
    private var pushOverride: PushOverride? = null

    /** Exposes `(LIVE_ISLAND_NOTIFICATION_ID, Notification)` so [KettuKeepAliveService] can share one unified island. */
    fun currentForegroundNotificationPair(): Pair<Int, Notification>? {
        val notif = lastPostedNotification ?: return null
        return LIVE_ISLAND_NOTIFICATION_ID to notif
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 36) return
        val manager = nm ?: return
        val channel = NotificationChannel(
            CHANNEL_LIVE_ISLAND,
            if (KettuStrings.isChinese()) "Live Updates 实时更新" else "Live Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            group = KettuNotificationManager.CHANNEL_GROUP_LIVE
            description = if (KettuStrings.isChinese()) {
                "在状态栏胶囊与锁屏实时展示会话进度、待审批与完成状态"
            } else {
                "Shows live session progress, approvals, and completion in status bar pill and Lock Screen"
            }
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostPromoted(): Boolean {
        val manager = nm ?: return false
        return if (Build.VERSION.SDK_INT >= 36) {
            runCatching { manager.canPostPromotedNotifications() }.getOrDefault(false)
        } else {
            false
        }
    }

    fun updateDigest(hostId: String, sessionId: String, updater: (FluidSessionDigest) -> FluidSessionDigest): Boolean {
        val key = "$hostId:$sessionId"
        val prev = digestsByKey[key] ?: FluidSessionDigest()
        val next = updater(prev)
        if (next == prev) return false
        digestsByKey[key] = next
        return true
    }

    fun currentDigest(hostId: String, sessionId: String): FluidSessionDigest? = digestsByKey["$hostId:$sessionId"]

    fun recordQuickReply(hostId: String, sessionId: String, text: String) {
        lastRepliesByKey["$hostId:$sessionId"] = text
    }

    fun recordPendingApproval(
        hostId: String,
        sessionId: String,
        allowOnce: HostAttention.AllowOnce,
        requireBiometricForAllow: Boolean,
    ) {
        pendingApprovalsByKey["$hostId:$sessionId"] = FluidCloudReducer.PendingApprovalAction(
            allowOnce = allowOnce,
            requireBiometricForAllow = requireBiometricForAllow,
        )
    }

    fun clearPendingApproval(hostId: String, sessionId: String) {
        pendingApprovalsByKey.remove("$hostId:$sessionId")
    }

    /**
     * Immediately posts or updates the Android 16+ Fluid Cloud / Live Updates capsule from a
     * decrypted, Ed25519-verified cold-start FCM push before live WebSocket lists finish syncing.
     */
    @Synchronized
    internal fun showFromPush(
        enabled: Boolean,
        liveUpdatesEnabled: Boolean,
        hasPermission: Boolean,
        showLockScreenDetails: Boolean,
        kind: FluidCloudReducer.Kind,
        hostId: String,
        hostName: String,
        sessionId: String?,
        title: String,
        body: String,
        waitingCount: Int = 0,
        allowOnce: HostAttention.AllowOnce? = null,
        requireBiometricForAllow: Boolean = false,
        details: Boolean = true,
    ) {
        if (Build.VERSION.SDK_INT < 36 || !enabled || !liveUpdatesEnabled || !hasPermission) return
        val zh = KettuStrings.isChinese()
        val nowMs = System.currentTimeMillis()
        val sessionKey = if (!sessionId.isNullOrBlank()) "$hostId:$sessionId" else "$hostId:push"
        val approval = if (kind == FluidCloudReducer.Kind.WAITING && allowOnce != null && !sessionId.isNullOrBlank()) {
            FluidCloudReducer.PendingApprovalAction(
                allowOnce = allowOnce,
                requireBiometricForAllow = requireBiometricForAllow,
            ).also { pendingApprovalsByKey[sessionKey] = it }
        } else {
            null
        }
        val cleanTitle = title.trim().ifBlank { hostName }
        val cleanBody = body.trim().ifBlank {
            when (kind) {
                FluidCloudReducer.Kind.WAITING -> if (zh) "$hostName · 等待你确认授权" else "$hostName · Waiting for approval"
                FluidCloudReducer.Kind.DONE -> if (zh) "本轮已完成 · 点击打开或快捷回复" else "Turn finished · Tap to open"
                FluidCloudReducer.Kind.ERROR -> if (zh) "任务异常 · 点击查看详情" else "Turn failed · Tap to inspect"
                else -> hostName
            }
        }
        val shortChip = when (kind) {
            FluidCloudReducer.Kind.WAITING -> if (waitingCount > 1) {
                if (zh) "${waitingCount}待批" else "$waitingCount wait"
            } else {
                if (zh) "待审批" else "Approve"
            }
            FluidCloudReducer.Kind.DONE -> if (zh) "已完成" else "Done"
            FluidCloudReducer.Kind.ERROR -> if (zh) "出错" else "Error"
            FluidCloudReducer.Kind.RUNNING -> if (zh) "运行中" else "Running"
            FluidCloudReducer.Kind.IDLE -> return
        }.take(7)
        val effectiveDetails = showLockScreenDetails && details
        val snap = FluidCloudReducer.Snapshot(
            kind = kind,
            shortChip = shortChip,
            title = cleanTitle,
            subtitle = cleanBody,
            hostId = hostId,
            hostName = hostName,
            sessionId = sessionId,
            agentId = null,
            agentLabel = hostName,
            startedAtMs = if (kind == FluidCloudReducer.Kind.WAITING || kind == FluidCloudReducer.Kind.RUNNING) nowMs else null,
            activeCount = if (kind == FluidCloudReducer.Kind.RUNNING) 1 else 0,
            waitingCount = if (kind == FluidCloudReducer.Kind.WAITING) maxOf(1, waitingCount) else 0,
            replySummary = if (kind == FluidCloudReducer.Kind.DONE) cleanBody else null,
            pendingApproval = approval,
        )
        val ttlMs = when (kind) {
            FluidCloudReducer.Kind.DONE -> FluidCloudReducer.DONE_KEEP_MS
            FluidCloudReducer.Kind.ERROR -> FluidCloudReducer.ERROR_KEEP_MS
            else -> FluidCloudReducer.PUSH_WAITING_KEEP_MS
        }
        pushOverride = PushOverride(
            sessionKey = sessionKey,
            snapshot = snap,
            showDetails = effectiveDetails,
            expiresAtMs = nowMs + ttlMs,
        )
        postSnapshot(snap, effectiveDetails)
    }

    /** Dismisses any push-driven Fluid Cloud capsule matching the withdrawn `(hostId, sessionId)`. */
    @Synchronized
    fun withdrawFromPush(hostId: String, sessionId: String?) {
        if (!sessionId.isNullOrBlank()) {
            pendingApprovalsByKey.remove("$hostId:$sessionId")
        }
        val active = pushOverride ?: return
        val matches = if (!sessionId.isNullOrBlank()) {
            active.sessionKey == "$hostId:$sessionId"
        } else {
            active.sessionKey.startsWith("$hostId:")
        }
        if (matches) {
            pushOverride = null
            cancel()
        }
    }

    @Synchronized
    fun pruneToKnownKeys(knownKeys: Set<String>) {
        digestsByKey.keys.retainAll(knownKeys)
        lastRepliesByKey.keys.retainAll(knownKeys)
        pendingApprovalsByKey.keys.retainAll(knownKeys)
        reducer.pruneToKnownKeys(knownKeys)
    }

    @Synchronized
    fun removeHost(hostId: String) {
        val prefix = "$hostId:"
        digestsByKey.keys.removeAll { it.startsWith(prefix) }
        lastRepliesByKey.keys.removeAll { it.startsWith(prefix) }
        pendingApprovalsByKey.keys.removeAll { it.startsWith(prefix) }
        if (pushOverride?.sessionKey?.startsWith(prefix) == true) {
            pushOverride = null
        }
        reducer.removeHost(hostId)
    }

    @Synchronized
    fun dismissTransient() {
        pushOverride = null
        reducer.dismissTransient()
        cancel()
    }

    @Synchronized
    fun cancel() {
        lastRenderKey = null
        lastPostedNotification = null
        KettuKeepAliveService.detachIfUsing(LIVE_ISLAND_NOTIFICATION_ID)
        nm?.cancel(LIVE_ISLAND_NOTIFICATION_ID)
    }

    data class SyncedLead(
        val hostId: String,
        val sessionId: String,
        val isTerminal: Boolean,
        val allowDetails: Boolean,
    )

    @Synchronized
    fun sync(
        enabled: Boolean,
        liveUpdatesEnabled: Boolean,
        hasPermission: Boolean,
        showLockScreenDetails: Boolean,
        allSessions: List<HostSessionRef>,
        suppressedKeys: Set<String> = emptySet(),
    ): SyncedLead? {
        if (!enabled || !liveUpdatesEnabled || !hasPermission) {
            pushOverride = null
            cancel()
            return null
        }
        val zh = KettuStrings.isChinese()
        val nowMs = System.currentTimeMillis()
        val snapshot = reducer.reduce(
            allSessions = allSessions,
            digestsByKey = digestsByKey,
            lastRepliesByKey = lastRepliesByKey,
            pendingApprovalsByKey = pendingApprovalsByKey,
            suppressedKeys = suppressedKeys,
            zh = zh,
            nowMs = nowMs,
        )

        if (snapshot == null || snapshot.kind == FluidCloudReducer.Kind.IDLE) {
            val activePush = pushOverride
            if (activePush != null && nowMs < activePush.expiresAtMs && activePush.sessionKey !in suppressedKeys) {
                postSnapshot(activePush.snapshot, activePush.showDetails)
                return null
            }
            pushOverride = null
            cancel()
            return null
        }

        // Live WebSocket state is available and takes precedence over any cold-start push snapshot.
        pushOverride = null

        val leadChoices = allSessions.firstOrNull {
            it.hostId == snapshot.hostId && it.session.id == snapshot.sessionId
        }?.choices
        val effectiveShowDetails = showLockScreenDetails && (leadChoices?.details != false)
        postSnapshot(snapshot, effectiveShowDetails)
        val hid = snapshot.hostId
        val sid = snapshot.sessionId
        return if (hid != null && sid != null) {
            SyncedLead(
                hostId = hid,
                sessionId = sid,
                isTerminal = snapshot.kind == FluidCloudReducer.Kind.DONE || snapshot.kind == FluidCloudReducer.Kind.ERROR,
                allowDetails = effectiveShowDetails,
            )
        } else {
            null
        }
    }

    private fun isSystemDarkMode(): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun postSnapshot(
        snapshot: FluidCloudReducer.Snapshot,
        showLockScreenDetails: Boolean,
    ) {
        val isDark = isSystemDarkMode()
        val renderKey = RenderKey(snapshot, showLockScreenDetails, isDark)
        if (lastRenderKey == renderKey) return

        ensureChannel()
        val notification = buildNotification(snapshot, showLockScreenDetails, isDark)
        lastRenderKey = renderKey
        lastPostedNotification = notification
        runCatching { nm?.notify(LIVE_ISLAND_NOTIFICATION_ID, notification) }
    }

    private fun buildNotification(
        snap: FluidCloudReducer.Snapshot,
        showDetails: Boolean,
        isDark: Boolean,
    ): Notification {
        val zh = KettuStrings.isChinese()
        val accent = when (snap.kind) {
            FluidCloudReducer.Kind.RUNNING -> COLOR_RUNNING
            FluidCloudReducer.Kind.WAITING -> COLOR_WAITING
            FluidCloudReducer.Kind.DONE -> COLOR_COMPLETED
            FluidCloudReducer.Kind.ERROR -> COLOR_ERROR
            FluidCloudReducer.Kind.IDLE -> COLOR_RUNNING
        }

        val openIntent = when {
            snap.openOverviewOnTap -> KettuNotificationManager.overviewIntent(context)
            snap.hostId != null && snap.sessionId != null ->
                KettuNotificationManager.sessionIntent(context, snap.hostId, snap.sessionId)
            else -> Intent(context, sh.kettu.android.app.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        val contentPi = PendingIntent.getActivity(
            context,
            LIVE_ISLAND_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val useProgress = Build.VERSION.SDK_INT >= 36 && (
            snap.kind == FluidCloudReducer.Kind.RUNNING ||
                snap.kind == FluidCloudReducer.Kind.WAITING
            )

        val redactedBody = when (snap.kind) {
            FluidCloudReducer.Kind.WAITING -> if (zh) "有 ${maxOf(1, snap.waitingCount)} 项请求等待处理" else "${maxOf(1, snap.waitingCount)} request(s) waiting"
            FluidCloudReducer.Kind.RUNNING -> if (zh) "${maxOf(1, snap.activeCount)} 个任务运行中" else "${maxOf(1, snap.activeCount)} session(s) running"
            FluidCloudReducer.Kind.DONE -> if (zh) "任务已完成，打开 Kettu 查看详情" else "Turn finished, open Kettu for details"
            FluidCloudReducer.Kind.ERROR -> if (zh) "任务异常，打开 Kettu 查看详情" else "Turn failed, open Kettu for details"
            FluidCloudReducer.Kind.IDLE -> "Kettu"
        }

        val styledTitle: CharSequence = if (!showDetails) snap.hostName ?: "Kettu" else buildSemanticTitle(snap, zh)
        val styledBody: CharSequence = if (!showDetails) redactedBody else buildSemanticBody(snap)
        val subTextLabel = if (!showDetails) "Kettu" else (snap.hostName ?: snap.agentLabel)
        val useBrandFoxIcons = !showDetails ||
            snap.agentId.isNullOrBlank() ||
            (snap.isMultiSession && snap.isHeterogeneousAgents)

        val dismissPi = PendingIntent.getBroadcast(
            context,
            LIVE_ISLAND_NOTIFICATION_ID + 2,
            Intent(context, NotificationActionReceiver::class.java).apply { action = ACTION_DISMISS_ISLAND },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(context, CHANNEL_LIVE_ISLAND)
            .setSmallIcon(
                if (useBrandFoxIcons) Icon.createWithResource(context, R.drawable.ic_notification_icon)
                else harnessSmallIcon(snap.agentId),
            )
            .setContentTitle(styledTitle)
            .setContentText(styledBody)
            .setSubText(subTextLabel)
            .setColor(accent)
            .setColorized(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(if (showDetails) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
            .setCategory(if (snap.kind == FluidCloudReducer.Kind.RUNNING) Notification.CATEGORY_PROGRESS else Notification.CATEGORY_STATUS)
            .setGroup(KettuNotificationManager.GROUP_LIVE)
            .setContentIntent(contentPi)
            .setDeleteIntent(dismissPi)

        if (showDetails) {
            builder.setLargeIcon(
                if (useBrandFoxIcons) Icon.createWithResource(context, R.mipmap.ic_launcher)
                else harnessBadgeIcon(snap.agentId, snap.agentLabel, isDark),
            )
        } else {
            builder.setPublicVersion(buildRedactedPublicVersion(snap, accent, contentPi, zh))
        }

        if (showDetails && !snap.lastReplyEcho.isNullOrBlank()) {
            builder.setRemoteInputHistory(arrayOf(snap.lastReplyEcho))
        }

        when (snap.kind) {
            FluidCloudReducer.Kind.DONE -> builder.setTimeoutAfter(FluidCloudReducer.DONE_KEEP_MS)
            FluidCloudReducer.Kind.ERROR -> builder.setTimeoutAfter(FluidCloudReducer.ERROR_KEEP_MS)
            else -> Unit
        }

        if (snap.startedAtMs != null &&
            (snap.kind == FluidCloudReducer.Kind.RUNNING || snap.kind == FluidCloudReducer.Kind.WAITING)
        ) {
            builder.setWhen(snap.startedAtMs).setShowWhen(true).setUsesChronometer(true)
        } else {
            builder.setShowWhen(true)
        }

        if (Build.VERSION.SDK_INT >= 36) {
            if (snap.shortChip.isNotBlank()) {
                builder.setShortCriticalText(snap.shortChip)
            }
            val extras = Bundle().apply {
                putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
                if (Build.VERSION.SDK_INT >= 37) {
                    putBoolean(Notification.EXTRA_PREFER_SMALL_ICON, true)
                }
            }
            builder.addExtras(extras)
            if (Build.VERSION.SDK_INT >= 37) {
                builder.setRequestPromotedOngoing(true)
            }

            if (useProgress) {
                builder.setStyle(buildProgressStyle(snap, isDark, showDetails))
            } else {
                builder.setStyle(
                    Notification.BigTextStyle()
                        .setBigContentTitle(styledTitle)
                        .setSummaryText(if (showDetails) (snap.hostName ?: snap.agentLabel) else "Kettu")
                        .bigText(if (showDetails) buildDetailBigText(snap, zh) else redactedBody),
                )
            }
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(if (showDetails) buildDetailBigText(snap, zh) else redactedBody))
        }

        // Direct card actions (require unlocked phone on Android 12+, single-session only, hidden when redacted)
        if (showDetails && !snap.isMultiSession) {
            when (snap.kind) {
                FluidCloudReducer.Kind.RUNNING -> {
                    if (snap.hostId != null && snap.sessionId != null) {
                        builder.addAction(
                            buildQuickReplyAction(
                                hostId = snap.hostId,
                                sessionId = snap.sessionId,
                                isRunning = true,
                                label = if (zh) "追问/插话" else "Queue",
                                zh = zh,
                            ),
                        )
                        val cancelIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                            action = ACTION_CANCEL_SESSION
                            putExtra(KettuNotificationManager.EXTRA_HOST_ID, snap.hostId)
                            putExtra(KettuNotificationManager.EXTRA_SESSION_ID, snap.sessionId)
                        }
                        val cancelPi = PendingIntent.getBroadcast(
                            context,
                            LIVE_ISLAND_NOTIFICATION_ID + 1,
                            cancelIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        val stopAction = Notification.Action.Builder(null, if (zh) "■ 停止" else "Stop", cancelPi)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            stopAction.setAuthenticationRequired(true)
                        }
                        builder.addAction(stopAction.build())
                    }
                }

                FluidCloudReducer.Kind.WAITING -> {
                    val approval = snap.pendingApproval
                    if (approval != null && snap.hostId != null && snap.sessionId != null) {
                        if (!approval.requireBiometricForAllow) {
                            val allowIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                                action = KettuNotificationManager.ACTION_ALLOW_ONCE
                                putExtra(KettuNotificationManager.EXTRA_HOST_ID, snap.hostId)
                                putExtra(KettuNotificationManager.EXTRA_SESSION_ID, snap.sessionId)
                                putExtra(KettuNotificationManager.EXTRA_REQUEST_ID, approval.allowOnce.requestId)
                                putExtra(KettuNotificationManager.EXTRA_OPTION_ID, approval.allowOnce.optionId)
                                putExtra(KettuNotificationManager.EXTRA_NOTIFICATION_ID, LIVE_ISLAND_NOTIFICATION_ID)
                            }
                            val allowPi = PendingIntent.getBroadcast(
                                context,
                                LIVE_ISLAND_NOTIFICATION_ID + 4,
                                allowIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                            val allowAction = Notification.Action.Builder(null, KettuStrings.t("Allow once"), allowPi)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                allowAction.setAuthenticationRequired(true)
                            }
                            builder.addAction(allowAction.build())
                        }
                        val denyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                            action = KettuNotificationManager.ACTION_DENY
                            putExtra(KettuNotificationManager.EXTRA_HOST_ID, snap.hostId)
                            putExtra(KettuNotificationManager.EXTRA_SESSION_ID, snap.sessionId)
                            putExtra(KettuNotificationManager.EXTRA_REQUEST_ID, approval.allowOnce.requestId)
                            putExtra(KettuNotificationManager.EXTRA_NOTIFICATION_ID, LIVE_ISLAND_NOTIFICATION_ID)
                        }
                        val denyPi = PendingIntent.getBroadcast(
                            context,
                            LIVE_ISLAND_NOTIFICATION_ID + 5,
                            denyIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        val denyAction = Notification.Action.Builder(null, KettuStrings.t("Deny"), denyPi)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            denyAction.setAuthenticationRequired(true)
                        }
                        builder.addAction(denyAction.build())
                    }
                }

                FluidCloudReducer.Kind.DONE -> {
                    if (snap.hostId != null && snap.sessionId != null) {
                        builder.addAction(
                            buildQuickReplyAction(
                                hostId = snap.hostId,
                                sessionId = snap.sessionId,
                                isRunning = false,
                                label = if (zh) "快捷回复" else "Reply",
                                zh = zh,
                            ),
                        )
                    }
                    builder.addAction(
                        Notification.Action.Builder(null, if (zh) "收起" else "Dismiss", dismissPi).build(),
                    )
                }

                FluidCloudReducer.Kind.ERROR -> {
                    builder.addAction(
                        Notification.Action.Builder(null, if (zh) "收起" else "Dismiss", dismissPi).build(),
                    )
                }

                else -> Unit
            }
        }

        return builder.build()
    }

    private fun buildQuickReplyAction(
        hostId: String,
        sessionId: String,
        isRunning: Boolean,
        label: String,
        zh: Boolean,
    ): Notification.Action {
        val remoteInput = RemoteInput.Builder(KEY_QUICK_REPLY_TEXT)
            .setLabel(if (zh) "发送消息到当前会话…" else "Send message to session…")
            .build()
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_QUICK_REPLY
            putExtra(KettuNotificationManager.EXTRA_HOST_ID, hostId)
            putExtra(KettuNotificationManager.EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_IS_RUNNING, isRunning)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(context, LIVE_ISLAND_NOTIFICATION_ID + 3, intent, flags)
        val actionBuilder = Notification.Action.Builder(null, label, pi)
            .addRemoteInput(remoteInput)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            actionBuilder.setAuthenticationRequired(true)
        }
        return actionBuilder.build()
    }

    private fun buildProgressStyle(snap: FluidCloudReducer.Snapshot, isDark: Boolean, showDetails: Boolean = true): Notification.ProgressStyle {
        val style = Notification.ProgressStyle()
            .setProgressStartIcon(Icon.createWithResource(context, R.drawable.ic_notification_icon))
        if (!showDetails) {
            style.setStyledByProgress(true)
            style.setProgressIndeterminate(true)
            return style
        }
        // Multi-agent concurrent mode: color each segment by an active session's state (Amber=waiting, Blue=running).
        if (snap.isMultiSession && snap.concurrentSessions.size in 2..6) {
            style.setStyledByProgress(false)
            val slices = snap.concurrentSessions
            val total = slices.size
            val baseLen = 100 / total
            var cursor = 0
            slices.forEachIndexed { i, slice ->
                val segLen = if (i == total - 1) 100 - cursor else baseLen
                val color = if (slice.isWaiting) COLOR_WAITING else COLOR_RUNNING
                style.addProgressSegment(Notification.ProgressStyle.Segment(segLen).setColor(color))
                cursor += segLen
                if (i < total - 1 && cursor in 1..99) {
                    style.addProgressPoint(Notification.ProgressStyle.Point(cursor).setColor(color))
                }
            }
            style.setProgress(100)
            return style
        }

        style.setStyledByProgress(true)
        style.setProgressTrackerIcon(
            if (snap.agentId.isNullOrBlank()) {
                Icon.createWithResource(context, R.drawable.ic_notification_icon)
            } else {
                harnessTrackerIcon(snap.agentId, snap.agentLabel, isDark)
            },
        )
        val todos = snap.todoItems
        if (todos.size in 2..12) {
            val total = todos.size
            val baseLen = 100 / total
            var cursor = 0
            todos.forEachIndexed { i, item ->
                val segLen = if (i == total - 1) 100 - cursor else baseLen
                val color = when {
                    snap.kind == FluidCloudReducer.Kind.DONE -> COLOR_COMPLETED
                    item.status == PlanItem.Status.COMPLETED -> COLOR_COMPLETED
                    item.status == PlanItem.Status.IN_PROGRESS && snap.kind == FluidCloudReducer.Kind.WAITING -> COLOR_WAITING
                    item.status == PlanItem.Status.IN_PROGRESS -> COLOR_RUNNING
                    else -> COLOR_PENDING
                }
                style.addProgressSegment(Notification.ProgressStyle.Segment(segLen).setColor(color))
                cursor += segLen
                if (i < total - 1 && cursor in 1..99) {
                    val ptColor = when {
                        item.status == PlanItem.Status.COMPLETED || snap.kind == FluidCloudReducer.Kind.DONE -> COLOR_COMPLETED
                        snap.kind == FluidCloudReducer.Kind.WAITING -> COLOR_WAITING
                        else -> COLOR_RUNNING
                    }
                    style.addProgressPoint(Notification.ProgressStyle.Point(cursor).setColor(ptColor))
                }
            }
            val done = todos.count { it.status == PlanItem.Status.COMPLETED }
            val inProgBoost = if (todos.any { it.status == PlanItem.Status.IN_PROGRESS }) (50 / total) else 0
            val pct = if (snap.kind == FluidCloudReducer.Kind.DONE) 100 else ((done * 100) / total + inProgBoost).coerceIn(6, 100)
            style.setProgress(pct)
            return style
        }

        val done = snap.progressDone
        val total = snap.progressTotal
        if (done != null && total != null && total in 2..12) {
            val baseLen = 100 / total
            var cursor = 0
            for (i in 0 until total) {
                val segLen = if (i == total - 1) 100 - cursor else baseLen
                val color = when {
                    i < done -> COLOR_COMPLETED
                    i == done && snap.kind == FluidCloudReducer.Kind.WAITING -> COLOR_WAITING
                    i == done -> COLOR_RUNNING
                    else -> COLOR_PENDING
                }
                style.addProgressSegment(Notification.ProgressStyle.Segment(segLen).setColor(color))
                cursor += segLen
                if (i < total - 1 && cursor in 1..99) {
                    val ptColor = if (i < done) COLOR_COMPLETED else COLOR_RUNNING
                    style.addProgressPoint(Notification.ProgressStyle.Point(cursor).setColor(ptColor))
                }
            }
            val pct = ((done * 100) / total + (50 / total)).coerceIn(8, 100)
            style.setProgress(pct)
        } else {
            style.setProgressIndeterminate(true)
        }
        return style
    }

    private fun buildSemanticTitle(snap: FluidCloudReducer.Snapshot, zh: Boolean): CharSequence {
        if (snap.isMultiSession) {
            val sb = SpannableStringBuilder()
            val sem = if (snap.kind == FluidCloudReducer.Kind.WAITING) SEMANTIC_CAUTION else SEMANTIC_INFO
            appendSemantic(sb, snap.title, sem)
            return sb
        }
        val sb = SpannableStringBuilder()
        when (snap.kind) {
            FluidCloudReducer.Kind.WAITING -> appendSemantic(sb, if (zh) "[待审批] " else "[Approve] ", SEMANTIC_CAUTION)
            FluidCloudReducer.Kind.ERROR -> appendSemantic(sb, if (zh) "[异常] " else "[Error] ", SEMANTIC_DANGER)
            FluidCloudReducer.Kind.DONE -> appendSemantic(sb, if (zh) "[完成] " else "[Done] ", SEMANTIC_SAFE)
            else -> Unit
        }
        val prompt = snap.userPrompt?.takeIf { it.isNotBlank() }
        if (prompt != null) {
            sb.append("${snap.agentLabel} · ")
            sb.append(prompt.take(28))
            if (prompt.length > 28) sb.append("…")
        } else {
            sb.append(snap.title)
        }
        return sb
    }

    private fun buildSemanticBody(snap: FluidCloudReducer.Snapshot): CharSequence {
        val sb = SpannableStringBuilder()
        val semantic = when (snap.kind) {
            FluidCloudReducer.Kind.WAITING -> SEMANTIC_CAUTION
            FluidCloudReducer.Kind.ERROR -> SEMANTIC_DANGER
            FluidCloudReducer.Kind.DONE -> SEMANTIC_SAFE
            else -> SEMANTIC_NONE
        }
        appendSemantic(sb, snap.subtitle, semantic)
        return sb
    }

    private fun buildDetailBigText(snap: FluidCloudReducer.Snapshot, zh: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        if (snap.kind == FluidCloudReducer.Kind.WAITING || snap.kind == FluidCloudReducer.Kind.ERROR) {
            sb.append(buildSemanticBody(snap))
        }

        snap.userPrompt?.takeIf { it.isNotBlank() }?.let { prompt ->
            if (sb.isNotEmpty()) sb.append("\n")
            appendSemantic(sb, if (zh) "💬 问：" else "💬 Ask: ", SEMANTIC_INFO)
            sb.append(prompt.take(90))
        }

        snap.replySummary?.takeIf { it.isNotBlank() }?.let { summary ->
            if (sb.isNotEmpty()) sb.append("\n")
            val isDone = snap.kind == FluidCloudReducer.Kind.DONE
            appendSemantic(
                sb,
                if (zh) (if (isDone) "✨ 摘要：" else "✨ 进展：") else (if (isDone) "✨ Summary: " else "✨ Progress: "),
                if (isDone) SEMANTIC_SAFE else SEMANTIC_INFO,
            )
            sb.append(summary.take(160))
            if (isDone && snap.lastTurnMs != null && snap.lastTurnMs > 0L) {
                sb.append(" (").append(FluidCloudMarkdown.formatDuration(snap.lastTurnMs)).append(")")
            }
        }

        val items = snap.todoItems
        if (items.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append("\n")
            val doneCount = items.count { it.status == PlanItem.Status.COMPLETED }
            appendSemantic(sb, "Todo ($doneCount/${items.size})\n", if (doneCount >= items.size) SEMANTIC_SAFE else SEMANTIC_INFO)
            items.take(5).forEachIndexed { idx, item ->
                val (glyph, sem) = when (item.status) {
                    PlanItem.Status.COMPLETED -> "✓ " to SEMANTIC_SAFE
                    PlanItem.Status.IN_PROGRESS -> "▸ " to SEMANTIC_INFO
                    PlanItem.Status.PENDING -> "○ " to SEMANTIC_NONE
                }
                appendSemantic(sb, glyph + item.content.take(38), sem)
                if (idx < minOf(items.size, 5) - 1) sb.append("\n")
            }
            if (items.size > 5) {
                sb.append(if (zh) "\n… 还有 ${items.size - 5} 项" else "\n… ${items.size - 5} more")
            }
        } else {
            val done = snap.progressDone
            val total = snap.progressTotal
            if (done != null && total != null && total > 0) {
                if (sb.isNotEmpty()) sb.append("\n")
                appendSemantic(sb, "Todo ($done/$total)", if (done >= total) SEMANTIC_SAFE else SEMANTIC_INFO)
                snap.currentStepText?.takeIf { it.isNotBlank() }?.let {
                    sb.append("\n")
                    appendSemantic(sb, "▸ $it", SEMANTIC_INFO)
                }
                snap.lastCompletedText?.takeIf { it.isNotBlank() && snap.currentStepText == null }?.let {
                    sb.append("\n")
                    appendSemantic(sb, "✓ $it", SEMANTIC_SAFE)
                }
            }
        }

        if (snap.activeCount > 1) {
            if (sb.isNotEmpty()) sb.append("\n")
            sb.append(if (zh) "共 ${snap.activeCount} 个活跃任务" else "${snap.activeCount} active sessions")
        }
        return if (sb.isNotEmpty()) sb else buildSemanticBody(snap)
    }

    private fun buildRedactedPublicVersion(
        snap: FluidCloudReducer.Snapshot,
        accent: Int,
        contentPi: PendingIntent,
        zh: Boolean,
    ): Notification {
        val text = when (snap.kind) {
            FluidCloudReducer.Kind.WAITING -> if (zh) "有 ${maxOf(1, snap.waitingCount)} 项请求等待处理" else "${maxOf(1, snap.waitingCount)} request(s) waiting"
            FluidCloudReducer.Kind.RUNNING -> if (zh) "${maxOf(1, snap.activeCount)} 个任务运行中" else "${maxOf(1, snap.activeCount)} session(s) running"
            FluidCloudReducer.Kind.DONE -> if (zh) "任务已完成，解锁查看详情" else "Turn finished, unlock for details"
            FluidCloudReducer.Kind.ERROR -> if (zh) "任务异常，解锁查看详情" else "Turn failed, unlock for details"
            FluidCloudReducer.Kind.IDLE -> "Kettu"
        }
        val b = Notification.Builder(context, CHANNEL_LIVE_ISLAND)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(snap.hostName ?: "Kettu")
            .setContentText(text)
            .setColor(accent)
            .setOngoing(true)
            .setGroup(KettuNotificationManager.GROUP_LIVE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(contentPi)
        if (Build.VERSION.SDK_INT >= 36 && snap.shortChip.isNotBlank()) {
            b.setShortCriticalText(snap.shortChip)
            b.addExtras(Bundle().apply { putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true) })
        }
        if (Build.VERSION.SDK_INT >= 37) {
            b.setRequestPromotedOngoing(true)
        }
        return b.build()
    }

    private fun appendSemantic(sb: SpannableStringBuilder, text: String, semantic: Int) {
        val start = sb.length
        sb.append(text)
        if (Build.VERSION.SDK_INT >= 37 && semantic != SEMANTIC_NONE) {
            val apiSemantic = when (semantic) {
                SEMANTIC_SAFE -> Notification.SEMANTIC_STYLE_SAFE
                SEMANTIC_INFO -> Notification.SEMANTIC_STYLE_INFO
                SEMANTIC_CAUTION -> Notification.SEMANTIC_STYLE_CAUTION
                SEMANTIC_DANGER -> Notification.SEMANTIC_STYLE_DANGER
                else -> Notification.SEMANTIC_STYLE_UNSPECIFIED
            }
            sb.setSpan(
                Notification.createSemanticStyleAnnotation(apiSemantic),
                start,
                sb.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    /** 状态栏胶囊小图标：优先使用 Kettu 官方内置的 Harness 单色矢量图标，未收录时回退 Kettu 狐狸图标。 */
    private fun harnessSmallIcon(agentId: String?): Icon {
        val norm = normalizeHarnessMarkId(agentId)
        if (norm.isEmpty()) return Icon.createWithResource(context, R.drawable.ic_notification_icon)
        smallIconCache[norm]?.let { return it }

        val markBmp = runCatching {
            renderAgentMarkBitmap(
                agentId = norm,
                pxSize = 68,
                isDark = true,
                mono = true,
                inkArgb = Color.WHITE,
            )
        }.getOrNull() ?: return Icon.createWithResource(context, R.drawable.ic_notification_icon)

        val size = 96
        val padded = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(padded)
        val offset = (size - markBmp.width) / 2f
        canvas.drawBitmap(markBmp, offset, offset, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        val icon = Icon.createWithBitmap(padded)
        smallIconCache[norm] = icon
        return icon
    }

    /** 流体云大图标：使用 Kettu 官方内置彩色 Harness 矢量图标（自适应浅/深色柔和底盘），未收录时回退字母徽章。 */
    private fun harnessBadgeIcon(agentId: String?, agentName: String, isDark: Boolean): Icon {
        val norm = normalizeHarnessMarkId(agentId).ifEmpty { agentName.lowercase(Locale.US) }
        val cacheKey = "$norm|$isDark"
        badgeCache[cacheKey]?.let { return it }

        val markBmp = runCatching {
            renderAgentMarkBitmap(
                agentId = agentId ?: agentName,
                pxSize = 84,
                isDark = isDark,
                mono = false,
                inkArgb = if (isDark) Color.WHITE else 0xFF111827.toInt(),
            )
        }.getOrNull()

        if (markBmp != null) {
            val size = 128
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = size / 2f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isDark) 0xFF1E2430.toInt() else Color.WHITE
            }
            canvas.drawCircle(r, r, r - 1f, bgPaint)
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = if (isDark) 0x33FFFFFF.toInt() else 0x1A0F172A.toInt()
            }
            canvas.drawCircle(r, r, r - 2f, ringPaint)
            val left = (size - markBmp.width) / 2f
            val top = (size - markBmp.height) / 2f
            canvas.drawBitmap(markBmp, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            val icon = Icon.createWithBitmap(bmp)
            badgeCache[cacheKey] = icon
            return icon
        }

        return fallbackMonogramBadge(cacheKey, agentName)
    }

    /** ProgressStyle 进度条追踪图标：将官方彩色 Harness 标志做成紧凑圆形徽章随进度滑动。 */
    private fun harnessTrackerIcon(agentId: String?, agentName: String, isDark: Boolean): Icon {
        val norm = normalizeHarnessMarkId(agentId).ifEmpty { agentName.lowercase(Locale.US) }
        val cacheKey = "$norm|$isDark"
        trackerIconCache[cacheKey]?.let { return it }

        val markBmp = runCatching {
            renderAgentMarkBitmap(
                agentId = agentId ?: agentName,
                pxSize = 44,
                isDark = isDark,
                mono = false,
                inkArgb = if (isDark) Color.WHITE else 0xFF111827.toInt(),
            )
        }.getOrNull()

        if (markBmp != null) {
            val size = 64
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val r = size / 2f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isDark) 0xFF1E2430.toInt() else Color.WHITE
            }
            canvas.drawCircle(r, r, r - 1f, bgPaint)
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = if (isDark) 0x4DFFFFFF.toInt() else 0x260F172A.toInt()
            }
            canvas.drawCircle(r, r, r - 2f, ringPaint)
            val left = (size - markBmp.width) / 2f
            val top = (size - markBmp.height) / 2f
            canvas.drawBitmap(markBmp, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            val icon = Icon.createWithBitmap(bmp)
            trackerIconCache[cacheKey] = icon
            return icon
        }

        return harnessBadgeIcon(agentId, agentName, isDark)
    }

    private fun fallbackMonogramBadge(cacheKey: String, agentName: String): Icon {
        val key = agentName.lowercase(Locale.US)
        val (mono, c1, c2) = when {
            key.contains("antigravity") || key.contains("agy") -> Triple("AG", 0xFF4F46E5.toInt(), 0xFF7C3AED.toInt())
            key.contains("claude") -> Triple("CL", 0xFFD97706.toInt(), 0xFFEA580C.toInt())
            key.contains("codex") -> Triple("CX", 0xFF059669.toInt(), 0xFF10B981.toInt())
            key.contains("gemini") -> Triple("GM", 0xFF2563EB.toInt(), 0xFF06B6D4.toInt())
            key.contains("deepseek") -> Triple("DS", 0xFF0284C7.toInt(), 0xFF3B82F6.toInt())
            key.contains("opencode") -> Triple("OC", 0xFF7C3AED.toInt(), 0xFFC026D3.toInt())
            key.contains("kimi") -> Triple("KM", 0xFF0F766E.toInt(), 0xFF14B8A6.toInt())
            key.contains("pi") -> Triple("π", 0xFFDB2777.toInt(), 0xFFF43F5E.toInt())
            else -> Triple(agentName.filter { it.isLetterOrDigit() }.take(2).uppercase().ifEmpty { "KT" }, 0xFF334155.toInt(), 0xFF0F172A.toInt())
        }
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val r = size / 2f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(r, r, r, bg)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = size * 0.42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fm = tp.fontMetrics
        canvas.drawText(mono, r, r - (fm.ascent + fm.descent) / 2f, tp)
        val icon = Icon.createWithBitmap(bmp)
        badgeCache[cacheKey] = icon
        return icon
    }
}
