package sh.kettu.android.ui.artifacts

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger

class ArtifactAssetCacheTest {

    @Test
    fun `coalesces concurrent fetches for the same artifact subresource into one request`() = runBlocking {
        val store = ArtifactAssetStore(maxEntries = 16, maxBytes = 1024L * 1024L)
        val loads = AtomicInteger(0)
        val payload = "body { color: red; }".toByteArray()

        val results = (1..8).map {
            async {
                store.getOrFetch("host\u0000art1\u0000v1\u0000styles.css") {
                    loads.incrementAndGet()
                    delay(35L)
                    payload
                }
            }
        }.awaitAll()

        assertEquals(1, loads.get())
        results.forEach { assertArrayEquals(payload, it) }
        assertEquals(1, store.entryCount)
    }

    @Test
    fun `enforces byte budget LRU eviction and does not cache failures`() = runBlocking {
        val store = ArtifactAssetStore(maxEntries = 10, maxBytes = 10L)
        store.put("a", ByteArray(6))
        store.put("b", ByteArray(4))
        assertEquals(10L, store.totalBytes)
        // Touch "a" so "b" is evicted when "c" arrives.
        assertEquals(6, store.get("a")?.size)
        store.put("c", ByteArray(4))
        assertNull(store.get("b"))
        assertEquals(10L, store.totalBytes)

        val attempts = AtomicInteger(0)
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                store.getOrFetch("flaky") {
                    attempts.incrementAndGet()
                    error("transient network error")
                }
            }
        }
        val recovered = store.getOrFetch("flaky") {
            attempts.incrementAndGet()
            ByteArray(2)
        }
        assertEquals(2, recovered.size)
        assertEquals(2, attempts.get())

        // Memory pressure trimming shrinks byte footprint and clear() empties the cache.
        store.trimToBytes(6L)
        assertEquals(6L, store.totalBytes)
        store.clear()
        assertEquals(0L, store.totalBytes)
        assertEquals(0, store.entryCount)
    }
}
