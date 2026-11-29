package sh.kettu.android.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
import sh.kettu.kit.model.LastTurn
import sh.kettu.kit.model.PlanProgress
import sh.kettu.kit.model.SessionStatus
import sh.kettu.kit.model.SessionSummary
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

data class HostSessionRef(
    val hostId: String,
    val hostName: String,
    val session: SessionSummary,
)

/**
 * Native Android 16 / Android 17 Promoted Ongoing Notification (ColorOS 16/17 Fluid Cloud) engine
 * embedded directly into the official Kettu Android app:
 * - Promotes to status bar capsule, expanded Fluid Cloud card, and Lock Screen without OEM SDKs
 * - Supports ProgressStyle (colored Todo segments), Android 17 MetricStyle (3-column live metrics +
 *   limit-reset countdown), and BigTextStyle with Android 17 SemanticStyle annotations
 * - Suppresses already-completed Todos on subsequent turns (celebrates completion once on DONE)
 * - Direct session deep-link + one-tap Stop (`sessions.cancel`) + Lock Screen privacy redaction
 * - Diff deduplication & cancel-before-style-switch so ColorOS rebuilds templates cleanly
 */
class FluidCloudLiveUpdates(private val context: Context) {

    companion object {
        const val CHANNEL_LIVE_ISLAND = "kettu_live_island_v2"
        const val LIVE_ISLAND_NOTIFICATION_ID = 90011
        const val ACTION_CANCEL_SESSION = "sh.kettu.android.action.CANCEL_SESSION"
        const val ACTION_DISMISS_ISLAND = "sh.kettu.android.action.DISMISS_ISLAND"

        private const val DONE_KEEP_MS = 45_000L
        private const val ERROR_KEEP_MS = 120_000L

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

    private enum class Kind { IDLE, RUNNING, WAITING, DONE, ERROR }

    private data class Snapshot(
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
        val limitResetAtMs: Long? = null,
    )

    private data class RecentEvent(
        val ref: HostSessionRef,
        val observedAtMs: Long,
        val isError: Boolean,
        val isLimit: Boolean,
        val showCompletedPlan: Boolean,
    )

    private data class RenderKey(
        val snapshot: Snapshot,
        val style: FluidCloudStyle,
        val showDetails: Boolean,
    )

    private val nm: NotificationManager? = context.getSystemService(NotificationManager::class.java)
    private val badgeCache = ConcurrentHashMap<String, Icon>()
    private val previouslyActiveIds = mutableSetOf<String>()
    private val incompletePlanSeenInTurn = mutableSetOf<String>()
    private val completedPlanAlreadyShown = mutableMapOf<String, String>()
    private var recentEvent: RecentEvent? = null
    private var dismissedAtMs: Long = 0L
    private var lastRenderKey: RenderKey? = null
    private var lastStyleTag: String? = null

    fun ensureChannel() {
        val manager = nm ?: return
        val channel = NotificationChannel(
            CHANNEL_LIVE_ISLAND,
            if (KettuStrings.isChinese()) "流体云 / 实时更新" else "Fluid Cloud & Live Updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = if (KettuStrings.isChinese()) {
                "在状态栏胶囊、流体云与锁屏实时展示运行进度、待审批与完成状态"
            } else {
                "Shows live session progress, pending approvals, and completion on status bar and Lock Screen"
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

    fun dismissTransient() {
        dismissedAtMs = System.currentTimeMillis()
        recentEvent = null
        cancel()
    }

    fun cancel() {
        lastRenderKey = null
        lastStyleTag = null
        nm?.cancel(LIVE_ISLAND_NOTIFICATION_ID)
    }

    @Synchronized
    fun sync(
        enabled: Boolean,
        liveUpdatesEnabled: Boolean,
        hasPermission: Boolean,
        showLockScreenDetails: Boolean,
        style: FluidCloudStyle,
        allSessions: List<HostSessionRef>,
    ) {
        if (!enabled || !liveUpdatesEnabled || !hasPermission) {
            cancel()
            return
        }
        val nowMs = System.currentTimeMillis()
        val snapshot = reduce(allSessions, nowMs)
        if (snapshot == null || snapshot.kind == Kind.IDLE) {
            cancel()
            return
        }

        val renderKey = RenderKey(snapshot, style, showLockScreenDetails)
        if (lastRenderKey == renderKey) return

        ensureChannel()
        val (notification, styleTag) = buildNotification(snapshot, style, showLockScreenDetails)
        if (lastStyleTag != null && lastStyleTag != styleTag) {
            nm?.cancel(LIVE_ISLAND_NOTIFICATION_ID)
        }
        lastStyleTag = styleTag
        lastRenderKey = renderKey
        runCatching { nm?.notify(LIVE_ISLAND_NOTIFICATION_ID, notification) }
    }

    private fun planSignature(plan: PlanProgress?): String? {
        if (plan == null || plan.total <= 0) return null
        return "${plan.done}/${plan.total}|${plan.current?.text.orEmpty()}"
    }

    private fun shouldSuppressPlan(sessionId: String, plan: PlanProgress?, allowJustCompleted: Boolean = false): Boolean {
        val sig = planSignature(plan) ?: return true
        val allDone = plan!!.done >= plan.total
        if (!allDone) return false
        if (allowJustCompleted) return false
        if (completedPlanAlreadyShown[sessionId] == sig) return true
        return !incompletePlanSeenInTurn.contains(sessionId)
    }

    private fun reduce(allSessions: List<HostSessionRef>, nowMs: Long): Snapshot? {
        val currentActive = mutableSetOf<String>()
        for (ref in allSessions) {
            val s = ref.session
            val sid = "${ref.hostId}:${s.id}"
            val plan = s.plan?.takeIf { it.total > 0 }
            val sig = planSignature(plan)
            val allDone = plan != null && plan.done >= plan.total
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
                recentEvent = RecentEvent(
                    ref = ref,
                    observedAtMs = nowMs,
                    isError = isErr,
                    isLimit = isLimit,
                    showCompletedPlan = !isErr && hadIncomplete,
                )
            }
        }
        previouslyActiveIds.clear()
        previouslyActiveIds.addAll(currentActive)

        recentEvent?.let { ev ->
            val keepMs = if (ev.isError) ERROR_KEEP_MS else DONE_KEEP_MS
            if (nowMs - ev.observedAtMs > keepMs) recentEvent = null
        }

        val waiting = allSessions
            .filter { it.session.permissionCount > 0 || it.session.status == SessionStatus.AWAITING_PERMISSION }
            .sortedByDescending { it.session.updatedAt }
        val running = allSessions
            .filter { (it.session.status.isRunning || it.session.turnStartedAt != null) && it.session.permissionCount <= 0 && it.session.status != SessionStatus.AWAITING_PERMISSION }
            .sortedByDescending { it.session.updatedAt }

        val zh = KettuStrings.isChinese()

        if (waiting.isNotEmpty()) {
            val lead = waiting.first()
            val s = lead.session
            val sid = "${lead.hostId}:${s.id}"
            val totalWaiting = waiting.sumOf { maxOf(1, it.session.permissionCount) }
            val rawPlan = s.plan?.takeIf { it.total > 0 }
            val plan = if (shouldSuppressPlan(sid, rawPlan)) null else rawPlan
            val agentLabel = displayAgent(s.agentId)
            val title = s.title?.takeIf { it.isNotBlank() } ?: (if (zh) "待处理会话" else "Session")
            val chip = when {
                totalWaiting > 1 -> if (zh) "${totalWaiting}待批" else "$totalWaiting wait"
                else -> if (zh) "待审批" else "Approve"
            }
            val sub = s.description?.takeIf { it.isNotBlank() }
                ?: (if (zh) "${lead.hostName} · 等待你确认授权" else "${lead.hostName} · Waiting for approval")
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
                startedAtMs = s.turnStartedAt?.toLong() ?: s.updatedAt.toLong().takeIf { it > 0L },
                activeCount = running.size,
                waitingCount = totalWaiting,
                progressDone = plan?.done,
                progressTotal = plan?.total,
                currentStepText = plan?.current?.text,
            )
        }

        if (running.isNotEmpty()) {
            val lead = running.first()
            val s = lead.session
            val sid = "${lead.hostId}:${s.id}"
            val rawPlan = s.plan?.takeIf { it.total > 0 }
            val plan = if (shouldSuppressPlan(sid, rawPlan)) null else rawPlan
            val agentLabel = displayAgent(s.agentId)
            val title = s.title?.takeIf { it.isNotBlank() } ?: (if (zh) "运行中会话" else "Running")
            val chip = when {
                running.size > 1 -> if (zh) "${running.size}运行中" else "${running.size} live"
                plan != null -> "${plan.done}/${plan.total} " + (if (zh) "运行" else "run")
                else -> if (zh) "运行中" else "Running"
            }.take(7)
            val sub = buildString {
                if (running.size > 1) append(if (zh) "共 ${running.size} 个任务 · " else "${running.size} running · ")
                if (plan != null) {
                    append("Todo ${plan.done}/${plan.total}")
                    plan.current?.text?.takeIf { it.isNotBlank() }?.let { append(" · ▸ $it") }
                } else {
                    append(lead.hostName)
                    s.branch?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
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
                startedAtMs = s.turnStartedAt?.toLong() ?: s.updatedAt.toLong().takeIf { it > 0L } ?: nowMs,
                activeCount = running.size,
                waitingCount = 0,
                progressDone = plan?.done,
                progressTotal = plan?.total,
                currentStepText = plan?.current?.text,
            )
        }

        recentEvent?.takeIf { it.observedAtMs > dismissedAtMs }?.let { ev ->
            val s = ev.ref.session
            val sid = "${ev.ref.hostId}:${s.id}"
            val agentLabel = displayAgent(s.agentId)
            val title = s.title?.takeIf { it.isNotBlank() } ?: ev.ref.hostName
            val rawPlan = s.plan?.takeIf { it.total > 0 }
            val plan = if (shouldSuppressPlan(sid, rawPlan, allowJustCompleted = ev.showCompletedPlan)) null else rawPlan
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
                    progressDone = plan?.done,
                    progressTotal = plan?.total,
                    limitResetAtMs = if (ev.isLimit) resetMs else null,
                )
            } else {
                val sub = when {
                    plan != null && plan.done >= plan.total ->
                        if (zh) "全部 ${plan.total} 项 Todo 已完成 · ${ev.ref.hostName}" else "All ${plan.total} Todo items done"
                    else -> if (zh) "本轮已完成 · 点击打开会话" else "Turn finished · Tap to open"
                }
                return Snapshot(
                    kind = Kind.DONE,
                    shortChip = if (plan != null) "${plan.done}/${plan.total}" + (if (zh) "完" else "✓") else (if (zh) "已完成" else "Done"),
                    title = "$agentLabel · $title",
                    subtitle = sub,
                    hostId = ev.ref.hostId,
                    hostName = ev.ref.hostName,
                    sessionId = s.id,
                    agentId = s.agentId,
                    agentLabel = agentLabel,
                    startedAtMs = null,
                    progressDone = plan?.done,
                    progressTotal = plan?.total,
                )
            }
        }
        return null
    }

    private fun buildNotification(
        snap: Snapshot,
        style: FluidCloudStyle,
        showDetails: Boolean,
    ): Pair<Notification, String> {
        val zh = KettuStrings.isChinese()
        val accent = when (snap.kind) {
            Kind.RUNNING -> COLOR_RUNNING
            Kind.WAITING -> COLOR_WAITING
            Kind.DONE -> COLOR_COMPLETED
            Kind.ERROR -> COLOR_ERROR
            Kind.IDLE -> COLOR_RUNNING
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
            snap.kind == Kind.RUNNING || (snap.kind == Kind.WAITING && (snap.progressTotal ?: 0) > 0)
            )

        val styledTitle = buildSemanticTitle(snap, zh)
        val styledBody = buildSemanticBody(snap)

        fun createBuilder(forceShortChipOnMetrics: Boolean): Pair<Notification.Builder, String> {
            val builder = Notification.Builder(context, CHANNEL_LIVE_ISLAND)
                .setSmallIcon(R.drawable.ic_notification_icon)
                .setLargeIcon(agentBadge(snap.agentLabel))
                .setContentTitle(styledTitle)
                .setContentText(styledBody)
                .setSubText(snap.hostName ?: "Kettu")
                .setColor(accent)
                .setOngoing(true)
                .setOnlyAlertOnce(snap.kind == Kind.RUNNING)
                .setVisibility(if (showDetails) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
                .setCategory(if (snap.kind == Kind.RUNNING) Notification.CATEGORY_PROGRESS else Notification.CATEGORY_STATUS)
                .setContentIntent(contentPi)

            if (!showDetails) {
                builder.setPublicVersion(buildRedactedPublicVersion(snap, accent, contentPi, zh))
            }

            when (snap.kind) {
                Kind.DONE -> builder.setTimeoutAfter(DONE_KEEP_MS)
                Kind.ERROR -> builder.setTimeoutAfter(ERROR_KEEP_MS)
                else -> Unit
            }

            if (!useMetric && snap.startedAtMs != null && (snap.kind == Kind.RUNNING || snap.kind == Kind.WAITING)) {
                builder.setWhen(snap.startedAtMs).setShowWhen(true).setUsesChronometer(true)
            } else {
                builder.setShowWhen(true)
            }

            var styleTag = "Standard"
            if (Build.VERSION.SDK_INT >= 36) {
                if ((!useMetric || forceShortChipOnMetrics) && snap.shortChip.isNotBlank()) {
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

                styleTag = when {
                    useMetric && Build.VERSION.SDK_INT >= 37 -> {
                        builder.setStyle(buildMetricStyleApi37(snap, zh))
                        "MetricStyle"
                    }
                    useProgress -> {
                        builder.setStyle(buildProgressStyle(snap))
                        "ProgressStyle"
                    }
                    else -> {
                        builder.setStyle(
                            Notification.BigTextStyle()
                                .setBigContentTitle(styledTitle)
                                .bigText(buildDetailBigText(snap, zh)),
                        )
                        "BigTextStyle"
                    }
                }
            } else {
                builder.setStyle(Notification.BigTextStyle().bigText(buildDetailBigText(snap, zh)))
                styleTag = "BigTextStyle"
            }

            // Direct card actions
            if (snap.kind == Kind.RUNNING && snap.hostId != null && snap.sessionId != null) {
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
                builder.addAction(
                    Notification.Action.Builder(null, if (zh) "■ 停止" else "Stop", cancelPi).build(),
                )
            } else if (snap.kind == Kind.DONE || snap.kind == Kind.ERROR) {
                val dismissPi = PendingIntent.getBroadcast(
                    context,
                    LIVE_ISLAND_NOTIFICATION_ID + 2,
                    Intent(context, NotificationActionReceiver::class.java).apply { action = ACTION_DISMISS_ISLAND },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(
                    Notification.Action.Builder(null, if (zh) "收起" else "Dismiss", dismissPi).build(),
                )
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

    private fun buildMetricStyleApi37(snap: Snapshot, zh: Boolean): Notification.Style {
        if (Build.VERSION.SDK_INT < 37) return buildProgressStyle(snap)
        val style = Notification.MetricStyle()
        val done = snap.progressDone
        val total = snap.progressTotal

        val m0 = when {
            snap.kind == Kind.WAITING -> Notification.Metric(
                Notification.Metric.FixedInt(maxOf(1, snap.waitingCount), if (zh) "待批" else "wait"),
                if (zh) "审批队列" else "Approvals",
                Notification.SEMANTIC_STYLE_CAUTION,
            )
            done != null && total != null && total > 0 -> Notification.Metric(
                Notification.Metric.FixedText("$done/$total", "Todo"),
                if (zh) "步骤进度" else "Progress",
                if (done >= total) Notification.SEMANTIC_STYLE_SAFE else Notification.SEMANTIC_STYLE_INFO,
            )
            snap.kind == Kind.DONE -> Notification.Metric(
                Notification.Metric.FixedText(if (zh) "完成" else "Done"),
                if (zh) "任务状态" else "Status",
                Notification.SEMANTIC_STYLE_SAFE,
            )
            snap.kind == Kind.ERROR -> Notification.Metric(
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
        if (snap.kind == Kind.ERROR && resetMs != null && resetMs > System.currentTimeMillis()) {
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
        } else if (startMs != null && (snap.kind == Kind.RUNNING || snap.kind == Kind.WAITING)) {
            val td = if (snap.kind == Kind.WAITING) {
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

    private fun buildProgressStyle(snap: Snapshot): Notification.ProgressStyle {
        val style = Notification.ProgressStyle().setStyledByProgress(true)
        val done = snap.progressDone
        val total = snap.progressTotal
        if (done != null && total != null && total in 2..12) {
            val baseLen = 100 / total
            var cursor = 0
            for (i in 0 until total) {
                val segLen = if (i == total - 1) 100 - cursor else baseLen
                val color = when {
                    i < done -> COLOR_COMPLETED
                    i == done && snap.kind == Kind.WAITING -> COLOR_WAITING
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
            val colors = listOf(0xFF6366F1.toInt(), COLOR_RUNNING, COLOR_COMPLETED)
            style.addProgressSegment(Notification.ProgressStyle.Segment(34).setColor(colors[0]))
            style.addProgressSegment(Notification.ProgressStyle.Segment(33).setColor(colors[1]))
            style.addProgressSegment(Notification.ProgressStyle.Segment(33).setColor(COLOR_PENDING))
            style.addProgressPoint(Notification.ProgressStyle.Point(34).setColor(COLOR_COMPLETED))
            style.addProgressPoint(Notification.ProgressStyle.Point(67).setColor(COLOR_RUNNING))
            style.setProgress(52)
        }
        return style
    }

    private fun buildSemanticTitle(snap: Snapshot, zh: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        when (snap.kind) {
            Kind.WAITING -> appendSemantic(sb, if (zh) "[待审批] " else "[Approve] ", SEMANTIC_CAUTION)
            Kind.ERROR -> appendSemantic(sb, if (zh) "[异常] " else "[Error] ", SEMANTIC_DANGER)
            Kind.DONE -> appendSemantic(sb, if (zh) "[完成] " else "[Done] ", SEMANTIC_SAFE)
            else -> Unit
        }
        sb.append(snap.title)
        return sb
    }

    private fun buildSemanticBody(snap: Snapshot): CharSequence {
        val sb = SpannableStringBuilder()
        val semantic = when (snap.kind) {
            Kind.WAITING -> SEMANTIC_CAUTION
            Kind.ERROR -> SEMANTIC_DANGER
            Kind.DONE -> SEMANTIC_SAFE
            else -> SEMANTIC_NONE
        }
        appendSemantic(sb, snap.subtitle, semantic)
        return sb
    }

    private fun buildDetailBigText(snap: Snapshot, zh: Boolean): CharSequence {
        val sb = SpannableStringBuilder()
        sb.append(buildSemanticBody(snap))
        val done = snap.progressDone
        val total = snap.progressTotal
        if (done != null && total != null && total > 0) {
            sb.append("\n")
            appendSemantic(sb, "Todo ($done/$total)", if (done >= total) SEMANTIC_SAFE else SEMANTIC_INFO)
            snap.currentStepText?.takeIf { it.isNotBlank() }?.let {
                sb.append("\n")
                appendSemantic(sb, "▸ $it", SEMANTIC_INFO)
            }
        }
        if (snap.activeCount > 1) {
            sb.append("\n")
            sb.append(if (zh) "共 ${snap.activeCount} 个活跃任务" else "${snap.activeCount} active sessions")
        }
        return sb
    }

    private fun buildRedactedPublicVersion(
        snap: Snapshot,
        accent: Int,
        contentPi: PendingIntent,
        zh: Boolean,
    ): Notification {
        val text = when (snap.kind) {
            Kind.WAITING -> if (zh) "有 ${maxOf(1, snap.waitingCount)} 项请求等待处理" else "${maxOf(1, snap.waitingCount)} request(s) waiting"
            Kind.RUNNING -> if (zh) "${maxOf(1, snap.activeCount)} 个任务运行中" else "${maxOf(1, snap.activeCount)} session(s) running"
            Kind.DONE -> if (zh) "任务已完成，解锁查看详情" else "Turn finished, unlock for details"
            Kind.ERROR -> if (zh) "任务异常，解锁查看详情" else "Turn failed, unlock for details"
            Kind.IDLE -> "Kettu"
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

    private fun displayAgent(agentId: String): String = when (agentId.lowercase(Locale.US)) {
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

    private fun agentBadge(agentName: String): Icon {
        val key = agentName.lowercase(Locale.US)
        badgeCache[key]?.let { return it }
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
        badgeCache[key] = icon
        return icon
    }
}
