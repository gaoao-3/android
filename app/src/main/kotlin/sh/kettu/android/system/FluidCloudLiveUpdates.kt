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
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
import sh.kettu.kit.push.NotificationChoices
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class FluidCloudStyle(val prefValue: String, val zhLabel: String, val enLabel: String) {
    PROGRESS("progress", "彩色进度条", "Progress"),
    METRICS("metrics", "A17 仪表盘", "Metrics"),
    SUMMARY("summary", "清单摘要", "Summary"),
    ;

    fun label(): String = if (KettuStrings.isChinese()) zhLabel else enLabel

    companion object {
        fun fromPref(raw: String?): FluidCloudStyle =
            entries.firstOrNull { it.prefValue == raw } ?: PROGRESS
    }
}

enum class FluidPreviewKind {
    RUNNING,
    WAITING,
    DONE,
}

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
    }

    enum class Kind { IDLE, RUNNING, WAITING, DONE, ERROR }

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
        val isPreview: Boolean = false,
    )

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
        recentEvent?.let { ev ->
            if ("${ev.ref.hostId}:${ev.ref.session.id}" !in knownKeys) recentEvent = null
        }
    }

    fun removeHost(hostId: String) {
        val prefix = "$hostId:"
        previouslyActiveIds.removeAll { it.startsWith(prefix) }
        completedPlanAlreadyShown.keys.removeAll { it.startsWith(prefix) }
        incompletePlanSeenInTurn.removeAll { it.startsWith(prefix) }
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
                if (allowed) {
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
            val keepMs = if (ev.isError) ERROR_KEEP_MS else DONE_KEEP_MS
            if (nowMs - ev.observedAtMs > keepMs) recentEvent = null
        }

        val waiting = eligible
            .filter { it.choices.permission && (it.session.permissionCount > 0 || it.session.status == SessionStatus.AWAITING_PERMISSION) }
            .sortedByDescending { it.session.updatedAt }
        val running = eligible
            .filter {
                (it.session.status.isRunning || it.session.turnStartedAt != null) &&
                    it.session.permissionCount <= 0 &&
                    it.session.status != SessionStatus.AWAITING_PERMISSION
            }
            .sortedByDescending { it.session.updatedAt }

        if (waiting.isNotEmpty()) {
            val lead = waiting.first()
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
            val chip = when {
                totalWaiting > 1 -> if (zh) "${totalWaiting}待批" else "$totalWaiting wait"
                else -> if (zh) "待审批" else "Approve"
            }
            val userPrompt = digest?.latestPrompt?.takeIf { it.isNotBlank() }
            val sub = buildString {
                if (waiting.size > 1) append(if (zh) "${waiting.size} 个会话待处理 · " else "${waiting.size} sessions · ")
                val base = s.description?.takeIf { it.isNotBlank() }
                    ?: (if (zh) "${lead.hostName} · 等待你确认授权" else "${lead.hostName} · Waiting for approval")
                append(base)
                if (userPrompt != null && length < 36) {
                    append(if (zh) " · 问「${userPrompt.take(20)}」" else " · \"${userPrompt.take(20)}\"")
                }
            }
            return Snapshot(
                kind = Kind.WAITING,
                shortChip = chip,
                title = "$agentLabel · $title",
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
            )
        }

        if (running.isNotEmpty()) {
            val lead = running.first()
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
            val chip = when {
                running.size > 1 -> if (zh) "${running.size}运行中" else "${running.size} live"
                doneCount != null && totalCount != null -> "$doneCount/$totalCount " + (if (zh) "运行" else "run")
                else -> if (zh) "运行中" else "Running"
            }.take(7)
            val sub = buildString {
                if (running.size > 1) append(if (zh) "共 ${running.size} 个任务 · " else "${running.size} running · ")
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
            return Snapshot(
                kind = Kind.RUNNING,
                shortChip = chip,
                title = "$agentLabel · $title",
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
            )
        }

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

    fun buildPreviewSnapshot(kind: FluidPreviewKind, zh: Boolean, nowMs: Long = System.currentTimeMillis()): Snapshot {
        val sampleTodos = listOf(
            PlanItem(content = if (zh) "拉取会话大纲与最新回复摘要" else "Fetch session outline & reply summary", status = PlanItem.Status.COMPLETED),
            PlanItem(content = if (zh) "适配 Android 17 MetricStyle 仪表盘" else "Adapt Android 17 MetricStyle dashboard", status = PlanItem.Status.COMPLETED),
            PlanItem(content = if (zh) "接入彩色 Todo 分段与防串轮机制" else "Wire colored Todo segments & turn isolation", status = PlanItem.Status.IN_PROGRESS),
            PlanItem(content = if (zh) "编译并验证 fluid2 Release APK" else "Build & verify fluid2 Release APK", status = PlanItem.Status.PENDING),
        )
        val samplePrompt = if (zh) {
            "把流体云的提问与回复摘要完整落地，顺便支持三种卡片预览"
        } else {
            "Land full Fluid Cloud prompt & reply summaries with live card preview"
        }
        val sampleReply = if (zh) {
            "已接入 sessions.outline 与 sessions.outputs，流体云卡片与锁屏现在会实时展示你的提问、彩色 Todo 清单、Agent 回复摘要与本轮耗时。"
        } else {
            "Wired sessions.outline & sessions.outputs; Fluid Cloud now displays your prompt, colored Todo checklist, reply summary, and turn duration."
        }
        return when (kind) {
            FluidPreviewKind.RUNNING -> Snapshot(
                kind = Kind.RUNNING,
                shortChip = if (zh) "2/4运行" else "2/4 run",
                title = if (zh) "Antigravity · 流体云预览" else "Antigravity · Live Preview",
                subtitle = if (zh) "Todo 2/4 · ▸ 接入彩色 Todo 分段 · 问「${samplePrompt.take(18)}」" else "Todo 2/4 · ▸ Wire colored Todo segments",
                hostId = null,
                hostName = if (zh) "流体云预览" else "Preview",
                sessionId = null,
                agentId = "antigravity",
                agentLabel = "Antigravity",
                startedAtMs = nowMs - 42_000L,
                activeCount = 1,
                waitingCount = 0,
                progressDone = 2,
                progressTotal = 4,
                currentStepText = sampleTodos[2].content,
                lastCompletedText = sampleTodos[1].content,
                todoItems = sampleTodos,
                userPrompt = samplePrompt,
                replySummary = null,
                isPreview = true,
            )

            FluidPreviewKind.WAITING -> Snapshot(
                kind = Kind.WAITING,
                shortChip = if (zh) "待审批" else "Approve",
                title = if (zh) "Claude · 流体云审批预览" else "Claude · Approval Preview",
                subtitle = if (zh) "请求执行: ./gradlew :app:assembleRelease" else "Request: ./gradlew :app:assembleRelease",
                hostId = null,
                hostName = if (zh) "流体云预览" else "Preview",
                sessionId = null,
                agentId = "claude-code",
                agentLabel = "Claude",
                startedAtMs = nowMs - 18_000L,
                activeCount = 1,
                waitingCount = 1,
                progressDone = 2,
                progressTotal = 4,
                currentStepText = sampleTodos[2].content,
                todoItems = sampleTodos,
                userPrompt = samplePrompt,
                isPreview = true,
            )

            FluidPreviewKind.DONE -> Snapshot(
                kind = Kind.DONE,
                shortChip = if (zh) "4/4完" else "4/4✓",
                title = if (zh) "Antigravity · 流体云完成预览" else "Antigravity · Done Preview",
                subtitle = if (zh) "答: ${sampleReply.take(72)}" else sampleReply.take(72),
                hostId = null,
                hostName = if (zh) "流体云预览" else "Preview",
                sessionId = null,
                agentId = "antigravity",
                agentLabel = "Antigravity",
                startedAtMs = null,
                activeCount = 0,
                waitingCount = 0,
                progressDone = 4,
                progressTotal = 4,
                lastCompletedText = sampleTodos[3].content,
                todoItems = sampleTodos.map { it.copy(status = PlanItem.Status.COMPLETED) },
                userPrompt = samplePrompt,
                replySummary = sampleReply,
                lastTurnMs = 38_400L,
                isPreview = true,
            )
        }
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
 * Native Android 16 / Android 17 Promoted Ongoing Notification (ColorOS 16/17 Fluid Cloud) engine
 * embedded directly into the official Kettu Android app:
 * - Promotes to status bar capsule, expanded Fluid Cloud card, and Lock Screen without OEM SDKs
 * - Supports ProgressStyle (colored per-Todo segments), Android 17 MetricStyle (3-column live
 *   metrics + turn duration + limit-reset timer), and Summary BigTextStyle (prompt + reply digest +
 *   ✓/▸/○ checklist + Android 17 SemanticStyle annotations)
 * - Turn-isolated `sessions.outline` prompt + `sessions.outputs` Markdown-stripped reply summary
 * - Completed-Todo suppression on subsequent turns (celebrates completion once on DONE)
 * - Direct session deep-link + inline Quick Reply (`RemoteInput`) + one-tap Stop (`sessions.cancel`)
 * - Optional gentle haptic alert on new approval / error + interactive preview mode for testing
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
        val style: FluidCloudStyle,
        val showDetails: Boolean,
        val isDark: Boolean,
    )

    private val nm: NotificationManager? = context.getSystemService(NotificationManager::class.java)
    private val reducer = FluidCloudReducer()
    private val badgeCache = ConcurrentHashMap<String, Icon>()
    private val smallIconCache = ConcurrentHashMap<String, Icon>()
    private val trackerIconCache = ConcurrentHashMap<String, Icon>()
    private val digestsByKey = ConcurrentHashMap<String, FluidSessionDigest>()
    private val lastRepliesByKey = ConcurrentHashMap<String, String>()

    @Volatile
    private var activePreviewKind: FluidPreviewKind? = null

    @Volatile
    private var previewAnchoredMs: Long = 0L

    @Volatile
    private var lastDiagnostic: String? = null

    @Volatile
    private var lastPostedNotification: Notification? = null

    private var lastRenderKey: RenderKey? = null
    private var lastStyleTag: String? = null
    private var lastAlertSignature: String? = null

    val isPreviewActive: Boolean get() = activePreviewKind != null
    val diagnosticSummary: String? get() = lastDiagnostic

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
            if (KettuStrings.isChinese()) "流体云 / 实时更新" else "Fluid Cloud & Live Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = if (KettuStrings.isChinese()) {
                "在状态栏胶囊、流体云与锁屏实时展示运行进度、提问与回复摘要、待审批与完成状态"
            } else {
                "Shows live session progress, prompt & reply summaries, approvals, and completion"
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

    @Synchronized
    fun pruneToKnownKeys(knownKeys: Set<String>) {
        digestsByKey.keys.retainAll(knownKeys)
        lastRepliesByKey.keys.retainAll(knownKeys)
        reducer.pruneToKnownKeys(knownKeys)
    }

    @Synchronized
    fun removeHost(hostId: String) {
        val prefix = "$hostId:"
        digestsByKey.keys.removeAll { it.startsWith(prefix) }
        lastRepliesByKey.keys.removeAll { it.startsWith(prefix) }
        reducer.removeHost(hostId)
    }

    @Synchronized
    fun showPreview(
        kind: FluidPreviewKind,
        enabled: Boolean,
        liveUpdatesEnabled: Boolean,
        hasPermission: Boolean,
        showLockScreenDetails: Boolean,
        style: FluidCloudStyle,
    ) {
        if (!enabled || !liveUpdatesEnabled || !hasPermission) {
            activePreviewKind = null
            cancel()
            return
        }
        activePreviewKind = kind
        previewAnchoredMs = System.currentTimeMillis()
        val zh = KettuStrings.isChinese()
        val snap = reducer.buildPreviewSnapshot(kind, zh, previewAnchoredMs)
        postSnapshot(snap, style, showLockScreenDetails, hapticAlerts = false)
    }

    @Synchronized
    fun clearPreview() {
        if (activePreviewKind != null) {
            activePreviewKind = null
            cancel()
        }
    }

    @Synchronized
    fun dismissTransient() {
        activePreviewKind = null
        reducer.dismissTransient()
        cancel()
    }

    @Synchronized
    fun cancel() {
        lastRenderKey = null
        lastStyleTag = null
        lastAlertSignature = null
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
        style: FluidCloudStyle,
        hapticAlerts: Boolean,
        allSessions: List<HostSessionRef>,
    ): SyncedLead? {
        if (!enabled || !liveUpdatesEnabled || !hasPermission) {
            activePreviewKind = null
            cancel()
            return null
        }
        val zh = KettuStrings.isChinese()
        val nowMs = System.currentTimeMillis()
        val liveSnapshot = reducer.reduce(
            allSessions = allSessions,
            digestsByKey = digestsByKey,
            lastRepliesByKey = lastRepliesByKey,
            zh = zh,
            nowMs = nowMs,
        )

        // Real active sessions always preempt preview mode.
        val snapshot = if (liveSnapshot != null && liveSnapshot.kind != FluidCloudReducer.Kind.IDLE) {
            if (liveSnapshot.kind == FluidCloudReducer.Kind.RUNNING || liveSnapshot.kind == FluidCloudReducer.Kind.WAITING) {
                activePreviewKind = null
            }
            if (activePreviewKind != null) {
                reducer.buildPreviewSnapshot(activePreviewKind!!, zh, previewAnchoredMs.takeIf { it > 0L } ?: nowMs)
            } else {
                liveSnapshot
            }
        } else if (activePreviewKind != null) {
            reducer.buildPreviewSnapshot(activePreviewKind!!, zh, previewAnchoredMs.takeIf { it > 0L } ?: nowMs)
        } else {
            cancel()
            return null
        }

        val leadChoices = allSessions.firstOrNull {
            it.hostId == snapshot.hostId && it.session.id == snapshot.sessionId
        }?.choices
        val effectiveShowDetails = showLockScreenDetails && (leadChoices?.details != false)
        postSnapshot(snapshot, style, effectiveShowDetails, hapticAlerts)
        val hid = snapshot.hostId
        val sid = snapshot.sessionId
        return if (!snapshot.isPreview && hid != null && sid != null) {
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
        style: FluidCloudStyle,
        showLockScreenDetails: Boolean,
        hapticAlerts: Boolean,
    ) {
        val isDark = isSystemDarkMode()
        val renderKey = RenderKey(snapshot, style, showLockScreenDetails, isDark)
        if (lastRenderKey == renderKey) return

        ensureChannel()
        val (notification, styleTag) = buildNotification(snapshot, style, showLockScreenDetails, isDark)
        if (lastStyleTag != null && lastStyleTag != styleTag) {
            nm?.cancel(LIVE_ISLAND_NOTIFICATION_ID)
        }
        lastStyleTag = styleTag
        lastRenderKey = renderKey

        val promotable = if (Build.VERSION.SDK_INT >= 36) {
            runCatching { notification.hasPromotableCharacteristics() }.getOrNull()
        } else {
            null
        }
        lastDiagnostic = buildString {
            append(style.label())
            append(" [").append(styleTag).append("]")
            if (snapshot.shortChip.isNotBlank()) append(" · ").append(snapshot.shortChip)
            if (promotable != null) append(if (promotable) " · ✓" else " · ⚠")
        }

        lastPostedNotification = notification
        runCatching { nm?.notify(LIVE_ISLAND_NOTIFICATION_ID, notification) }

        if (!snapshot.isPreview && (snapshot.kind == FluidCloudReducer.Kind.WAITING || snapshot.kind == FluidCloudReducer.Kind.ERROR)) {
            val sig = "${snapshot.hostId}:${snapshot.sessionId}:${snapshot.kind}:${snapshot.shortChip}"
            if (hapticAlerts && lastAlertSignature != sig) {
                lastAlertSignature = sig
                triggerGentleHaptic(isUrgent = snapshot.kind == FluidCloudReducer.Kind.ERROR)
            }
        } else {
            lastAlertSignature = null
        }
    }

    private fun triggerGentleHaptic(isUrgent: Boolean) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (isUrgent) {
                VibrationEffect.createWaveform(longArrayOf(0, 45, 70, 65), intArrayOf(0, 180, 0, 235), -1)
            } else {
                VibrationEffect.createOneShot(40L, 150)
            }
            vibrator.vibrate(effect)
        }
    }

    private fun buildNotification(
        snap: FluidCloudReducer.Snapshot,
        style: FluidCloudStyle,
        showDetails: Boolean,
        isDark: Boolean,
    ): Pair<Notification, String> {
        val zh = KettuStrings.isChinese()
        val accent = when (snap.kind) {
            FluidCloudReducer.Kind.RUNNING -> COLOR_RUNNING
            FluidCloudReducer.Kind.WAITING -> COLOR_WAITING
            FluidCloudReducer.Kind.DONE -> COLOR_COMPLETED
            FluidCloudReducer.Kind.ERROR -> COLOR_ERROR
            FluidCloudReducer.Kind.IDLE -> COLOR_RUNNING
        }

        val openIntent = if (snap.hostId != null && snap.sessionId != null) {
            KettuNotificationManager.sessionIntent(context, snap.hostId, snap.sessionId)
        } else {
            Intent(context, sh.kettu.android.app.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        val contentPi = PendingIntent.getActivity(
            context,
            LIVE_ISLAND_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val useMetric = style == FluidCloudStyle.METRICS && Build.VERSION.SDK_INT >= 37
        val useSummary = style == FluidCloudStyle.SUMMARY
        val useProgress = !useMetric && !useSummary && Build.VERSION.SDK_INT >= 36 && (
            snap.kind == FluidCloudReducer.Kind.RUNNING ||
                snap.kind == FluidCloudReducer.Kind.WAITING
            )

        val effectiveChip = when {
            useSummary -> {
                val done = snap.progressDone
                val total = snap.progressTotal
                if (done != null && total != null && total > 0) {
                    if (zh) "清单$done/$total" else "List $done/$total"
                } else {
                    if (zh) "摘要" else "Summary"
                }
            }
            else -> snap.shortChip
        }

        val redactedBody = when (snap.kind) {
            FluidCloudReducer.Kind.WAITING -> if (zh) "有 ${maxOf(1, snap.waitingCount)} 项请求等待处理" else "${maxOf(1, snap.waitingCount)} request(s) waiting"
            FluidCloudReducer.Kind.RUNNING -> if (zh) "${maxOf(1, snap.activeCount)} 个任务运行中" else "${maxOf(1, snap.activeCount)} session(s) running"
            FluidCloudReducer.Kind.DONE -> if (zh) "任务已完成，打开 Kettu 查看详情" else "Turn finished, open Kettu for details"
            FluidCloudReducer.Kind.ERROR -> if (zh) "任务异常，打开 Kettu 查看详情" else "Turn failed, open Kettu for details"
            FluidCloudReducer.Kind.IDLE -> "Kettu"
        }

        val styledTitle: CharSequence = when {
            !showDetails -> snap.hostName ?: "Kettu"
            useSummary -> buildSummaryCompactTitle(snap, zh)
            else -> buildSemanticTitle(snap, zh)
        }
        val styledBody: CharSequence = when {
            !showDetails -> redactedBody
            useSummary -> buildSummaryCompactLine(snap, zh)
            useMetric -> buildMetricFallbackSubtitle(snap, zh)
            else -> buildSemanticBody(snap)
        }
        val subTextLabel = when {
            !showDetails -> "Kettu"
            useMetric -> if (zh) "A17 仪表盘" else "A17 Metrics"
            useSummary -> if (zh) "清单摘要" else "Checklist"
            snap.isPreview -> if (zh) "流体云预览" else "Preview"
            else -> snap.hostName ?: snap.agentLabel
        }

        fun createBuilder(forceShortChipOnMetrics: Boolean): Pair<Notification.Builder, String> {
            val dismissPi = PendingIntent.getBroadcast(
                context,
                LIVE_ISLAND_NOTIFICATION_ID + 2,
                Intent(context, NotificationActionReceiver::class.java).apply { action = ACTION_DISMISS_ISLAND },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = Notification.Builder(context, CHANNEL_LIVE_ISLAND)
                .setSmallIcon(
                    if (showDetails) harnessSmallIcon(snap.agentId)
                    else Icon.createWithResource(context, R.drawable.ic_notification_icon),
                )
                .setContentTitle(styledTitle)
                .setContentText(styledBody)
                .setSubText(subTextLabel)
                .setColor(accent)
                .setColorized(false)
                .setOngoing(true)
                .setOnlyAlertOnce(snap.kind == FluidCloudReducer.Kind.RUNNING)
                .setVisibility(if (showDetails) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
                .setCategory(if (snap.kind == FluidCloudReducer.Kind.RUNNING) Notification.CATEGORY_PROGRESS else Notification.CATEGORY_STATUS)
                .setContentIntent(contentPi)
                .setDeleteIntent(dismissPi)

            if (showDetails) {
                builder.setLargeIcon(harnessBadgeIcon(snap.agentId, snap.agentLabel, isDark))
            } else {
                builder.setPublicVersion(buildRedactedPublicVersion(snap, accent, contentPi, zh))
            }

            if (showDetails && !snap.lastReplyEcho.isNullOrBlank()) {
                builder.setRemoteInputHistory(arrayOf(snap.lastReplyEcho))
            }

            when (snap.kind) {
                FluidCloudReducer.Kind.DONE -> if (!snap.isPreview) builder.setTimeoutAfter(FluidCloudReducer.DONE_KEEP_MS)
                FluidCloudReducer.Kind.ERROR -> if (!snap.isPreview) builder.setTimeoutAfter(FluidCloudReducer.ERROR_KEEP_MS)
                else -> Unit
            }

            if (!useMetric && snap.startedAtMs != null &&
                (snap.kind == FluidCloudReducer.Kind.RUNNING || snap.kind == FluidCloudReducer.Kind.WAITING)
            ) {
                builder.setWhen(snap.startedAtMs).setShowWhen(true).setUsesChronometer(true)
            } else {
                builder.setShowWhen(true)
            }

            var styleTag = "Standard"
            if (Build.VERSION.SDK_INT >= 36) {
                if ((!useMetric || forceShortChipOnMetrics) && effectiveChip.isNotBlank()) {
                    builder.setShortCriticalText(effectiveChip)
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

                styleTag = when {
                    useMetric && showDetails && Build.VERSION.SDK_INT >= 37 -> {
                        builder.setStyle(buildMetricStyleApi37(snap, zh))
                        "MetricStyle"
                    }
                    useProgress -> {
                        builder.setStyle(buildProgressStyle(snap, isDark, showDetails))
                        "ProgressStyle"
                    }
                    else -> {
                        builder.setStyle(
                            Notification.BigTextStyle()
                                .setBigContentTitle(styledTitle)
                                .setSummaryText(if (showDetails) "${snap.agentLabel} · ${if (zh) "清单摘要" else "Summary"}" else "Kettu")
                                .bigText(if (showDetails) buildDetailBigText(snap, zh) else redactedBody),
                        )
                        "BigTextStyle"
                    }
                }
            } else {
                builder.setStyle(Notification.BigTextStyle().bigText(if (showDetails) buildDetailBigText(snap, zh) else redactedBody))
                styleTag = "BigTextStyle"
            }

            // Direct card actions (require unlocked phone on Android 12+ and hide when privacy redaction is active)
            if (snap.isPreview) {
                builder.addAction(
                    Notification.Action.Builder(null, if (zh) "结束预览" else "End preview", dismissPi).build(),
                )
            } else if (showDetails) {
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

            return builder to styleTag
        }

        val (firstBuilder, firstTag) = createBuilder(forceShortChipOnMetrics = false)
        var built = firstBuilder.build()
        var finalTag = firstTag
        if (useMetric && Build.VERSION.SDK_INT >= 36) {
            val ok = runCatching { built.hasPromotableCharacteristics() }.getOrDefault(false)
            if (!ok) {
                val (fb, ft) = createBuilder(forceShortChipOnMetrics = true)
                built = fb.build()
                finalTag = "$ft+Chip"
            }
        }
        return built to finalTag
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

    private fun buildMetricStyleApi37(snap: FluidCloudReducer.Snapshot, zh: Boolean): Notification.Style {
        if (Build.VERSION.SDK_INT < 37) return buildProgressStyle(snap, isSystemDarkMode())
        val style = Notification.MetricStyle()
        val done = snap.progressDone
        val total = snap.progressTotal

        val m0 = when {
            snap.kind == FluidCloudReducer.Kind.WAITING -> Notification.Metric(
                Notification.Metric.FixedInt(maxOf(1, snap.waitingCount), if (zh) "待批" else "wait"),
                if (zh) "审批队列" else "Approvals",
                Notification.SEMANTIC_STYLE_CAUTION,
            )
            done != null && total != null && total > 0 -> Notification.Metric(
                Notification.Metric.FixedText("$done/$total", "Todo"),
                if (zh) "步骤进度" else "Progress",
                if (done >= total) Notification.SEMANTIC_STYLE_SAFE else Notification.SEMANTIC_STYLE_INFO,
            )
            snap.kind == FluidCloudReducer.Kind.DONE -> Notification.Metric(
                Notification.Metric.FixedText(if (zh) "完成" else "Done"),
                if (zh) "任务状态" else "Status",
                Notification.SEMANTIC_STYLE_SAFE,
            )
            snap.kind == FluidCloudReducer.Kind.ERROR -> Notification.Metric(
                Notification.Metric.FixedText(if (zh) "异常" else "Error"),
                if (zh) "任务状态" else "Status",
                Notification.SEMANTIC_STYLE_DANGER,
            )
            else -> Notification.Metric(
                Notification.Metric.FixedText(snap.shortChip.ifBlank { if (zh) "运行中" else "Live" }),
                if (zh) "当前状态" else "State",
                Notification.SEMANTIC_STYLE_INFO,
            )
        }
        style.addMetric(m0)

        val resetMs = snap.limitResetAtMs
        val startMs = snap.startedAtMs
        val turnMs = snap.lastTurnMs
        if (snap.kind == FluidCloudReducer.Kind.ERROR && resetMs != null && resetMs > System.currentTimeMillis()) {
            style.addMetric(
                Notification.Metric(
                    Notification.Metric.TimeDifference.forTimer(
                        Instant.ofEpochMilli(resetMs),
                        Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
                    ),
                    if (zh) "距恢复" else "Resets in",
                    Notification.SEMANTIC_STYLE_CAUTION,
                ),
            )
        } else if (startMs != null && (snap.kind == FluidCloudReducer.Kind.RUNNING || snap.kind == FluidCloudReducer.Kind.WAITING)) {
            val td = if (snap.kind == FluidCloudReducer.Kind.WAITING) {
                Notification.Metric.TimeDifference.forPausedStopwatch(
                    Duration.ofMillis((System.currentTimeMillis() - startMs).coerceAtLeast(0L)),
                    Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
                )
            } else {
                Notification.Metric.TimeDifference.forStopwatch(
                    Instant.ofEpochMilli(startMs),
                    Notification.Metric.TimeDifference.FORMAT_CHRONOMETER,
                )
            }
            style.addMetric(Notification.Metric(td, if (zh) "已耗时" else "Elapsed"))
        } else if (snap.kind == FluidCloudReducer.Kind.DONE && turnMs != null && turnMs > 0L) {
            style.addMetric(
                Notification.Metric(
                    Notification.Metric.FixedText(FluidCloudMarkdown.formatDuration(turnMs)),
                    if (zh) "本轮耗时" else "Turn time",
                    Notification.SEMANTIC_STYLE_SAFE,
                ),
            )
        } else if (done != null && total != null && total > 0) {
            val remain = (total - done).coerceAtLeast(0)
            style.addMetric(
                Notification.Metric(
                    Notification.Metric.FixedInt(remain, if (zh) "项" else "left"),
                    if (zh) "剩余待办" else "Remaining",
                    if (remain == 0) Notification.SEMANTIC_STYLE_SAFE else Notification.SEMANTIC_STYLE_UNSPECIFIED,
                ),
            )
        }

        val m2 = if (snap.activeCount > 1) {
            Notification.Metric(
                Notification.Metric.FixedInt(snap.activeCount, if (zh) "会话" else "runs"),
                if (zh) "并行任务" else "Active",
                Notification.SEMANTIC_STYLE_INFO,
            )
        } else {
            Notification.Metric(
                Notification.Metric.FixedText(snap.agentLabel),
                if (zh) "执行引擎" else "Agent",
            )
        }
        style.addMetric(m2)
        style.setCriticalMetric(0)
        return style
    }

    private fun buildProgressStyle(snap: FluidCloudReducer.Snapshot, isDark: Boolean, showDetails: Boolean = true): Notification.ProgressStyle {
        val style = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressStartIcon(Icon.createWithResource(context, R.drawable.ic_notification_icon))
        if (!showDetails) {
            style.setProgressIndeterminate(true)
            return style
        }
        style.setProgressTrackerIcon(harnessTrackerIcon(snap.agentId, snap.agentLabel, isDark))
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

    private fun buildSummaryCompactTitle(snap: FluidCloudReducer.Snapshot, zh: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        val done = snap.progressDone
        val total = snap.progressTotal
        if (done != null && total != null && total > 0) {
            appendSemantic(sb, "Todo $done/$total · ", if (done >= total) SEMANTIC_SAFE else SEMANTIC_INFO)
        } else {
            appendSemantic(sb, if (zh) "摘要 · " else "Summary · ", SEMANTIC_INFO)
        }
        val headline = snap.userPrompt?.takeIf { it.isNotBlank() }?.let {
            if (it.length > 24) it.take(24) + "…" else it
        } ?: snap.title
        sb.append(headline)
        return sb
    }

    private fun buildSummaryCompactLine(snap: FluidCloudReducer.Snapshot, zh: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        val summary = snap.replySummary?.takeIf { it.isNotBlank() }
        if (snap.kind == FluidCloudReducer.Kind.DONE && summary != null) {
            appendSemantic(sb, "✨ ", SEMANTIC_SAFE)
            sb.append(summary.take(48))
            return sb
        }
        val items = snap.todoItems
        if (items.isNotEmpty()) {
            val doneCount = items.count { it.status == PlanItem.Status.COMPLETED }
            val inProg = items.firstOrNull { it.status == PlanItem.Status.IN_PROGRESS }
            val nextPending = items.firstOrNull { it.status == PlanItem.Status.PENDING }
            if (doneCount > 0) appendSemantic(sb, "✓$doneCount ", SEMANTIC_SAFE)
            if (inProg != null) {
                appendSemantic(sb, "▸${inProg.content.take(16)}", SEMANTIC_INFO)
            } else if (doneCount >= items.size) {
                appendSemantic(sb, if (zh) "全部 ${items.size} 项已完成" else "All ${items.size} done", SEMANTIC_SAFE)
            }
            if (summary != null) {
                sb.append(" · ").append(summary.take(22))
            } else if (nextPending != null) {
                if (sb.isNotEmpty()) sb.append("  ")
                sb.append("○${nextPending.content.take(12)}")
            }
            return sb
        }
        if (summary != null) {
            appendSemantic(sb, "✨ ", SEMANTIC_INFO)
            sb.append(summary.take(48))
            return sb
        }
        return buildSemanticBody(snap)
    }

    private fun buildMetricFallbackSubtitle(snap: FluidCloudReducer.Snapshot, zh: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        val summary = snap.replySummary?.takeIf { it.isNotBlank() }
        if (summary != null) {
            appendSemantic(sb, "✨ ", if (snap.kind == FluidCloudReducer.Kind.DONE) SEMANTIC_SAFE else SEMANTIC_INFO)
            sb.append(summary.take(48))
            return sb
        }
        val done = snap.progressDone
        val total = snap.progressTotal
        if (done != null && total != null && total > 0) {
            appendSemantic(
                sb,
                if (zh) "进度 $done/$total" else "Progress $done/$total",
                if (done >= total) SEMANTIC_SAFE else SEMANTIC_INFO,
            )
        } else {
            appendSemantic(sb, snap.shortChip.ifBlank { if (zh) "运行中" else "Live" }, SEMANTIC_INFO)
        }
        if (snap.activeCount > 1) {
            sb.append(if (zh) " · 并行 ${snap.activeCount}" else " · ${snap.activeCount} active")
        }
        snap.userPrompt?.takeIf { it.isNotBlank() }?.let {
            sb.append(if (zh) " · 问「${it.take(18)}」" else " · \"${it.take(18)}\"")
        } ?: sb.append(" · ${snap.agentLabel}")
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
