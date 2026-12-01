package sh.kettu.android.system

import sh.kettu.kit.push.HostAttention
import sh.kettu.kit.push.PushContent
import sh.kettu.kit.push.PushCrypto
import sh.kettu.kit.push.PushHosts
import sh.kettu.kit.push.PushNotice
import sh.kettu.kit.remote.NoiseKeyPair

/**
 * Pure JVM processor for incoming FCM data payloads.
 * Decrypts and Ed25519-verifies Kettu v1 sealed push envelopes and maps them to concrete
 * Android notification actions without requiring Android framework classes.
 */
object FcmPushProcessor {
    const val DATA_KEY_SEALED = "sealed"
    const val MAX_PUSH_AGE_MS = 24L * 60L * 60L * 1000L
    const val MAX_FUTURE_SKEW_MS = 15L * 60L * 1000L

    data class ProcessedPush(
        val content: PushContent,
        val appHostId: String,
        val kindName: String,
        val action: Action,
    )

    sealed class Action {
        data class ShowApproval(
            val appHostId: String,
            val hostName: String,
            val sessionId: String,
            val tag: String,
            val title: String,
            val body: String,
            val allowOnce: HostAttention.AllowOnce?,
            val details: Boolean,
        ) : Action()

        data class ShowSessionAlert(
            val appHostId: String,
            val hostName: String,
            val sessionId: String,
            val tag: String,
            val title: String,
            val body: String,
            val kind: HostAttention.Kind,
            val details: Boolean,
        ) : Action()

        data class ShowGeneralAlert(
            val appHostId: String,
            val hostName: String,
            val tag: String,
            val title: String,
            val body: String,
            val notice: PushNotice,
            val details: Boolean,
        ) : Action()

        data class Withdraw(
            val appHostId: String,
            val tag: String,
            val sessionId: String?,
        ) : Action()

        data class UpdateWaiting(
            val appHostId: String,
            val hostName: String,
            val count: Int,
            val sessionId: String?,
            val title: String?,
            val body: String?,
        ) : Action()

        data class SyncLive(
            val appHostId: String,
            val kindName: String,
        ) : Action()
    }

    /**
     * Decrypts, verifies, and translates an FCM data map.
     * Returns null when the envelope is missing, malformed, encrypted for another device,
     * from an unpaired host, fails Ed25519 signature verification, or is outside freshness bounds.
     */
    fun process(
        data: Map<String, String>,
        deviceKey: NoiseKeyPair,
        pushHosts: PushHosts,
        nowMs: Long = System.currentTimeMillis(),
    ): ProcessedPush? {
        val sealed = data[DATA_KEY_SEALED]?.trim()?.takeIf {
            it.isNotEmpty() && it.length <= PushCrypto.MAX_SEALED
        } ?: return null

        val content = pushHosts.opener(deviceKey).open(sealed) ?: return null
        if (content.atMs < nowMs - MAX_PUSH_AGE_MS || content.atMs > nowMs + MAX_FUTURE_SKEW_MS) {
            return null
        }
        val matchedHost = pushHosts.host(content.host)
        val appHostId = matchedHost?.appId ?: content.host
        // Prefer the locally paired host name over the self-reported payload hostName to prevent display spoofing.
        val hostName = matchedHost?.name?.takeIf { it.isNotBlank() }
            ?: content.hostName.ifBlank { content.host }
        val hasDetails = content.title != null && content.body != null
        val title = content.title?.takeIf { it.isNotBlank() } ?: hostName
        val body = content.body.orEmpty()

        val (kindName, action) = when (val kind = content.kind) {
            is PushContent.Kind.Permission -> {
                val reqId = kind.requestId
                val acts = kind.actions
                val allowOnce = if (reqId != null && acts != null) {
                    HostAttention.AllowOnce(
                        requestId = reqId,
                        optionId = acts.allow.optionId,
                    )
                } else {
                    null
                }
                "permission" to Action.ShowApproval(
                    appHostId = appHostId,
                    hostName = hostName,
                    sessionId = kind.sessionId,
                    tag = content.tag,
                    title = title,
                    body = body,
                    allowOnce = allowOnce,
                    details = hasDetails,
                )
            }
            is PushContent.Kind.TurnEnded -> "turn-ended" to Action.ShowSessionAlert(
                appHostId = appHostId,
                hostName = hostName,
                sessionId = kind.sessionId,
                tag = content.tag,
                title = title,
                body = body,
                kind = HostAttention.Kind.TURN_ENDED,
                details = hasDetails,
            )
            is PushContent.Kind.Error -> "error" to Action.ShowSessionAlert(
                appHostId = appHostId,
                hostName = hostName,
                sessionId = kind.sessionId,
                tag = content.tag,
                title = title,
                body = body,
                kind = HostAttention.Kind.ERROR,
                details = hasDetails,
            )
            is PushContent.Kind.RoutineEnded -> "routine-ended" to Action.ShowSessionAlert(
                appHostId = appHostId,
                hostName = hostName,
                sessionId = kind.sessionId,
                tag = content.tag,
                title = title,
                body = body,
                kind = HostAttention.Kind.TURN_ENDED,
                details = hasDetails,
            )
            is PushContent.Kind.RoutinePaused -> {
                val notice = PushNotice.from(content) ?: return null
                "routine-paused" to Action.ShowGeneralAlert(
                    appHostId = appHostId,
                    hostName = hostName,
                    tag = content.tag,
                    title = title,
                    body = body,
                    notice = notice,
                    details = hasDetails,
                )
            }
            is PushContent.Kind.Task -> {
                val notice = PushNotice.from(content) ?: return null
                "task" to Action.ShowGeneralAlert(
                    appHostId = appHostId,
                    hostName = hostName,
                    tag = content.tag,
                    title = title,
                    body = body,
                    notice = notice,
                    details = hasDetails,
                )
            }
            is PushContent.Kind.Limit -> {
                val notice = PushNotice.from(content)
                if (notice != null) {
                    "plan-limit" to Action.ShowGeneralAlert(
                        appHostId = appHostId,
                        hostName = hostName,
                        tag = content.tag,
                        title = title,
                        body = body,
                        notice = notice,
                        details = hasDetails,
                    )
                } else {
                    "limit" to Action.SyncLive(appHostId = appHostId, kindName = "limit")
                }
            }
            is PushContent.Kind.Update -> {
                val notice = PushNotice.from(content) ?: return null
                "update" to Action.ShowGeneralAlert(
                    appHostId = appHostId,
                    hostName = hostName,
                    tag = content.tag,
                    title = title,
                    body = body,
                    notice = notice,
                    details = hasDetails,
                )
            }
            is PushContent.Kind.DiscoveryRequest -> {
                val notice = PushNotice.from(content) ?: return null
                "discovery-request" to Action.ShowGeneralAlert(
                    appHostId = appHostId,
                    hostName = hostName,
                    tag = content.tag,
                    title = title,
                    body = body,
                    notice = notice,
                    details = hasDetails,
                )
            }
            is PushContent.Kind.Withdraw -> "withdraw" to Action.Withdraw(
                appHostId = appHostId,
                tag = content.tag,
                sessionId = kind.sessionId,
            )
            is PushContent.Kind.Waiting -> "waiting" to Action.UpdateWaiting(
                appHostId = appHostId,
                hostName = hostName,
                count = kind.count,
                sessionId = kind.sessionId,
                title = content.title,
                body = content.body,
            )
            is PushContent.Kind.Running -> "running" to Action.SyncLive(appHostId = appHostId, kindName = "running")
            PushContent.Kind.Activity -> "activity" to Action.SyncLive(appHostId = appHostId, kindName = "activity")
        }

        return ProcessedPush(
            content = content,
            appHostId = appHostId,
            kindName = kindName,
            action = action,
        )
    }
}
