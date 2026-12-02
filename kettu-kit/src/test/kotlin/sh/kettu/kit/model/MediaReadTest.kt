package sh.kettu.kit.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import sh.kettu.kit.core.HostRpcException
import java.util.Base64

class MediaReadTest {

    private fun mediaObj(size: Int) = buildJsonObject {
        put("name", "screen_smart_scheduler_todo.png")
        put("kind", "image")
        put("mimeType", "image/png")
        put("size", size)
        put("width", 1280)
        put("height", 2856)
    }

    @Test
    fun `decodes RemoteChannel stream-filled $bytes object`() {
        val raw = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0xFF.toByte(), 0xFE.toByte())
        val payload = buildJsonObject {
            put("kind", "granted")
            put("media", mediaObj(raw.size))
            put("offset", 0)
            put("length", raw.size)
            put(
                "bytes",
                buildJsonObject {
                    put("\$bytes", Base64.getUrlEncoder().withoutPadding().encodeToString(raw))
                    put("size", raw.size)
                },
            )
        }

        val parsed = MediaRead.fromJson(payload)
        val granted = assertInstanceOf(MediaRead.Granted::class.java, parsed)
        assertArrayEquals(raw, granted.bytes)
        assertEquals("screen_smart_scheduler_todo.png", granted.media.name)
        assertEquals(MediaKind.IMAGE, granted.media.kind)
        assertEquals("image/png", granted.media.mimeType)
        assertEquals(raw.size, granted.length)
    }

    @Test
    fun `decodes standard Base64 string bytes`() {
        val raw = "fake-png-bytes".toByteArray()
        val payload = buildJsonObject {
            put("kind", "granted")
            put("media", mediaObj(raw.size))
            put("offset", 0)
            put("length", raw.size)
            put("bytes", Base64.getEncoder().encodeToString(raw))
        }

        val parsed = MediaRead.fromJson(payload)
        val granted = assertInstanceOf(MediaRead.Granted::class.java, parsed)
        assertArrayEquals(raw, granted.bytes)
    }

    @Test
    fun `decodes Node Buffer JSON bytes`() {
        val raw = byteArrayOf(1, 2, 3, 127, -1)
        val payload = buildJsonObject {
            put("kind", "granted")
            put("media", mediaObj(raw.size))
            put(
                "bytes",
                buildJsonObject {
                    put("type", "Buffer")
                    put("data", JsonArray(raw.map { JsonPrimitive(it.toInt() and 0xFF) }))
                },
            )
        }

        val parsed = MediaRead.fromJson(payload)
        val granted = assertInstanceOf(MediaRead.Granted::class.java, parsed)
        assertArrayEquals(raw, granted.bytes)
    }

    @Test
    fun `maps non-granted kinds and rejects missing bytes`() {
        assertEquals(MediaRead.NotFound, MediaRead.fromJson(buildJsonObject { put("kind", "not_found") }))
        assertEquals(MediaRead.Forbidden, MediaRead.fromJson(buildJsonObject { put("kind", "forbidden") }))
        assertEquals(MediaRead.NotMedia, MediaRead.fromJson(buildJsonObject { put("kind", "not_media") }))
        assertEquals(MediaRead.Unsupported("other"), MediaRead.fromJson(buildJsonObject { put("kind", "other") }))

        assertThrows(HostRpcException::class.java) {
            MediaRead.fromJson(
                buildJsonObject {
                    put("kind", "granted")
                    put("media", mediaObj(4))
                },
            )
        }
    }
}
