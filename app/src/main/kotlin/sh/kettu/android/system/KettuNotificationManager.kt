package sh.kettu.android.system

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import sh.kettu.android.R
import sh.kettu.android.app.KettuStrings
import sh.kettu.android.app.MainActivity
import sh.kettu.kit.model.SessionAttention
import sh.kettu.kit.model.SessionSummary
import sh.kettu.kit.push.HostAttention
import sh.kettu.kit.push.PushNotice
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android 原生通知与 Live Updates 管理器（对应 iOS Notifications + Live Activity）。
 * - 每个会话保留一条最新通知，新的覆盖旧的，已在其他设备回答的自动撤回
 * - 授权请求通知带「允许一次」与「拒绝」锁屏快捷按钮
 * - 当存在待处理请求时展示持续性的 Live Updates 进度通知
 */
class KettuNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_GROUP_ALERTS = "kettu_group_alerts"
        const val CHANNEL_GROUP_LIVE = "kettu_group_live"

        const val CHANNEL_ATTENTION = "kettu_attention"
        const val CHANNEL_UPDATES = "kettu_updates"
        const val CHANNEL_LIVE = "kettu_live_updates"

        const val GROUP_ATTENTION = "sh.kettu.android.group.ATTENTION"
        const val GROUP_UPDATES = "sh.kettu.android.group.UPDATES"
        const val GROUP_LIVE = "sh.kettu.android.group.LIVE"

        const val ACTION_ALLOW_ONCE = "sh.kettu.android.action.ALLOW_ONCE"
        const val ACTION_DENY = "sh.kettu.android.action.DENY"
        const val ACTION_NOTIFICATION_DISMISSED = "sh.kettu.android.action.NOTIFICATION_DISMISSED"
        const val EXTRA_HOST_ID = "host_id"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_REQUEST_ID = "request_id"
        const val EXTRA_OPTION_ID = "option_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_GROUP_KEY = "group_key"
        const val EXTRA_OPEN_OVERVIEW = "open_overview"
        const val EXTRA_DISCOVERY_HOST_ID = "discovery_host_id"
        const val EXTRA_DISCOVERY_REQUEST_ID = "discovery_request_id"

        private const val LIVE_NOTIFICATION_ID = 90001
        private const val SUMMARY_ATTENTION_ID = 90101
        private const val SUMMARY_UPDATES_ID = 90102

        internal fun buildGroupSummaryPlan(
            groupKey: String,
            items: List<GroupSummaryItem>,
            showDetails: Boolean,
            zh: Boolean,
        ): GroupSummaryPlan? {
            if (items.size < 2) return null
            val isAttention = groupKey == GROUP_ATTENTION
            val count = items.size
            val title = if (isAttention) {
                if (zh) "$count 项待审批请求" else "$count approval requests"
            } else {
                if (zh) "$count 条会话动态" else "$count session updates"
            }
            val summaryText = if (isAttention) {
                if (zh) "待你处理 · $count 项" else "Needs attention · $count"
            } else {
                if (zh) "会话动态 · $count 条" else "Session updates · $count"
            }
            val redactedText = if (isAttention) {
                if (zh) "有 $count 项请求等待你确认" else "$count requests waiting for your answer"
            } else {
                if (zh) "有 $count 条来自电脑的新动态" else "$count new updates from your computers"
            }
            val lines = if (showDetails) {
                items.take(5).mapNotNull { item ->
                    val t = item.title.trim()
                    val b = item.body.trim()
                    when {
                        t.isNotEmpty() && b.isNotEmpty() -> "$t · $b"
                        t.isNotEmpty() -> t
                        b.isNotEmpty() -> b
                        else -> null
                    }
                }
            } else {
                emptyList()
            }
            return GroupSummaryPlan(
                title = title,
                summaryText = summaryText,
                inboxLines = lines,
                redactedText = redactedText,
            )
        }

        /** Opens a session of a computer in Kettu. */
        fun sessionIntent(context: Context, hostId: String, sessionId: String): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_HOST_ID, hostId)
                putExtra(EXTRA_SESSION_ID, sessionId)
            }

        /** Opens the Overview screen to manage multiple concurrent sessions. */
        fun overviewIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_OVERVIEW, true)
            }

        /** Opens Kettu and prioritizes the pending discovery pairing sheet for [hostId]. */
        fun discoveryIntent(context: Context, hostId: String, requestId: Int? = null): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_DISCOVERY_HOST_ID, hostId)
                if (requestId != null) putExtra(EXTRA_DISCOVERY_REQUEST_ID, requestId)
            }
    }

    /** Pure-JVM plan for rendering a bundled Android notification group summary. */
    internal data class GroupSummaryItem(
        val title: String,
        val body: String,
    )

    internal data class GroupSummaryPlan(
        val title: String,
        val summaryText: String,
        val inboxLines: List<String>,
        val redactedText: String,
    )

    private class Shown(val kind: HostAttention.Kind, var applied: Boolean = false)

    private val prefs = context.getSharedPreferences("kettu_notify_prefs", Context.MODE_PRIVATE)
    private val pushTagPrefs = context.getSharedPreferences("kettu_push_tags", Context.MODE_PRIVATE)
    private val shown = ConcurrentHashMap<String, Shown>()
    private val fluidCloud = FluidCloudLiveUpdates(context)
    private var waitingSince = 0L

    /** Optional hook invoked when notifications or Live Updates are disabled. */
    @Volatile
    var onCancelLiveUpdates: (() -> Unit)? = null

    /** Settings > Allow notifications, which every notification of Kettu's follows. */
    var enabled: Boolean
        get() = prefs.getBoolean("notificationsEnabled", true)
        set(value) {
            prefs.edit().putBoolean("notificationsEnabled", value).apply()
            if (!value) {
                onCancelLiveUpdates?.invoke()
                KettuKeepAliveService.stop(context)
                fluidCloud.cancel()
                shown.clear()
                NotificationManagerCompat.from(context).cancelAll()
            }
        }

    var showLockScreenDetails: Boolean
        get() = prefs.getBoolean("showLockScreenDetails", true)
        set(value) = prefs.edit().putBoolean("showLockScreenDetails", value).apply()

    var liveUpdatesEnabled: Boolean
        get() = prefs.getBoolean("liveUpdatesEnabled", true)
        set(value) {
            prefs.edit().putBoolean("liveUpdatesEnabled", value).apply()
            if (!value) {
                fluidCloud.cancel()
                cancelLegacyLiveWaiting()
                onCancelLiveUpdates?.invoke()
            }
        }

    fun dismissFluidCloud() {
        fluidCloud.dismissTransient()
    }

    fun updateFluidCloudDigest(
        hostId: String,
        sessionId: String,
        updater: (FluidSessionDigest) -> FluidSessionDigest,
    ): Boolean = fluidCloud.updateDigest(hostId, sessionId, updater)

    fun currentFluidCloudDigest(hostId: String, sessionId: String): FluidSessionDigest? =
        fluidCloud.currentDigest(hostId, sessionId)

    fun recordFluidCloudQuickReply(hostId: String, sessionId: String, text: String) {
        fluidCloud.recordQuickReply(hostId, sessionId, text)
    }

    fun pruneFluidCloud(knownKeys: Set<String>) {
        fluidCloud.pruneToKnownKeys(knownKeys)
    }

    fun removeFluidCloudHost(hostId: String) {
        fluidCloud.removeHost(hostId)
    }

    /** Returns `(LIVE_ISLAND_NOTIFICATION_ID, Notification)` when an active Android 16+ Live Update is posted. */
    fun currentFluidCloudForegroundPair(): Pair<Int, Notification>? =
        fluidCloud.currentForegroundNotificationPair()

    fun syncFluidCloud(
        allSessions: List<HostSessionRef>,
        suppressedKeys: Set<String> = emptySet(),
    ): FluidCloudLiveUpdates.SyncedLead? =
        fluidCloud.sync(
            enabled = enabled,
            liveUpdatesEnabled = liveUpdatesEnabled,
            hasPermission = hasPermission(),
            showLockScreenDetails = showLockScreenDetails,
            allSessions = allSessions,
            suppressedKeys = suppressedKeys,
        )

    /** Immediately mirrors an encrypted cold-start FCM push into the Android 16+ Fluid Cloud capsule. */
    internal fun showFluidCloudFromPush(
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
        fluidCloud.showFromPush(
            enabled = enabled,
            liveUpdatesEnabled = liveUpdatesEnabled,
            hasPermission = hasPermission(),
            showLockScreenDetails = showLockScreenDetails,
            kind = kind,
            hostId = hostId,
            hostName = hostName,
            sessionId = sessionId,
            title = title,
            body = body,
            waitingCount = waitingCount,
            allowOnce = allowOnce,
            requireBiometricForAllow = requireBiometricForAllow,
            details = details,
        )
    }

    /** Dismisses any push-driven Fluid Cloud capsule matching the withdrawn session. */
    fun withdrawFluidCloudFromPush(hostId: String, sessionId: String?) {
        fluidCloud.withdrawFromPush(hostId, sessionId)
    }

    /** 是否在有运行中会话或待处理请求且退入后台时按需保持加密长连接。 */
    var keepAliveInBackgroundEnabled: Boolean
        get() = prefs.getBoolean("keepAliveInBackgroundEnabled", true)
        set(value) {
            prefs.edit().putBoolean("keepAliveInBackgroundEnabled", value).apply()
            if (!value) {
                KettuKeepAliveService.stop(context)
            }
        }

    /** Registers notification channels and groups, isolating the API 36+ promoted channel from legacy. */
    fun ensureChannels() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val zh = KettuStrings.isChinese()
        nm.createNotificationChannelGroups(
            listOf(
                NotificationChannelGroup(
                    CHANNEL_GROUP_ALERTS,
                    if (zh) "会话提醒" else "Session alerts",
                ),
                NotificationChannelGroup(
                    CHANNEL_GROUP_LIVE,
                    if (zh) "实时状态" else "Live status",
                ),
            ),
        )
        val attention = NotificationChannel(
            CHANNEL_ATTENTION,
            KettuStrings.t("Needs your answer"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            group = CHANNEL_GROUP_ALERTS
            description = KettuStrings.t("Permission approvals, questions, and plan reviews")
            enableVibration(true)
        }
        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            KettuStrings.t("Session updates"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            group = CHANNEL_GROUP_ALERTS
            description = KettuStrings.t("Finished turns and errors")
        }
        val channels = mutableListOf(attention, updates)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            channels += NotificationChannel(
                CHANNEL_LIVE,
                KettuStrings.t("Live updates"),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                group = CHANNEL_GROUP_LIVE
                description = KettuStrings.t("Ongoing requests waiting for your answer")
                setShowBadge(false)
            }
        }
        nm.createNotificationChannels(channels)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            fluidCloud.ensureChannel()
        }
        KettuKeepAliveService.ensureChannel(context)
    }

    /** Returns true on Android 16 (API 36) and later where Promoted Live Updates are supported. */
    fun supportsPromotedLiveUpdates(): Boolean = LiveUpdatesController.supportsPromotedLiveUpdates()

    /** Checks whether Android currently allows promoted live update notifications for Kettu. */
    fun canPostPromotedNotifications(): Boolean = LiveUpdatesController.canPostPromotedNotifications(context)

    /** Cancels any legacy (API <= 35) waiting Live Update banner. */
    fun cancelLegacyLiveWaiting() {
        waitingSince = 0L
        runCatching { NotificationManagerCompat.from(context).cancel(LIVE_NOTIFICATION_ID) }
    }

    fun hasPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * A request that waits for the user. Its buttons answer the request the host offered to allow
     * once; allowing needs an unlocked phone, and is left to the app when the notification hides
     * what it allows or allowing must be verified first.
     */
    fun showApprovalNotification(
        hostId: String,
        hostName: String,
        sessionId: String,
        sessionTitle: String,
        summary: String,
        allowOnce: HostAttention.AllowOnce?,
        details: Boolean = true,
        requireBiometricForAllow: Boolean = false,
        pushTag: String? = null,
    ) {
        if (!enabled || !hasPermission()) return
        ensureChannels()
        val notifId = notificationId(hostId, sessionId)
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            sessionIntent(context, hostId, sessionId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val showsDetails = details && showLockScreenDetails
        val waiting = KettuStrings.t("Waiting for your answer")
        val title = if (showsDetails) formatNotificationTitle(sessionTitle, hostName) else hostName
        val body = if (showsDetails) summary else waiting

        val builder = NotificationCompat.Builder(context, CHANNEL_ATTENTION)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setGroup(GROUP_ATTENTION)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setDeleteIntent(dismissedPendingIntent(GROUP_ATTENTION, notifId))
            .setContentIntent(contentPi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(CHANNEL_ATTENTION, hostName, waiting, contentPi))

        if (allowOnce != null) {
            if (showsDetails && !requireBiometricForAllow) {
                val allowPi = actionPendingIntent(
                    ACTION_ALLOW_ONCE, hostId, sessionId, allowOnce.requestId, allowOnce.optionId, notifId, 1,
                )
                builder.addAction(
                    NotificationCompat.Action.Builder(0, KettuStrings.t("Allow once"), allowPi)
                        .setAuthenticationRequired(true)
                        .build(),
                )
            }
            val denyPi = actionPendingIntent(ACTION_DENY, hostId, sessionId, allowOnce.requestId, null, notifId, 2)
            builder.addAction(0, KettuStrings.t("Deny"), denyPi)
        }

        if (allowOnce != null) {
            fluidCloud.recordPendingApproval(hostId, sessionId, allowOnce, requireBiometricForAllow)
        }
        if (!pushTag.isNullOrBlank()) {
            rememberPushTag(hostId, pushTag, notifId)
        }
        post(hostId, sessionId, HostAttention.Kind.PERMISSION, builder.build(), GROUP_ATTENTION)
    }

    /** An answer from a notification that did not get through: it opens the request and offers no answers. */
    fun showAnswerNotSent(hostId: String, sessionId: String, text: String) {
        if (!enabled || !hasPermission()) return
        ensureChannels()
        val notifId = notificationId(hostId, sessionId)
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            sessionIntent(context, hostId, sessionId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ATTENTION)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(KettuStrings.t("Your answer wasn't sent"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setGroup(GROUP_ATTENTION)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setDeleteIntent(dismissedPendingIntent(GROUP_ATTENTION, notifId))
            .setContentIntent(contentPi)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        post(hostId, sessionId, HostAttention.Kind.PERMISSION, notification, GROUP_ATTENTION)
    }

    /** A session's turn that finished or failed. */
    fun showSessionNotification(
        hostId: String,
        hostName: String,
        sessionId: String,
        title: String,
        body: String,
        kind: HostAttention.Kind,
        details: Boolean = true,
        pushTag: String? = null,
    ) {
        if (!enabled || !hasPermission()) return
        ensureChannels()
        val notifId = notificationId(hostId, sessionId)
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            sessionIntent(context, hostId, sessionId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showsDetails = details && showLockScreenDetails
        val activity = KettuStrings.t("Activity on your computer")
        val finalTitle = if (showsDetails) formatNotificationTitle(title, hostName) else hostName
        val finalBody = if (showsDetails) body else activity
        val notif = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(finalTitle)
            .setContentText(finalBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(finalBody))
            .setAutoCancel(true)
            .setGroup(GROUP_UPDATES)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setDeleteIntent(dismissedPendingIntent(GROUP_UPDATES, notifId))
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(CHANNEL_UPDATES, hostName, activity, pi))
            .build()
        if (!pushTag.isNullOrBlank()) {
            rememberPushTag(hostId, pushTag, notifId)
        }
        post(hostId, sessionId, kind, notif, GROUP_UPDATES)
    }

    /** Shows an encrypted FCM push alert that is not tied to a regular chat session (e.g. task, limit, update, discovery). */
    fun showPushGeneralNotification(
        appHostId: String,
        hostName: String,
        tag: String,
        title: String,
        body: String,
        notice: PushNotice,
        details: Boolean = true,
    ) {
        if (!enabled || !hasPermission()) return
        ensureChannels()
        val highPriority = notice.kind == PushNotice.Kind.DISCOVERY_REQUEST || notice.kind == PushNotice.Kind.TASK
        val channel = if (highPriority) CHANNEL_ATTENTION else CHANNEL_UPDATES
        val groupKey = if (highPriority) GROUP_ATTENTION else GROUP_UPDATES
        val notifId = "push:$appHostId:$tag".hashCode()
        val launchIntent = if (!notice.sessionId.isNullOrBlank()) {
            sessionIntent(context, appHostId, notice.sessionId!!)
        } else {
            overviewIntent(context)
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showsDetails = details && showLockScreenDetails
        val activity = KettuStrings.t("Activity on your computer")
        val finalTitle = if (showsDetails) formatNotificationTitle(title, hostName) else hostName
        val finalBody = if (showsDetails && body.isNotBlank()) body else activity
        val notif = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(finalTitle)
            .setContentText(finalBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(finalBody))
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setGroup(groupKey)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setDeleteIntent(dismissedPendingIntent(groupKey, notifId))
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(channel, hostName, activity, pi))
            .build()
        rememberPushTag(appHostId, tag, notifId)
        runCatching { NotificationManagerCompat.from(context).notify(notifId, notif) }
        syncGroupSummary(groupKey)
    }

    /** Cancels notifications matching an encrypted FCM `withdraw` event by host-scoped tag and optional session ID. */
    fun cancelPushTag(tag: String, hostId: String?, sessionId: String?) {
        val nm = NotificationManagerCompat.from(context)
        if (!hostId.isNullOrBlank() && !sessionId.isNullOrBlank()) {
            cancelForSession(hostId, sessionId)
        }
        if (!hostId.isNullOrBlank()) {
            val scopedKey = "$hostId:$tag"
            if (pushTagPrefs.contains(scopedKey)) {
                val recordedId = pushTagPrefs.getInt(scopedKey, 0)
                pushTagPrefs.edit().remove(scopedKey).apply()
                if (recordedId != 0) {
                    runCatching { nm.cancel(recordedId) }
                }
            }
            runCatching { nm.cancel("push:$hostId:$tag".hashCode()) }
        }
        syncAllGroupSummaries()
    }

    private fun rememberPushTag(hostId: String, tag: String, notifId: Int) {
        val scopedKey = "$hostId:$tag"
        val all = pushTagPrefs.all
        val editor = pushTagPrefs.edit()
        if (all.size >= 100) {
            all.keys.take(all.size - 80).forEach { editor.remove(it) }
        }
        editor.putInt(scopedKey, notifId).apply()
    }

    /**
     * Withdraws a session's notification once the session leaves the state it was shown for: its
     * requests answered, or its turn seen, elsewhere.
     */
    fun sessionChanged(hostId: String, summary: SessionSummary) {
        val notice = shown[key(hostId, summary.id)] ?: return
        val applies = when (notice.kind) {
            HostAttention.Kind.PERMISSION -> summary.permissionCount > 0
            HostAttention.Kind.TURN_ENDED -> summary.attention == SessionAttention.UNREAD
            HostAttention.Kind.ERROR -> summary.attention == SessionAttention.ERROR
        }
        if (applies) {
            notice.applied = true
        } else if (notice.applied) {
            cancelForSession(hostId, summary.id)
        }
    }

    /** 撤回指定会话已处理的通知。 */
    fun cancelForSession(hostId: String, sessionId: String) {
        shown.remove(key(hostId, sessionId))
        fluidCloud.clearPendingApproval(hostId, sessionId)
        fluidCloud.withdrawFromPush(hostId, sessionId)
        NotificationManagerCompat.from(context).cancel(notificationId(hostId, sessionId))
        syncAllGroupSummaries()
    }

    /** Posts a high-priority notification for a same-account discovery pairing request. */
    fun showDiscoveryRequestNotification(
        hostId: String,
        hostName: String,
        requestId: Int,
        deviceName: String,
    ) {
        if (!enabled || !hasPermission()) return
        ensureChannels()
        val notifId = discoveryNotificationId(hostId, requestId)
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            discoveryIntent(context, hostId, requestId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val genericTitle = hostName
        val genericBody = KettuStrings.t("A new device wants to connect")
        val title = if (showLockScreenDetails) {
            KettuStrings.tf("%@ wants to connect to %@", deviceName, hostName)
        } else {
            genericTitle
        }
        val body = if (showLockScreenDetails) {
            KettuStrings.t("Open Kettu to check the code and approve")
        } else {
            genericBody
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ATTENTION)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(CHANNEL_ATTENTION, genericTitle, genericBody, contentPi))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notifId, notif) }
    }

    /** Withdraws the notification for a resolved or expired discovery request. */
    fun cancelDiscoveryRequest(hostId: String, requestId: Int) {
        NotificationManagerCompat.from(context).cancel(discoveryNotificationId(hostId, requestId))
    }

    private fun discoveryNotificationId(hostId: String, requestId: Int): Int =
        "discovery:$hostId:$requestId".hashCode()

    /** Updates or cancels the legacy (API <= 35) ongoing waiting notification. */
    fun updateLiveWaiting(
        waitingCount: Int,
        latestHostId: String? = null,
        latestHostName: String? = null,
        latestSessionId: String? = null,
        latestSessionTitle: String? = null,
        latestSummary: String? = null,
        details: Boolean = true,
    ) {
        val nm = NotificationManagerCompat.from(context)
        if (!enabled || !liveUpdatesEnabled || waitingCount <= 0 || !hasPermission()) {
            waitingSince = 0L
            nm.cancel(LIVE_NOTIFICATION_ID)
            return
        }
        ensureChannels()
        // The timer counts from when requests started waiting, not from each update.
        if (waitingSince == 0L) waitingSince = System.currentTimeMillis()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (latestHostId != null) putExtra(EXTRA_HOST_ID, latestHostId)
            if (latestSessionId != null) putExtra(EXTRA_SESSION_ID, latestSessionId)
        }
        val pi = PendingIntent.getActivity(
            context,
            LIVE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (waitingCount == 1) {
            KettuStrings.t("1 request waiting")
        } else {
            KettuStrings.tf("%lld requests waiting", waitingCount)
        }
        val tapToAnswer = KettuStrings.t("Tap to answer in Kettu")
        val showsDetails = details && showLockScreenDetails
        val body = if (showsDetails && !latestSummary.isNullOrBlank()) {
            listOfNotNull(latestSessionTitle, latestHostName, latestSummary).joinToString(" · ")
        } else {
            tapToAnswer
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_LIVE)
            .setWhen(waitingSince)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(CHANNEL_LIVE, title, tapToAnswer, pi, since = waitingSince))
            .build()
        runCatching { nm.notify(LIVE_NOTIFICATION_ID, notif) }
    }

    private fun key(hostId: String, sessionId: String) = "$hostId:$sessionId"

    private fun notificationId(hostId: String, sessionId: String) = key(hostId, sessionId).hashCode()

    private fun post(
        hostId: String,
        sessionId: String,
        kind: HostAttention.Kind,
        notification: Notification,
        groupKey: String,
    ) {
        shown[key(hostId, sessionId)] = Shown(kind)
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(hostId, sessionId), notification) }
        syncGroupSummary(groupKey)
    }

    /** Reconciles both alert and update group summaries against currently active shade notifications. */
    fun syncAllGroupSummaries() {
        syncGroupSummary(GROUP_ATTENTION)
        syncGroupSummary(GROUP_UPDATES)
    }

    /**
     * Posts/updates an `InboxStyle` group summary when 2+ child notifications are active in [groupKey],
     * or cancels the summary cleanly when 0–1 remain so no orphan summary lingers in the shade.
     */
    fun syncGroupSummary(groupKey: String) {
        val summaryId = when (groupKey) {
            GROUP_ATTENTION -> SUMMARY_ATTENTION_ID
            GROUP_UPDATES -> SUMMARY_UPDATES_ID
            else -> return
        }
        val channelId = if (groupKey == GROUP_ATTENTION) CHANNEL_ATTENTION else CHANNEL_UPDATES
        val systemNm = context.getSystemService(NotificationManager::class.java) ?: return
        val activeChildren = runCatching {
            systemNm.activeNotifications.filter { sbn ->
                sbn.notification.group == groupKey &&
                    (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                    sbn.id != summaryId
            }.sortedByDescending { it.postTime }
        }.getOrDefault(emptyList())

        val items = activeChildren.map { sbn ->
            val extras = sbn.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            GroupSummaryItem(title = title, body = text)
        }
        val plan = buildGroupSummaryPlan(
            groupKey = groupKey,
            items = items,
            showDetails = showLockScreenDetails,
            zh = KettuStrings.isChinese(),
        )
        if (plan == null || !enabled || !hasPermission()) {
            runCatching { NotificationManagerCompat.from(context).cancel(summaryId) }
            return
        }
        val pi = PendingIntent.getActivity(
            context,
            summaryId,
            overviewIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle(plan.title)
            .setSummaryText(plan.summaryText)
        plan.inboxLines.forEach { inbox.addLine(it) }
        val summaryNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(plan.title)
            .setContentText(if (showLockScreenDetails) plan.summaryText else plan.redactedText)
            .setStyle(inbox)
            .setNumber(activeChildren.size)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(channelId, "Kettu", plan.redactedText, pi))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(summaryId, summaryNotification) }
    }

    private fun dismissedPendingIntent(groupKey: String, notifId: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_NOTIFICATION_DISMISSED
            putExtra(EXTRA_GROUP_KEY, groupKey)
        }
        return PendingIntent.getBroadcast(
            context,
            notifId * 31 + 7,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** What a secure Lock Screen shows in place of a notification: no session, request or reply. */
    private fun lockScreenVersion(
        channel: String,
        title: String,
        body: String,
        contentIntent: PendingIntent,
        since: Long? = null,
    ): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .apply { if (since != null) setWhen(since).setShowWhen(true).setUsesChronometer(true) }
            .build()

    private fun actionPendingIntent(
        action: String,
        hostId: String,
        sessionId: String,
        requestId: String,
        optionId: String?,
        notifId: Int,
        salt: Int,
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_HOST_ID, hostId)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_REQUEST_ID, requestId)
            if (optionId != null) putExtra(EXTRA_OPTION_ID, optionId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        return PendingIntent.getBroadcast(
            context,
            notifId * 31 + salt,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatNotificationTitle(title: String, hostName: String): String {
        val cleanTitle = title.trim()
        val cleanHost = hostName.trim()
        return when {
            cleanTitle.isEmpty() -> cleanHost
            cleanHost.isEmpty() || cleanTitle.equals(cleanHost, ignoreCase = true) -> cleanTitle
            else -> "$cleanTitle · $cleanHost"
        }
    }
}

/** 处理通知栏快捷操作广播，委托给全局应用桥接回调发送授权结果。 */
class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        private const val QUICK_ANSWER_ASYNC_TIMEOUT_MS = 7_500L

        @Volatile
        var onQuickAnswer: (
            (
                hostId: String,
                sessionId: String,
                requestId: String,
                optionId: String?,
                allow: Boolean,
                onDone: () -> Unit,
            ) -> Unit
        )? = null

        @Volatile
        var onCancelSession: ((hostId: String, sessionId: String) -> Unit)? = null

        @Volatile
        var onDismissIsland: (() -> Unit)? = null

        @Volatile
        var onQuickReply: ((hostId: String, sessionId: String, text: String, isRunning: Boolean) -> Unit)? = null

        @Volatile
        var onNotificationDismissed: ((groupKey: String) -> Unit)? = null

        @Volatile
        var onLiveUpdateDismissed: ((key: String?) -> Unit)? = null
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == KettuNotificationManager.ACTION_NOTIFICATION_DISMISSED) {
            val groupKey = intent.getStringExtra(KettuNotificationManager.EXTRA_GROUP_KEY) ?: return
            onNotificationDismissed?.invoke(groupKey)
            return
        }
        if (intent.action == LiveUpdatesController.ACTION_LIVE_UPDATE_DISMISSED) {
            onLiveUpdateDismissed?.invoke(intent.getStringExtra(LiveUpdatesController.EXTRA_DISMISSED_KEY))
            return
        }
        if (intent.action == KettuKeepAliveService.ACTION_STOP_BROADCAST) {
            KettuKeepAliveService.stop(context)
            runCatching { NotificationManagerCompat.from(context).cancel(KettuKeepAliveService.NOTIFICATION_ID) }
            return
        }
        if (intent.action == FluidCloudLiveUpdates.ACTION_DISMISS_ISLAND) {
            onDismissIsland?.invoke()
            runCatching { NotificationManagerCompat.from(context).cancel(FluidCloudLiveUpdates.LIVE_ISLAND_NOTIFICATION_ID) }
            return
        }
        if (intent.action == FluidCloudLiveUpdates.ACTION_CANCEL_SESSION) {
            val hostId = intent.getStringExtra(KettuNotificationManager.EXTRA_HOST_ID) ?: return
            val sessionId = intent.getStringExtra(KettuNotificationManager.EXTRA_SESSION_ID) ?: return
            onCancelSession?.invoke(hostId, sessionId)
            return
        }
        if (intent.action == FluidCloudLiveUpdates.ACTION_QUICK_REPLY) {
            val hostId = intent.getStringExtra(KettuNotificationManager.EXTRA_HOST_ID) ?: return
            val sessionId = intent.getStringExtra(KettuNotificationManager.EXTRA_SESSION_ID) ?: return
            val isRunning = intent.getBooleanExtra(FluidCloudLiveUpdates.EXTRA_IS_RUNNING, false)
            val replyText = android.app.RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(FluidCloudLiveUpdates.KEY_QUICK_REPLY_TEXT)
                ?.toString()
                ?.trim()
                .orEmpty()
            if (replyText.isNotEmpty()) {
                onQuickReply?.invoke(hostId, sessionId, replyText, isRunning)
            }
            return
        }
        val hostId = intent.getStringExtra(KettuNotificationManager.EXTRA_HOST_ID) ?: return
        val sessionId = intent.getStringExtra(KettuNotificationManager.EXTRA_SESSION_ID) ?: return
        val requestId = intent.getStringExtra(KettuNotificationManager.EXTRA_REQUEST_ID) ?: return
        val notifId = intent.getIntExtra(KettuNotificationManager.EXTRA_NOTIFICATION_ID, 0)
        val allow = intent.action == KettuNotificationManager.ACTION_ALLOW_ONCE
        // Android 12 and later unlock the phone before an allow is sent; earlier versions open the session.
        if (allow && Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true
        ) {
            context.startActivity(
                KettuNotificationManager.sessionIntent(context, hostId, sessionId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        NotificationManagerCompat.from(context).cancel(notifId)
        onNotificationDismissed?.invoke(KettuNotificationManager.GROUP_ATTENTION)
        val callback = onQuickAnswer ?: return
        val pending = goAsync()
        val finished = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        val finishOnce = Runnable {
            if (finished.compareAndSet(false, true)) {
                runCatching { pending.finish() }
            }
        }
        mainHandler.postDelayed(finishOnce, QUICK_ANSWER_ASYNC_TIMEOUT_MS)
        callback.invoke(
            hostId,
            sessionId,
            requestId,
            intent.getStringExtra(KettuNotificationManager.EXTRA_OPTION_ID),
            allow,
        ) {
            mainHandler.removeCallbacks(finishOnce)
            finishOnce.run()
        }
    }
}
