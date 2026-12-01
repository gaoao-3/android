package sh.kettu.android.system

import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.kit.core.KettuJson
import sh.kettu.kit.core.jsonObj
import sh.kettu.kit.push.HostAttention
import sh.kettu.kit.push.PushCrypto
import sh.kettu.kit.push.PushHosts
import sh.kettu.kit.push.PushNotice
import sh.kettu.kit.remote.Base64Url
import sh.kettu.kit.remote.CryptoPrimitives
import sh.kettu.kit.remote.KnownHost
import sh.kettu.kit.remote.NoiseKeyPair
import sh.kettu.kit.remote.Relay

class FcmPushProcessorTest {

    private val hostSeed = CryptoPrimitives.randomBytes(32)
    private val hostPub = CryptoPrimitives.ed25519PublicKey(hostSeed)
    private val relayHostId = Relay.hostId(hostPub)
    private val deviceKey = NoiseKeyPair.generate()
    private val knownHost = KnownHost(
        name = "Studio Mac",
        publicKey = NoiseKeyPair.generate().publicKey,
        signingKey = hostPub,
        platform = "linux",
    )
    private val pushHosts = PushHosts.fromKnownHosts(listOf(knownHost))

    private fun seal(obj: JsonObject, signerSeed: ByteArray = hostSeed, targetDevicePub: ByteArray = deviceKey.publicKey): String {
        val bytes = KettuJson.encodeToString(JsonObject.serializer(), obj).toByteArray(Charsets.UTF_8)
        return Base64Url.encode(PushCrypto.seal(bytes, targetDevicePub, signerSeed))
    }

    private val testNowMs = 1762560000000L

    private fun basePayload(kind: String, vararg extra: Pair<String, Any?>): JsonObject = jsonObj(
        "v" to 1,
        "host" to relayHostId,
        "hostName" to "Studio Mac",
        "at" to testNowMs,
        "tag" to "tag-session-1",
        "title" to "Fix build script",
        "body" to "Wants to run ./gradlew test",
        "kind" to kind,
        *extra,
    )

    @Test
    fun `decrypts and maps permission push with quick allow action to appHostId`() {
        val sealed = seal(
            basePayload(
                "permission",
                "sessionId" to "sess-42",
                "requestId" to "req-99",
                "actions" to jsonObj(
                    "allow" to jsonObj("optionId" to "allow_once", "label" to "Allow"),
                    "deny" to jsonObj("optionId" to "reject_once", "label" to "Deny"),
                ),
            ),
        )
        val processed = FcmPushProcessor.process(
            data = mapOf("sealed" to sealed),
            deviceKey = deviceKey,
            pushHosts = pushHosts,
            nowMs = testNowMs,
        )
        assertNotNull(processed)
        processed!!
        assertEquals(knownHost.id, processed.appHostId)
        assertEquals("permission", processed.kindName)
        val action = processed.action as FcmPushProcessor.Action.ShowApproval
        assertEquals(knownHost.id, action.appHostId)
        assertEquals("sess-42", action.sessionId)
        assertEquals("tag-session-1", action.tag)
        assertEquals("req-99", action.allowOnce?.requestId)
        assertEquals("allow_once", action.allowOnce?.optionId)
        assertTrue(action.details)
    }

    @Test
    fun `maps turn-ended, error, withdraw, task, and hidden-details pushes`() {
        val turnEnded = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("turn-ended", "sessionId" to "s-1"))),
            deviceKey,
            pushHosts,
            nowMs = testNowMs,
        )!!
        val turnAction = turnEnded.action as FcmPushProcessor.Action.ShowSessionAlert
        assertEquals(HostAttention.Kind.TURN_ENDED, turnAction.kind)
        assertEquals("s-1", turnAction.sessionId)

        val errPush = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("error", "sessionId" to "s-2"))),
            deviceKey,
            pushHosts,
            nowMs = testNowMs,
        )!!
        assertEquals(HostAttention.Kind.ERROR, (errPush.action as FcmPushProcessor.Action.ShowSessionAlert).kind)

        val withdraw = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("withdraw", "sessionId" to "s-1"))),
            deviceKey,
            pushHosts,
            nowMs = testNowMs,
        )!!
        val withdrawAction = withdraw.action as FcmPushProcessor.Action.Withdraw
        assertEquals("tag-session-1", withdrawAction.tag)
        assertEquals("s-1", withdrawAction.sessionId)

        val task = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("task-waiting", "taskId" to "t-1", "sessionId" to "s-9"))),
            deviceKey,
            pushHosts,
            nowMs = testNowMs,
        )!!
        val generalAction = task.action as FcmPushProcessor.Action.ShowGeneralAlert
        assertEquals(PushNotice.Kind.TASK, generalAction.notice.kind)
        assertEquals("s-9", generalAction.notice.sessionId)

        val redactedPayload = jsonObj(
            "v" to 1,
            "host" to relayHostId,
            "hostName" to "Studio Mac",
            "at" to testNowMs,
            "tag" to "tag-hidden",
            "kind" to "turn-ended",
            "sessionId" to "s-hidden",
        )
        val redacted = FcmPushProcessor.process(
            mapOf("sealed" to seal(redactedPayload)),
            deviceKey,
            pushHosts,
            nowMs = testNowMs,
        )!!
        assertFalse((redacted.action as FcmPushProcessor.Action.ShowSessionAlert).details)
    }

    @Test
    fun `rejects stale or future-dated replays and prefers locally paired host name`() {
        val spoofed = jsonObj(
            "v" to 1,
            "host" to relayHostId,
            "hostName" to "Spoofed Production Server",
            "at" to testNowMs,
            "tag" to "tag-spoof",
            "title" to "Done",
            "body" to "Finished",
            "kind" to "turn-ended",
            "sessionId" to "s-spoof",
        )
        val processed = FcmPushProcessor.process(
            mapOf("sealed" to seal(spoofed)),
            deviceKey,
            pushHosts,
            nowMs = testNowMs,
        )!!
        assertEquals("Studio Mac", (processed.action as FcmPushProcessor.Action.ShowSessionAlert).hostName)

        // > 24h old replay is rejected
        val stale = seal(basePayload("turn-ended", "sessionId" to "s-stale"))
        assertNull(
            FcmPushProcessor.process(
                mapOf("sealed" to stale),
                deviceKey,
                pushHosts,
                nowMs = testNowMs + FcmPushProcessor.MAX_PUSH_AGE_MS + 60_000L,
            ),
        )

        // > 15m in the future is rejected
        assertNull(
            FcmPushProcessor.process(
                mapOf("sealed" to stale),
                deviceKey,
                pushHosts,
                nowMs = testNowMs - FcmPushProcessor.MAX_FUTURE_SKEW_MS - 60_000L,
            ),
        )
    }

    @Test
    fun `rejects missing, forged, wrong-device, tampered, and unpaired payloads`() {
        val validSealed = seal(basePayload("turn-ended", "sessionId" to "s-1"))

        assertNull(FcmPushProcessor.process(emptyMap(), deviceKey, pushHosts, nowMs = testNowMs))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to ""), deviceKey, pushHosts, nowMs = testNowMs))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to validSealed), NoiseKeyPair.generate(), pushHosts, nowMs = testNowMs))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to validSealed), deviceKey, PushHosts(), nowMs = testNowMs))

        val forged = seal(basePayload("turn-ended", "sessionId" to "s-1"), signerSeed = CryptoPrimitives.randomBytes(32))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to forged), deviceKey, pushHosts, nowMs = testNowMs))

        val raw = Base64Url.decode(validSealed)!!
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        assertNull(FcmPushProcessor.process(mapOf("sealed" to Base64Url.encode(raw)), deviceKey, pushHosts, nowMs = testNowMs))
    }
}
