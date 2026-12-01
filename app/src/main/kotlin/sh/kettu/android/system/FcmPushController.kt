package sh.kettu.android.system

import android.content.Context
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import sh.kettu.android.BuildConfig
import sh.kettu.android.app.HostModel
import sh.kettu.android.app.KettuStrings
import sh.kettu.kit.core.HostRpcException
import sh.kettu.kit.push.NotificationsUpdate
import sh.kettu.kit.push.PushException
import sh.kettu.kit.push.PushHosts
import sh.kettu.kit.push.PushTarget
import sh.kettu.kit.remote.Base64Url
import sh.kettu.kit.remote.DeviceKeyStore
import sh.kettu.kit.remote.KnownHost
import sh.kettu.kit.remote.KnownHostStore
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Runtime availability state for Firebase Cloud Messaging in this build and device. */
enum class FcmAvailability {
    /** Built without `app/google-services.json` (OSS/CI default). */
    NOT_CONFIGURED,
    /** Firebase config was present, but `FirebaseApp` or Play Services could not initialize. */
    UNAVAILABLE,
    /** Waiting for Firebase to return the current registration token. */
    FETCHING_TOKEN,
    /** Valid FCM registration token is available. */
    READY,
    /** Token fetch failed (network offline or Play Services error). */
    ERROR,
}

/** Per-computer FCM registration & Ed25519 key cache diagnostic status. */
data class HostPushSyncStatus(
    val hostId: String,
    val hostName: String,
    val state: State,
    val hasSigningKey: Boolean = false,
    val detail: String? = null,
) {
    enum class State {
        REGISTERED,
        DISABLED,
        HOST_UNSUPPORTED,
        OFFLINE,
        ERROR,
        PENDING,
    }
}

/** Snapshot of device-level and per-host FCM push state for Settings diagnostics. */
data class FcmPushState(
    val availability: FcmAvailability = if (BuildConfig.FCM_CONFIGURED) {
        FcmAvailability.FETCHING_TOKEN
    } else {
        FcmAvailability.NOT_CONFIGURED
    },
    val token: String? = null,
    val tokenUpdatedAtMs: Long? = null,
    val lastPushAtMs: Long? = null,
    val lastPushKind: String? = null,
    val lastError: String? = null,
    val devicePublicKeyB64: String? = null,
    val cachedPushHostCount: Int = 0,
    val cachedPushHostIds: Set<String> = emptySet(),
    val hostStatuses: Map<String, HostPushSyncStatus> = emptyMap(),
)

/**
 * Coordinates Android FCM push lifecycle:
 * - Safely checks optional `google-services.json` presence and Firebase initialization
 * - Persists `push_hosts.json` (paired hosts' Ed25519 signing keys) for cold-start decryption
 * - Syncs FCM registration tokens to online hosts via `notifications.set` (with graceful
 *   fallback to `notifications.get` on hosts that do not yet recognize `target.fcm`)
 * - Decrypts and verifies incoming E2E sealed FCM data payloads and dispatches notifications
 */
class FcmPushController(
    private val context: Context,
    private val deviceKeyStore: DeviceKeyStore,
    private val knownHostStore: KnownHostStore,
    private val notifications: KettuNotificationManager,
    private val lock: AppLockController,
    private val crashReports: CrashReports,
    private val hostLookup: (appHostId: String) -> HostModel?,
    private val allHostsProvider: () -> List<HostModel>,
    private val currentAccountIdProvider: () -> String? = { null },
    private val onSyncLiveRequested: () -> Unit,
) {
    companion object {
        private const val PREFS_NAME = "kettu_fcm_prefs"
        private const val KEY_TOKEN = "fcm_token"
        private const val KEY_TOKEN_UPDATED_AT = "fcm_token_updated_at"
        private const val KEY_LAST_PUSH_AT = "last_push_at"
        private const val KEY_LAST_PUSH_KIND = "last_push_kind"
        private const val PUSH_HOSTS_FILENAME = "push_hosts.json"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val pushHostsFile = File(context.filesDir, PUSH_HOSTS_FILENAME)
    private val pushHostsWriteLock = Any()
    private val syncingHosts = ConcurrentHashMap.newKeySet<String>()

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<FcmPushState> = _state.asStateFlow()

    private fun loadInitialState(): FcmPushState {
        val savedToken = prefs.getString(KEY_TOKEN, null)?.takeIf { PushTarget.isValidFcmToken(it) }
        val updatedAt = prefs.getLong(KEY_TOKEN_UPDATED_AT, 0L).takeIf { it > 0L }
        val lastPushAt = prefs.getLong(KEY_LAST_PUSH_AT, 0L).takeIf { it > 0L }
        val lastPushKind = prefs.getString(KEY_LAST_PUSH_KIND, null)
        val initialAvailability = when {
            !BuildConfig.FCM_CONFIGURED -> FcmAvailability.NOT_CONFIGURED
            savedToken != null -> FcmAvailability.READY
            else -> FcmAvailability.FETCHING_TOKEN
        }
        return FcmPushState(
            availability = initialAvailability,
            token = savedToken,
            tokenUpdatedAtMs = updatedAt,
            lastPushAtMs = lastPushAt,
            lastPushKind = lastPushKind,
        )
    }

    /** Initializes device push key diagnostics, persists `push_hosts.json`, and fetches FCM token if configured. */
    fun initialize() {
        scope.launch {
            val devicePub = runCatching { Base64Url.encode(deviceKeyStore.key().publicKey) }.getOrNull()
            _state.update { it.copy(devicePublicKeyB64 = devicePub) }
            persistPushHosts(knownHostStore.hosts)
            if (!BuildConfig.FCM_CONFIGURED) {
                _state.update { it.copy(availability = FcmAvailability.NOT_CONFIGURED, lastError = null) }
                return@launch
            }
            if (!isFirebaseInitialized()) {
                _state.update {
                    it.copy(
                        availability = FcmAvailability.UNAVAILABLE,
                        lastError = "FirebaseApp not initialized",
                    )
                }
                crashReports.log("fcm", "firebase_not_initialized")
                return@launch
            }
            fetchCurrentToken(syncHostsAfter = true)
        }
    }

    /** Atomically writes all paired hosts that have an Ed25519 `signingKey` to `push_hosts.json`. */
    fun syncPushHosts(knownHosts: List<KnownHost>) {
        scope.launch {
            persistPushHosts(knownHosts)
        }
    }

    private fun persistPushHosts(knownHosts: List<KnownHost>) {
        val currentAccountId = currentAccountIdProvider()
        val pushHosts = PushHosts.fromKnownHosts(knownHosts, currentAccountId)
        synchronized(pushHostsWriteLock) {
            runCatching { pushHosts.saveTo(pushHostsFile) }
                .onFailure { crashReports.log("fcm", "push_hosts_save_failed: ${it.message}") }
        }
        val visibleIds = knownHosts
            .filter { host ->
                !host.wasRemoved && (currentAccountId == null || host.accountId == null || host.accountId == currentAccountId)
            }
            .mapTo(HashSet()) { it.id }
        val cachedIds = pushHosts.hosts.mapTo(HashSet()) { it.appId }
        _state.update { cur ->
            val refreshedStatuses = LinkedHashMap<String, HostPushSyncStatus>()
            cur.hostStatuses.forEach { (hostId, status) ->
                if (hostId in visibleIds) {
                    refreshedStatuses[hostId] = status.copy(hasSigningKey = hostId in cachedIds)
                }
            }
            cur.copy(
                cachedPushHostCount = pushHosts.hosts.size,
                cachedPushHostIds = cachedIds,
                hostStatuses = refreshedStatuses,
            )
        }
    }

    /**
     * Best-effort clears this device's FCM target on an online host before stopping its channel
     * (used when switching accounts or removing a host so stale pushes stop promptly).
     */
    fun clearTargetAndStop(host: HostModel) {
        val remote = host.remote
        if (remote == null || !host.isOnline) {
            host.stop()
            return
        }
        scope.launch {
            runCatching {
                withTimeoutOrNull(2_000L) {
                    remote.setNotifications(NotificationsUpdate(target = NotificationsUpdate.Target.Clear))
                }
            }
            host.stop()
        }
    }

    /** Called by [KettuFirebaseMessagingService.onNewToken] when Firebase rotates the registration token. */
    fun onNewToken(token: String) {
        if (!PushTarget.isValidFcmToken(token)) return
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putLong(KEY_TOKEN_UPDATED_AT, now)
            .apply()
        _state.update {
            it.copy(
                availability = FcmAvailability.READY,
                token = token,
                tokenUpdatedAtMs = now,
                lastError = null,
            )
        }
        crashReports.log("fcm", "token_updated len=${token.length}")
        syncAllHosts()
    }

    /** Retries initial FCM token fetch once network connectivity recovers after a transient failure. */
    fun onNetworkAvailable() {
        val cur = _state.value
        if (!BuildConfig.FCM_CONFIGURED) return
        if (cur.token != null && cur.availability == FcmAvailability.READY) return
        if (cur.availability == FcmAvailability.FETCHING_TOKEN) return
        scope.launch {
            if (isFirebaseInitialized()) {
                fetchCurrentToken(syncHostsAfter = true)
            }
        }
    }

    /** Manually refreshes the FCM token (when Firebase is configured) and re-syncs all online hosts. */
    fun refreshAndSync() {
        scope.launch {
            persistPushHosts(knownHostStore.hosts)
            if (!BuildConfig.FCM_CONFIGURED) {
                syncAllHosts()
                return@launch
            }
            if (!isFirebaseInitialized()) {
                _state.update { it.copy(availability = FcmAvailability.UNAVAILABLE) }
                return@launch
            }
            fetchCurrentToken(syncHostsAfter = true)
        }
    }

    private fun fetchCurrentToken(syncHostsAfter: Boolean) {
        _state.update { cur ->
            cur.copy(
                availability = if (cur.token != null) FcmAvailability.READY else FcmAvailability.FETCHING_TOKEN,
                lastError = null,
            )
        }
        runCatching {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result
                    if (PushTarget.isValidFcmToken(token)) {
                        val changed = token != _state.value.token
                        val now = System.currentTimeMillis()
                        prefs.edit()
                            .putString(KEY_TOKEN, token)
                            .putLong(KEY_TOKEN_UPDATED_AT, now)
                            .apply()
                        _state.update {
                            it.copy(
                                availability = FcmAvailability.READY,
                                token = token,
                                tokenUpdatedAtMs = now,
                                lastError = null,
                            )
                        }
                        if (changed || syncHostsAfter) {
                            syncAllHosts()
                        }
                    } else {
                        _state.update {
                            it.copy(
                                availability = FcmAvailability.ERROR,
                                lastError = "Invalid FCM token returned",
                            )
                        }
                    }
                } else {
                    val rawErr = task.exception?.message ?: "FCM token fetch failed"
                    val friendlyErr = formatTokenError(rawErr)
                    _state.update { cur ->
                        cur.copy(
                            availability = if (cur.token != null) FcmAvailability.READY else FcmAvailability.ERROR,
                            lastError = friendlyErr,
                        )
                    }
                    crashReports.log("fcm", "token_fetch_failed: $rawErr")
                }
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    availability = FcmAvailability.UNAVAILABLE,
                    lastError = err.message ?: "FirebaseMessaging unavailable",
                )
            }
            crashReports.log("fcm", "messaging_instance_failed: ${err.message}")
        }
    }

    /** Called when a host connects online so we cache its Ed25519 signing key and register FCM if available. */
    fun onHostOnline(host: HostModel) {
        scope.launch {
            syncSingleHost(host)
        }
    }

    /** Re-syncs FCM registration and Ed25519 signing key cache across all currently loaded hosts. */
    fun syncAllHosts() {
        scope.launch {
            val hosts = allHostsProvider()
            for (host in hosts) {
                syncSingleHost(host)
            }
        }
    }

    private suspend fun syncSingleHost(host: HostModel) {
        val remote = host.remote ?: return
        val hostName = host.state.value.name
        val hasSigningKey = host.currentKnownHost.signingKey != null || host.id in _state.value.cachedPushHostIds
        if (!host.isOnline) {
            recordHostStatus(
                HostPushSyncStatus(
                    hostId = host.id,
                    hostName = hostName,
                    state = HostPushSyncStatus.State.OFFLINE,
                    hasSigningKey = hasSigningKey,
                ),
            )
            return
        }
        if (!syncingHosts.add(host.id)) return
        try {
            val token = _state.value.token

            if (!notifications.enabled) {
                runCatching {
                    val cleared = remote.setNotifications(
                        NotificationsUpdate(target = NotificationsUpdate.Target.Clear),
                    )
                    host.rememberNotificationChoices(cleared.choices)
                    persistPushHosts(knownHostStore.hosts)
                }.onFailure { err ->
                    crashReports.log("fcm", "clear_target_failed host=${host.id.take(8)}: ${err.message}")
                }
                recordHostStatus(
                    HostPushSyncStatus(
                        hostId = host.id,
                        hostName = hostName,
                        state = HostPushSyncStatus.State.DISABLED,
                        hasSigningKey = hasSigningKey || host.currentKnownHost.signingKey != null,
                    ),
                )
                return
            }

            if (token != null) {
                recordHostStatus(
                    HostPushSyncStatus(
                        hostId = host.id,
                        hostName = hostName,
                        state = HostPushSyncStatus.State.PENDING,
                        hasSigningKey = hasSigningKey,
                    ),
                )
                try {
                    val updated = remote.setNotifications(
                        NotificationsUpdate(target = NotificationsUpdate.Target.Set(PushTarget.fcm(token))),
                    )
                    host.rememberNotificationChoices(updated.choices)
                    persistPushHosts(knownHostStore.hosts)
                    recordHostStatus(
                        HostPushSyncStatus(
                            hostId = host.id,
                            hostName = hostName,
                            state = if (updated.hasFcmTarget || updated.hasTarget) {
                                HostPushSyncStatus.State.REGISTERED
                            } else {
                                HostPushSyncStatus.State.HOST_UNSUPPORTED
                            },
                            hasSigningKey = true,
                        ),
                    )
                    crashReports.log("fcm", "registered host=${host.id.take(8)} fcm=${updated.hasFcmTarget}")
                    return
                } catch (e: PushException) {
                    if (e.reason == PushException.Reason.UNSUPPORTED) {
                        recordHostStatus(
                            HostPushSyncStatus(
                                hostId = host.id,
                                hostName = hostName,
                                state = HostPushSyncStatus.State.HOST_UNSUPPORTED,
                                hasSigningKey = hasSigningKey,
                                detail = "Host does not support push notifications",
                            ),
                        )
                        return
                    }
                    crashReports.log("fcm", "register_push_exception host=${host.id.take(8)} reason=${e.reason}")
                } catch (e: HostRpcException) {
                    // Current upstream Desktop hosts only parse `target.apns` and reject `target.fcm`
                    // with `invalid_params` or `unavailable`. Fall through to read-only `notifications.get`
                    // so we still obtain & cache the host's Ed25519 signing key for E2E push verification.
                    crashReports.log("fcm", "register_rpc_rejected host=${host.id.take(8)} code=${e.code}")
                    val keySynced = fetchSigningKeyOnly(host)
                    val unsupported = e.code == "invalid_params" || e.code == "unavailable" || e.code == "method_not_found"
                    recordHostStatus(
                        HostPushSyncStatus(
                            hostId = host.id,
                            hostName = hostName,
                            state = if (unsupported) {
                                HostPushSyncStatus.State.HOST_UNSUPPORTED
                            } else {
                                HostPushSyncStatus.State.ERROR
                            },
                            hasSigningKey = keySynced || hasSigningKey,
                            detail = e.code,
                        ),
                    )
                    return
                } catch (e: Throwable) {
                    crashReports.log("fcm", "register_failed host=${host.id.take(8)}: ${e.message}")
                    recordHostStatus(
                        HostPushSyncStatus(
                            hostId = host.id,
                            hostName = hostName,
                            state = HostPushSyncStatus.State.ERROR,
                            hasSigningKey = hasSigningKey,
                            detail = e.message,
                        ),
                    )
                    return
                }
            }

            // Even when FCM isn't configured yet, opportunistically cache the host's Ed25519 signing key once.
            val keySynced = if (!hasSigningKey) fetchSigningKeyOnly(host) else true
            recordHostStatus(
                HostPushSyncStatus(
                    hostId = host.id,
                    hostName = hostName,
                    state = if (token == null) {
                        HostPushSyncStatus.State.PENDING
                    } else {
                        HostPushSyncStatus.State.OFFLINE
                    },
                    hasSigningKey = keySynced || hasSigningKey,
                ),
            )
        } finally {
            syncingHosts.remove(host.id)
        }
    }

    private suspend fun fetchSigningKeyOnly(host: HostModel): Boolean {
        val remote = host.remote ?: return false
        return runCatching {
            val loaded = remote.notifications()
            host.rememberNotificationChoices(loaded.choices)
            persistPushHosts(knownHostStore.hosts)
            true
        }.getOrDefault(false)
    }

    private fun recordHostStatus(status: HostPushSyncStatus) {
        _state.update { cur ->
            val next = LinkedHashMap(cur.hostStatuses)
            next[status.hostId] = status
            cur.copy(hostStatuses = next)
        }
    }

    /**
     * Decrypts, Ed25519-verifies, and dispatches an incoming FCM data payload.
     * Safe to invoke from [KettuFirebaseMessagingService.onMessageReceived] on a cold-started process.
     */
    fun handleIncomingDataMessage(data: Map<String, String>): Boolean {
        val deviceKey = runCatching { deviceKeyStore.key() }.getOrNull() ?: run {
            crashReports.log("fcm", "drop_no_device_key")
            return false
        }
        // Build directly from the live KnownHostStore filtered by the active account so removals
        // and account switches take effect immediately without depending on stale push_hosts.json.
        val pushHosts = PushHosts.fromKnownHosts(knownHostStore.hosts, currentAccountIdProvider())
        if (pushHosts.hosts.isEmpty()) {
            crashReports.log("fcm", "drop_no_cached_hosts")
            return false
        }

        val processed = FcmPushProcessor.process(
            data = data,
            deviceKey = deviceKey,
            pushHosts = pushHosts,
            nowMs = System.currentTimeMillis(),
        ) ?: run {
            crashReports.log("fcm", "drop_unverified_payload")
            return false
        }

        val now = System.currentTimeMillis()
        prefs.edit()
            .putLong(KEY_LAST_PUSH_AT, now)
            .putString(KEY_LAST_PUSH_KIND, processed.kindName)
            .apply()
        _state.update {
            it.copy(
                lastPushAtMs = now,
                lastPushKind = processed.kindName,
            )
        }
        crashReports.log("fcm", "received kind=${processed.kindName} host=${processed.appHostId.take(8)}")

        when (val action = processed.action) {
            is FcmPushProcessor.Action.Withdraw -> {
                notifications.cancelPushTag(
                    tag = action.tag,
                    hostId = action.appHostId,
                    sessionId = action.sessionId,
                )
                notifications.withdrawFluidCloudFromPush(
                    hostId = action.appHostId,
                    sessionId = action.sessionId,
                )
            }
            is FcmPushProcessor.Action.ShowApproval -> {
                if (!shouldShowAlertForSession(action.appHostId, action.sessionId)) return true
                val requireBio = lock.confirmApprovals.value
                notifications.showApprovalNotification(
                    hostId = action.appHostId,
                    hostName = action.hostName,
                    sessionId = action.sessionId,
                    sessionTitle = action.title,
                    summary = action.body,
                    allowOnce = action.allowOnce,
                    details = action.details,
                    requireBiometricForAllow = requireBio,
                    pushTag = action.tag,
                )
                notifications.showFluidCloudFromPush(
                    kind = FluidCloudReducer.Kind.WAITING,
                    hostId = action.appHostId,
                    hostName = action.hostName,
                    sessionId = action.sessionId,
                    title = action.title,
                    body = action.body,
                    waitingCount = 1,
                    allowOnce = action.allowOnce,
                    requireBiometricForAllow = requireBio,
                    details = action.details,
                )
            }
            is FcmPushProcessor.Action.ShowSessionAlert -> {
                if (!shouldShowAlertForSession(action.appHostId, action.sessionId)) return true
                notifications.showSessionNotification(
                    hostId = action.appHostId,
                    hostName = action.hostName,
                    sessionId = action.sessionId,
                    title = action.title,
                    body = action.body,
                    kind = action.kind,
                    details = action.details,
                    pushTag = action.tag,
                )
                notifications.showFluidCloudFromPush(
                    kind = if (action.kind == sh.kettu.kit.push.HostAttention.Kind.ERROR) {
                        FluidCloudReducer.Kind.ERROR
                    } else {
                        FluidCloudReducer.Kind.DONE
                    },
                    hostId = action.appHostId,
                    hostName = action.hostName,
                    sessionId = action.sessionId,
                    title = action.title,
                    body = action.body,
                    details = action.details,
                )
            }
            is FcmPushProcessor.Action.ShowGeneralAlert -> {
                if (!notifications.enabled || !notifications.hasPermission()) return true
                val sessionId = action.notice.sessionId
                if (sessionId != null && isSessionVisibleInForeground(action.appHostId, sessionId)) {
                    return true
                }
                notifications.showPushGeneralNotification(
                    appHostId = action.appHostId,
                    hostName = action.hostName,
                    tag = action.tag,
                    title = action.title,
                    body = action.body,
                    notice = action.notice,
                    details = action.details,
                )
            }
            is FcmPushProcessor.Action.UpdateWaiting -> {
                if (Build.VERSION.SDK_INT < 36) {
                    notifications.updateLiveWaiting(
                        waitingCount = action.count,
                        latestHostId = action.appHostId,
                        latestHostName = action.hostName,
                        latestSessionId = action.sessionId,
                        latestSessionTitle = action.title,
                        latestSummary = action.body,
                    )
                } else {
                    if (action.count > 0) {
                        notifications.showFluidCloudFromPush(
                            kind = FluidCloudReducer.Kind.WAITING,
                            hostId = action.appHostId,
                            hostName = action.hostName,
                            sessionId = action.sessionId,
                            title = action.title?.takeIf { it.isNotBlank() } ?: action.hostName,
                            body = action.body.orEmpty(),
                            waitingCount = action.count,
                        )
                    } else {
                        notifications.withdrawFluidCloudFromPush(action.appHostId, action.sessionId)
                    }
                    onSyncLiveRequested()
                }
            }
            is FcmPushProcessor.Action.SyncLive -> {
                onSyncLiveRequested()
            }
        }
        return true
    }

    private fun shouldShowAlertForSession(appHostId: String, sessionId: String): Boolean {
        if (!notifications.enabled || !notifications.hasPermission()) return false
        return !isSessionVisibleInForeground(appHostId, sessionId)
    }

    private fun isSessionVisibleInForeground(appHostId: String, sessionId: String): Boolean {
        val inFront = runCatching {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }.getOrDefault(false)
        if (!inFront) return false
        return hostLookup(appHostId)?.isShowing(sessionId) == true
    }

    private fun formatTokenError(raw: String): String {
        val isZh = KettuStrings.isChinese()
        return when {
            raw.contains("SERVICE_NOT_AVAILABLE", ignoreCase = true) -> if (isZh) {
                "无法连接 Google FCM 服务（请检查网络/代理或 Play 服务）"
            } else {
                "Cannot reach Google FCM (check network, proxy, or Play services)"
            }
            raw.contains("MISSING_INSTANCEID_SERVICE", ignoreCase = true) -> if (isZh) {
                "缺少 Google Play 服务，无法注册 FCM"
            } else {
                "Google Play services unavailable for FCM"
            }
            else -> raw.substringAfterLast(": ").ifBlank { raw }
        }
    }

    private fun isFirebaseInitialized(): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
}
