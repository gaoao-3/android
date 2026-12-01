package sh.kettu.android.system

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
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
        const val CHANNEL_ATTENTION = "kettu_attention"
        const val CHANNEL_UPDATES = "kettu_updates"
        const val CHANNEL_LIVE = "kettu_live_updates"

        const val ACTION_ALLOW_ONCE = "sh.kettu.android.action.ALLOW_ONCE"
        const val ACTION_DENY = "sh.kettu.android.action.DENY"
        const val EXTRA_HOST_ID = "host_id"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_REQUEST_ID = "request_id"
        const val EXTRA_OPTION_ID = "option_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_OPEN_OVERVIEW = "open_overview"

        private const val LIVE_NOTIFICATION_ID = 90001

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
    }

    private class Shown(val kind: HostAttention.Kind, var applied: Boolean = false)

    private val prefs = context.getSharedPreferences("kettu_notify_prefs", Context.MODE_PRIVATE)
    private val pushTagPrefs = context.getSharedPreferences("kettu_push_tags", Context.MODE_PRIVATE)
    private val shown = ConcurrentHashMap<String, Shown>()
    private val fluidCloud = FluidCloudLiveUpdates(context)
    private var waitingSince = 0L

    /** Settings > Allow notifications, which every notification of Kettu's follows. */
    var enabled: Boolean
        get() = prefs.getBoolean("notificationsEnabled", true)
        set(value) {
            prefs.edit().putBoolean("notificationsEnabled", value).apply()
            if (!value) {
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
            if (!value) fluidCloud.cancel()
        }

    fun canPostPromotedNotifications(): Boolean = fluidCloud.canPostPromoted()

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

    /** 创建通知渠道（Android 8.0+；API 36+ 仅创建 Promoted Live Updates 渠道，低版本仅创建旧版低优通道）。 */
    fun ensureChannels() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val attention = NotificationChannel(
            CHANNEL_ATTENTION,
            KettuStrings.t("Needs your answer"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = KettuStrings.t("Permission approvals, questions, and plan reviews")
            enableVibration(true)
        }
        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            KettuStrings.t("Session updates"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = KettuStrings.t("Finished turns and errors")
        }
        val channels = mutableListOf(attention, updates)
        if (Build.VERSION.SDK_INT < 36) {
            channels += NotificationChannel(
                CHANNEL_LIVE,
                KettuStrings.t("Live updates"),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = KettuStrings.t("Ongoing requests waiting for your answer")
                setShowBadge(false)
            }
        }
        nm.createNotificationChannels(channels)
        if (Build.VERSION.SDK_INT >= 36) {
            fluidCloud.ensureChannel()
        }
        KettuKeepAliveService.ensureChannel(context)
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
            rememberPushTag(pushTag, notifId)
        }
        post(hostId, sessionId, HostAttention.Kind.PERMISSION, builder.build())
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
            .setContentIntent(contentPi)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        post(hostId, sessionId, HostAttention.Kind.PERMISSION, notification)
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
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(CHANNEL_UPDATES, hostName, activity, pi))
            .build()
        if (!pushTag.isNullOrBlank()) {
            rememberPushTag(pushTag, notifId)
        }
        post(hostId, sessionId, kind, notif)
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
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion(channel, hostName, activity, pi))
            .build()
        rememberPushTag(tag, notifId)
        runCatching { NotificationManagerCompat.from(context).notify(notifId, notif) }
    }

    /** Cancels notifications matching an encrypted FCM `withdraw` event by tag and optional session ID. */
    fun cancelPushTag(tag: String, hostId: String?, sessionId: String?) {
        val nm = NotificationManagerCompat.from(context)
        if (!hostId.isNullOrBlank() && !sessionId.isNullOrBlank()) {
            cancelForSession(hostId, sessionId)
        }
        if (pushTagPrefs.contains(tag)) {
            val recordedId = pushTagPrefs.getInt(tag, 0)
            pushTagPrefs.edit().remove(tag).apply()
            if (recordedId != 0) {
                runCatching { nm.cancel(recordedId) }
            }
        }
        if (!hostId.isNullOrBlank()) {
            runCatching { nm.cancel("push:$hostId:$tag".hashCode()) }
        }
    }

    private fun rememberPushTag(tag: String, notifId: Int) {
        val all = pushTagPrefs.all
        val editor = pushTagPrefs.edit()
        if (all.size >= 100) {
            all.keys.take(all.size - 80).forEach { editor.remove(it) }
        }
        editor.putInt(tag, notifId).apply()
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
    }

    /** 更新或结束常驻 Live Updates 通知（对应 iOS 灵动岛等待授权状态）。 */
    fun updateLiveWaiting(
        waitingCount: Int,
        latestHostId: String? = null,
        latestHostName: String? = null,
        latestSessionId: String? = null,
        latestSessionTitle: String? = null,
        latestSummary: String? = null,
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
        val body = if (showLockScreenDetails && !latestSummary.isNullOrBlank()) {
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

    private fun post(hostId: String, sessionId: String, kind: HostAttention.Kind, notification: Notification) {
        shown[key(hostId, sessionId)] = Shown(kind)
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(hostId, sessionId), notification) }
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
    }

    override fun onReceive(context: Context, intent: Intent) {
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
