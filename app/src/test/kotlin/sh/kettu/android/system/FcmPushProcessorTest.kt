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

    private fun basePayload(kind: String, vararg extra: Pair<String, Any?>): JsonObject = jsonObj(
        "v" to 1,
        "host" to relayHostId,
        "hostName" to "Studio Mac",
        "at" to 1762560000000L,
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
        )!!
        val turnAction = turnEnded.action as FcmPushProcessor.Action.ShowSessionAlert
        assertEquals(HostAttention.Kind.TURN_ENDED, turnAction.kind)
        assertEquals("s-1", turnAction.sessionId)

        val errPush = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("error", "sessionId" to "s-2"))),
            deviceKey,
            pushHosts,
        )!!
        assertEquals(HostAttention.Kind.ERROR, (errPush.action as FcmPushProcessor.Action.ShowSessionAlert).kind)

        val withdraw = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("withdraw", "sessionId" to "s-1"))),
            deviceKey,
            pushHosts,
        )!!
        val withdrawAction = withdraw.action as FcmPushProcessor.Action.Withdraw
        assertEquals("tag-session-1", withdrawAction.tag)
        assertEquals("s-1", withdrawAction.sessionId)

        val task = FcmPushProcessor.process(
            mapOf("sealed" to seal(basePayload("task-waiting", "taskId" to "t-1", "sessionId" to "s-9"))),
            deviceKey,
            pushHosts,
        )!!
        val generalAction = task.action as FcmPushProcessor.Action.ShowGeneralAlert
        assertEquals(PushNotice.Kind.TASK, generalAction.notice.kind)
        assertEquals("s-9", generalAction.notice.sessionId)

        val redactedPayload = jsonObj(
            "v" to 1,
            "host" to relayHostId,
            "hostName" to "Studio Mac",
            "at" to 1762560000000L,
            "tag" to "tag-hidden",
            "kind" to "turn-ended",
            "sessionId" to "s-hidden",
        )
        val redacted = FcmPushProcessor.process(
            mapOf("sealed" to seal(redactedPayload)),
            deviceKey,
            pushHosts,
        )!!
        assertFalse((redacted.action as FcmPushProcessor.Action.ShowSessionAlert).details)
    }

    @Test
    fun `rejects missing, forged, wrong-device, tampered, and unpaired payloads`() {
        val validSealed = seal(basePayload("turn-ended", "sessionId" to "s-1"))

        assertNull(FcmPushProcessor.process(emptyMap(), deviceKey, pushHosts))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to ""), deviceKey, pushHosts))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to validSealed), NoiseKeyPair.generate(), pushHosts))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to validSealed), deviceKey, PushHosts()))

        val forged = seal(basePayload("turn-ended", "sessionId" to "s-1"), signerSeed = CryptoPrimitives.randomBytes(32))
        assertNull(FcmPushProcessor.process(mapOf("sealed" to forged), deviceKey, pushHosts))

        val raw = Base64Url.decode(validSealed)!!
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        assertNull(FcmPushProcessor.process(mapOf("sealed" to Base64Url.encode(raw)), deviceKey, pushHosts))
    }
}
